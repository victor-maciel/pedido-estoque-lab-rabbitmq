# pedido-estoque-lab-rabbitmq

> Dois microsserviços Spring Boot que conversam por eventos no **RabbitMQ**: a **API de Pedidos** registra o pedido e a **API de Estoque** decide, de forma assíncrona e idempotente, se ele é aprovado ou rejeitado.

Versão com RabbitMQ do lab [pedido-estoque-lab-kafka](https://github.com/victor-maciel/pedido-estoque-lab-kafka): mesmo domínio, mesmos CRUDs, só a mensageria muda. Infraestrutura: [backend-lab](https://github.com/victor-maciel/backend-lab) (Docker Compose).

## Fluxo

```
 Cliente        API de Pedidos (8083)              RabbitMQ                    API de Estoque (8084)
    │ POST /pedidos    │                               │                               │
    │ ───────────────► │ salva PENDENTE + outbox       │                               │
    │ ◄── 201 ──────── │ ── PedidoCriado ────────────► │ pedido.events (topic)         │
    │                  │   routing key pedido.criado   │ ─► estoque.pedido-criado ───► │ idempotência, saldo
    │                  │                               │                               │
    │                  │ ◄─ pedidos.pedido-processado ◄│ ◄── PedidoProcessado ──────── │
    │                  │   status → APROVADO/REJEITADO │   routing key pedido.processado
```

Falhas: depois de 3 tentativas (2 s), a mensagem é rejeitada e o broker a envia por `pedido.dlx` para a `*.dlq`.

## Topologia

| Item | Nome | Detalhe |
|---|---|---|
| Exchange | `pedido.events` | topic, durável |
| Exchange | `pedido.dlx` | direct, durável (dead letter) |
| Fila | `estoque.pedido-criado` | binding `pedido.criado`; falha → `estoque.pedido-criado.dlq` |
| Fila | `pedidos.pedido-processado` | binding `pedido.processado`; falha → `pedidos.pedido-processado.dlq` |

A topologia é declarada no código (`RabbitConfig`). A API de Pedidos precisa subir ao menos uma vez antes do Estoque responder, porque a fila de resultados é dela.

## Destaques técnicos

- **Transactional Outbox** no Pedidos: pedido e evento são gravados na mesma transação; o `OutboxRelay` publica depois.
- **Publisher confirms + mandatory/returns**: a publicação só conta como feita quando o broker confirma e alguma fila recebeu a mensagem.
- **Idempotência** no Estoque (`processamentos_pedido`): evento repetido não baixa o saldo duas vezes.
- **Rejeição de negócio é resultado**, não erro: sem saldo ou produto inexistente gera `REJEITADO`.
- **Ack depois do trabalho**: o container só confirma a mensagem quando o listener retorna (depois de processar e publicar).
- **Retry + DLQ**: 3 tentativas com 2 s; JSON inválido vai direto para a DLQ.
- Flyway, MapStruct, Bean Validation, Swagger e Actuator, como no lab Kafka.

Detalhes e código comentado: [docs/rabbitmq.md](docs/rabbitmq.md).

## Stack

Java 21 · Spring Boot 3.5 · Spring AMQP · RabbitMQ 4 (management) · PostgreSQL 17 + Flyway · MapStruct · Lombok · JUnit 5 + Mockito.

## Como rodar

1. Infra no servidor (`~/backend-lab`): o serviço `rabbitmq` já está no `docker-compose.yml`; as variáveis `RABBITMQ_*` estão no `.env.example`.

   ```bash
   docker compose up -d rabbitmq      # sobe só o RabbitMQ
   ```

   UI de gerenciamento: http://192.168.1.150:15672 (usuário `admin`, senha `admin123`).

2. Crie os bancos (uma vez), no Postgres do backend-lab:

   ```bash
   docker exec backend-postgres psql -U postgres -c "CREATE DATABASE pedidos_rabbit" -c "CREATE DATABASE estoque_rabbit"
   ```

3. Suba as APIs (o IP do servidor está fixo nos `application.properties`):

   ```bash
   cd api-pedidos && ./mvnw spring-boot:run    # porta 8083
   cd api-estoque && ./mvnw spring-boot:run    # porta 8084
   ```

   No PowerShell use `.\mvnw.cmd`.

4. Teste:

   ```bash
   curl -X POST localhost:8084/estoques -H "Content-Type: application/json" -d '{"produto":"Mouse","quantidade":10}'
   curl -X POST localhost:8083/pedidos  -H "Content-Type: application/json" -d '{"cliente":"Victor","produto":"Mouse","quantidade":2}'
   curl localhost:8083/pedidos          # PENDENTE → APROVADO
   ```

Swagger: `/swagger-ui.html` em cada serviço. Coleção Postman: [docs/postman](docs/postman/pedido-estoque-lab-rabbitmq.postman_collection.json).

## Endpoints

| Serviço | Método | Rota |
|---|---|---|
| Pedidos | `POST` `GET` | `/pedidos` |
| Pedidos | `GET` `PUT` `DELETE` | `/pedidos/{id}` |
| Estoque | `POST` `GET` | `/estoques` |
| Estoque | `GET` `PUT` `DELETE` | `/estoques/{id}` |

## Testes

Dentro de cada API (não precisam de banco nem de RabbitMQ):

```bash
./mvnw test "-Dtest=*ServiceTest,*ConsumerTest,*ProducerTest,RabbitConfigTest,OutboxRelayTest" -Djacoco.skip=true
```

Não rode `./mvnw test` sem filtro com as APIs ativas: os `*ApplicationTests` sobem a aplicação inteira contra o banco e o broker reais.

### Roteiro manual (Postman + UI do RabbitMQ)

Pré-requisito: as duas APIs no ar e `Mouse` com saldo. Na UI, em **Queues and Streams** acompanhe as filas; para publicar, use **Exchanges → pedido.events → Publish message** (defina a propriedade `content_type` = `application/json`).

| # | Ação | Resultado esperado |
|---|---|---|
| 1 | Pedido de `Mouse`, quantidade 2 | `APROVADO`; saldo diminui 2 |
| 2 | Pedido de `Mouse`, quantidade 999 | `REJEITADO` com `motivo` "Estoque insuficiente para o produto: Mouse"; saldo igual |
| 3 | Pedido de produto inexistente | `REJEITADO` com `motivo` "Produto não encontrado no estoque: ..."; saldo igual |
| 4 | Republicar `PedidoCriado` de pedido já aprovado (routing key `pedido.criado`) | log `já processado`; saldo igual |
| 5 | Texto que não é JSON em `pedido.criado` | `estoque.pedido-criado.dlq` +1, sem retry |
| 6 | `PedidoCriado` com `"quantidade": null` | 3 tentativas e `estoque.pedido-criado.dlq` +1 |
| 7 | `PedidoProcessado` de pedido inexistente (`pedido.processado`) | `pedidos.pedido-processado.dlq` +1 |
| 8 | Pedido normal depois das falhas | continua sendo processado |
| 9 | Na UI, **Get messages** na DLQ | cabeçalho `x-death` mostra fila de origem e motivo `rejected` |

## Licença

[MIT](LICENSE)
