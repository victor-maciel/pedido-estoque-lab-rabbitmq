# pedido-estoque-lab-rabbitmq Implementation Plan

> **For agentic workers:** executar tarefa a tarefa; passos com checkbox.

**Goal:** Reproduzir o fluxo Pedidos/Estoque do lab Kafka usando RabbitMQ (Spring AMQP).

**Architecture:** Copia da base do projeto Kafka; só a camada de mensageria muda. Exchange topic `pedido.events`, filas duráveis, publisher confirms, ack manual, retry no listener (3 tentativas, 2 s) e DLX/DLQ. Outbox e idempotência preservados.

**Tech Stack:** Java 21, Spring Boot 3.5, spring-boot-starter-amqp, PostgreSQL 17 + Flyway, RabbitMQ 4 (management), Mockito.

**Spec:** `docs/superpowers/specs/2026-12-17-pedido-estoque-rabbitmq-design.md`

## Global Constraints

- Portas 8083 (Pedidos) e 8084 (Estoque); bancos `pedidos_rabbit` e `estoque_rabbit`.
- Broker em `192.168.1.150:5672` (UI 15672), usuário/senha `admin`/`admin123`.
- Código, comentários e commits em português; commits SEM co-autor Claude; sem push sem confirmação.
- backend-lab: só acréscimos. Não alterar o projeto Kafka.

## Review Focus

- JSON inválido na fila: vai direto para a DLQ, sem retry e sem loop.
- `quantidade` nula: 3 tentativas e depois DLQ.
- Mesma mensagem entregue duas vezes: estoque não baixa duas vezes.
- Broker fora do ar na criação do pedido: pedido salvo, evento fica na outbox e sai depois.
- Mensagem sem rota (exchange sem binding): publicação falha (mandatory + return), outbox mantém pendente.

---

### Task 1: Infra RabbitMQ no backend-lab (FEITA)
- [x] Serviço `rabbitmq` no compose e variáveis `RABBITMQ_*` (local e servidor); bancos `*_rabbit` criados; 6 contêineres antigos intactos.

### Task 2: api-pedidos com RabbitMQ
**Files:** pom.xml, application.properties, `config/RabbitConfig`, `producer/PedidoProducer`, `consumer/PedidoProcessadoConsumer`, `outbox/OutboxRelay`, `entity/OutboxEvento` + migration V2 (colunas `routing_key`, `mensagem_id`), `PedidoService`, testes correspondentes.
**Interfaces:** `PedidoProducer.enviar(PedidoCriado): CompletableFuture<Void>` (completa só após confirm do broker; falha em nack/return/timeout); `PedidoProcessadoConsumer.consumir(PedidoProcessado, Channel, long deliveryTag)`.
- [ ] Testes (producer, consumer, relay, config, service) falhando; implementar; `./mvnw test` filtrado verde; commit.

### Task 3: api-estoque com RabbitMQ
**Files:** pom.xml, application.properties, `config/RabbitConfig`, `producer/PedidoProcessadoProducer`, `consumer/PedidoCriadoConsumer`, testes.
**Interfaces:** `PedidoProcessadoProducer.enviar(PedidoProcessado): CompletableFuture<Void>`; `PedidoCriadoConsumer.consumir(PedidoCriado, Channel, long)` (processa, publica, só então ack).
- [ ] Testes falhando; implementar; testes verdes; commit.

### Task 4: Verificação ponta a ponta no servidor
- [ ] Subir as duas APIs, criar estoque e pedido, conferir `APROVADO`/`REJEITADO`, filas e DLQ na UI (JSON inválido, quantidade nula).

### Task 5: Documentação e entregáveis
- [ ] README, CLAUDE.md, `docs/rabbitmq.md`, coleção Postman, roteiro de testes; commit; perguntar antes do push.
