# RabbitMQ neste projeto

Guia do que existe de RabbitMQ no código, na ordem em que uma mensagem viaja. Para comparar com o Kafka, veja a tabela no final.

## Conceitos em uma linha

- **Producer** publica numa **exchange**, nunca direto numa fila.
- A exchange usa a **routing key** e os **bindings** para decidir em quais **filas** a mensagem entra.
- O **consumer** lê de uma fila; a mensagem só some quando é confirmada (**ack**).
- Se for rejeitada sem voltar à fila (**nack/reject**, `requeue=false`), vai para o **DLX** (dead letter exchange) e cai numa **DLQ**.

## 1. Infra (backend-lab)

Serviço `rabbitmq` em `docker-compose.yml`: imagem `rabbitmq:4-management`, portas `5672` (AMQP) e `15672` (UI), volume `backend-lab_rabbitmq_data`, usuário e senha em `RABBITMQ_USER` e `RABBITMQ_PASSWORD` do `.env`.

## 2. Topologia: `RabbitConfig` (nas duas APIs)

```java
TopicExchange eventos = new TopicExchange("pedido.events", true, false);   // durável, sem auto-delete
DirectExchange dlx    = new DirectExchange("pedido.dlx", true, false);

Queue fila = QueueBuilder.durable("estoque.pedido-criado")
        .deadLetterExchange("pedido.dlx")                    // para onde vai se for rejeitada
        .deadLetterRoutingKey("estoque.pedido-criado.dlq")   // com qual routing key
        .build();
Queue dlq  = QueueBuilder.durable("estoque.pedido-criado.dlq").build();

BindingBuilder.bind(fila).to(eventos).with("pedido.criado");
BindingBuilder.bind(dlq).to(dlx).with("estoque.pedido-criado.dlq");
```

Um bean `Declarables` com tudo isso faz o Spring criar o que falta ao conectar. Cada serviço declara a sua fila e a sua DLQ. Só quem declara a fila de resultados (`pedidos.pedido-processado`) é a API de Pedidos.

Conversor: `Jackson2JsonMessageConverter`. O tipo é deduzido do parâmetro do `@RabbitListener`; por isso removemos o header `__TypeId__` ao publicar, e cada serviço tem a sua classe de evento.

## 3. Publicar: `PedidoProducer` (Pedidos) e `PedidoProcessadoProducer` (Estoque)

```java
CorrelationData correlacao = new CorrelationData(id);
rabbitTemplate.convertAndSend("pedido.events", "pedido.criado", evento, postProcessor, correlacao);

correlacao.getFuture().orTimeout(10, SECONDS).thenAccept(confirmacao -> {
    if (!confirmacao.isAck())            throw ...;   // broker recusou (nack)
    if (correlacao.getReturned() != null) throw ...;  // nenhuma fila recebeu (return)
});
```

- `publisher-confirm-type=correlated`: o broker confirma cada mensagem; o `CorrelationData` liga a confirmação ao envio.
- `publisher-returns=true` + `mandatory=true`: se a routing key não chega a nenhuma fila, a mensagem volta (`getReturned()`) em vez de sumir.
- No Pedidos, o `OutboxRelay` chama `enviar(...).join()` e só marca o evento como publicado depois da confirmação.

## 4. Consumir: `@RabbitListener`

```java
@RabbitListener(queues = RabbitConfig.FILA_CRIADO)
public void consumir(PedidoCriado evento) {
    PedidoProcessado resultado = estoqueService.processarPedido(evento);
    pedidoProcessadoProducer.enviar(resultado);   // aguarda o confirm
}   // ao retornar sem erro, o container dá o ack
```

`acknowledge-mode=auto`: ack quando o método retorna; exceção = sem ack. Importante: com `manual` o container **não** rejeita a mensagem quando o retry se esgota (ela ficaria presa em *unacked*), por isso usamos `auto`.

`prefetch=10` limita quantas mensagens sem ack o consumidor recebe de uma vez; `default-requeue-rejected=false` garante que rejeição nunca recoloca na fila.

## 5. Retry e DLQ: fábrica do listener

```java
new SimpleRetryPolicy(3, classificacao, true, true)   // 3 tentativas no total
RetryInterceptorBuilder.stateless()
    .retryPolicy(politica)
    .backOffOptions(2000, 1.0, 2000)                  // 2 s fixos
    .recoverer(new RejectAndDontRequeueRecoverer())   // esgotou: rejeita sem requeue
```

Esgotadas as tentativas, a rejeição faz o broker aplicar o `x-dead-letter-exchange` da fila: a mensagem chega em `*.dlq` com o cabeçalho `x-death` (fila de origem, motivo, contagem).

Sem retry (direto para a DLQ): `MessageConversionException` (JSON inválido), e no Pedidos também `ResourceNotFoundException`, `BusinessException` e `IllegalArgumentException`. O restante (banco fora do ar, `NullPointerException` por `quantidade` nula) repete 3 vezes.

## 6. Garantias

| Situação | O que acontece |
|---|---|
| App cai depois de baixar o estoque e antes do ack | a mensagem volta; `processamentos_pedido` impede baixa dupla |
| Broker fora do ar ao criar o pedido | o pedido e o evento ficam salvos; o relay publica quando o broker voltar |
| Fila inexistente para a routing key | `mandatory` devolve a mensagem; o relay mantém o evento pendente |
| JSON inválido | vai direto para a DLQ, sem travar a fila |

## Kafka × RabbitMQ (neste lab)

| | Kafka | RabbitMQ |
|---|---|---|
| Onde se publica | tópico | exchange + routing key |
| Roteamento | o produtor escolhe o tópico | bindings decidem as filas |
| Estado do consumidor | offset por grupo | ack por mensagem; a mensagem some |
| Reler mensagens antigas | sim (retenção) | não (só pela DLQ ou republicando) |
| Ordem | por partição (chave = id do pedido) | por fila, com um consumidor |
| Falha | `DefaultErrorHandler` + `<tópico>.DLT` | retry interceptor + DLX/DLQ |
| Confirmação | `ack.acknowledge()` manual | ack do container (`auto`) |
| Topologia | criada pelo broker (auto-create) | declarada no código |
