# CLAUDE.md

Lab de estudo de Spring Boot, RabbitMQ e microsserviços. Versão RabbitMQ do `../pedido-estoque-lab-kafka` (mesmo domínio). Código, comentários e commits em português. Veja `README.md` e `docs/rabbitmq.md`.

## Comandos

`api-pedidos` e `api-estoque` são projetos Maven independentes (Java 21). Rode dentro de cada pasta, com o wrapper (`.\mvnw.cmd` no PowerShell).

```bash
./mvnw spring-boot:run     # api-pedidos :8083, api-estoque :8084
./mvnw test "-Dtest=*ServiceTest,*ConsumerTest,*ProducerTest,RabbitConfigTest,OutboxRelayTest" -Djacoco.skip=true
```

- A máquina de desenvolvimento não tem Docker: nada de Testcontainers. A infra roda no servidor `192.168.1.150` (`ssh vieira@192.168.1.150`, repo em `~/backend-lab`).
- Não rode `./mvnw test` sem filtro com as APIs ativas (`*ApplicationTests` sobem tudo contra banco e broker reais).

## Infraestrutura

- RabbitMQ (`backend-rabbitmq`) vem do `backend-lab` (`docker compose up -d rabbitmq`). UI em `:15672`, AMQP em `:5672`, usuário `admin`.
- O backend-lab é um lab que já funciona: **só acrescentar**, nunca alterar o que existe.
- Bancos próprios: `pedidos_rabbit` e `estoque_rabbit` (criados à mão). Não usar os bancos do lab Kafka.
- O IP do servidor está fixo nos dois `application.properties`.
- Flyway cuida do schema (`ddl-auto=validate`); mudança de entidade exige nova migration `V<n>__*.sql`.
- **Commits sem co-autor Claude.**

## Arquitetura

`POST /pedidos` grava o pedido `PENDENTE` e um `OutboxEvento` na mesma transação. O `OutboxRelay` (`@Scheduled`, 1 s) publica `PedidoCriado` na exchange `pedido.events` (routing key `pedido.criado`) e só então marca como publicado. O Estoque (`PedidoCriadoConsumer`) processa, publica `PedidoProcessado` (`pedido.processado`) e retorna; o Pedidos (`PedidoProcessadoConsumer`) atualiza o status.

- **Contrato**: os serviços não compartilham código; cada um tem a sua cópia de `PedidoCriado`/`PedidoProcessado`. JSON sem `__TypeId__`; o tipo vem do parâmetro do listener.
- **Topologia** declarada em `RabbitConfig` de cada API. A fila de resultados é do Pedidos: ele deve ter subido ao menos uma vez antes do Estoque responder.
- **Ack**: `acknowledge-mode=auto`. Não voltar para `manual`: o container não rejeita a mensagem quando o retry se esgota e ela fica presa em *unacked*.
- **Retry**: `SimpleRetryPolicy` (3 tentativas, 2 s). `MessageConversionException` (e no Pedidos `ResourceNotFoundException`, `BusinessException`, `IllegalArgumentException`) não repete. Esgotado, `RejectAndDontRequeueRecoverer` → DLX → `*.dlq`.
- **Publicação**: `PedidoProducer`/`PedidoProcessadoProducer` esperam o publisher confirm e falham em nack, return (sem rota) ou 10 s sem resposta.
- **Idempotência** no Estoque: `processamentos_pedido` na mesma transação da baixa. No Pedidos, só resultado de pedido `PENDENTE` é aceito.
- Rejeição de negócio (sem saldo, produto inexistente) é resultado `REJEITADO`, não exceção.

| | `api-pedidos` | `api-estoque` |
|---|---|---|
| Porta / banco | 8083 / `pedidos_rabbit` | 8084 / `estoque_rabbit` |
| Erro HTTP | `ApiResponse<T>` | `Map` (timestamp, status, error, message, path) |
| `BusinessException` | 400 | 422 |
| Evento `PedidoCriado` | record | classe Lombok |
