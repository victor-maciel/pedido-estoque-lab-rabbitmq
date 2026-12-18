package br.com.api_pedidos.producer;

import br.com.api_pedidos.config.RabbitConfig;
import br.com.api_pedidos.event.PedidoCriado;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class PedidoProducer {

    /*
     * Publica PedidoCriado na exchange "pedido.events" com a routing key
     * "pedido.criado". Quem decide a fila é o binding, não o produtor.
     */

    private static final long TIMEOUT_CONFIRMACAO_SEGUNDOS = 10;

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publica o evento e devolve um future que só completa com sucesso quando
     * o broker confirma (publisher confirm) e a mensagem foi roteada a uma fila.
     * Falha se o broker recusar (nack), se ninguém recebeu (return) ou se a
     * confirmação não chegar em 10 s. O OutboxRelay espera esse resultado.
     */
    public CompletableFuture<Void> enviar(PedidoCriado evento) {

        String id = String.valueOf(evento.pedidoId());
        CorrelationData correlacao = new CorrelationData(id);

        rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE,
                RabbitConfig.ROUTING_KEY_CRIADO,
                evento,
                mensagem -> {
                    mensagem.getMessageProperties().setMessageId(id);
                    // Sem nome de classe Java na mensagem: cada serviço tem a sua.
                    mensagem.getMessageProperties().getHeaders().remove("__TypeId__");
                    return mensagem;
                },
                correlacao);

        return correlacao.getFuture()
                .orTimeout(TIMEOUT_CONFIRMACAO_SEGUNDOS, TimeUnit.SECONDS)
                .thenAccept(confirmacao -> {
                    if (!confirmacao.isAck()) {
                        throw new IllegalStateException(
                                "Broker recusou a mensagem (nack): " + confirmacao.getReason());
                    }
                    if (correlacao.getReturned() != null) {
                        throw new IllegalStateException(
                                "Mensagem sem rota: " + correlacao.getReturned().getReplyText());
                    }
                })
                .whenComplete((v, erro) -> {
                    if (erro != null) {
                        log.error("Falha ao publicar PedidoCriado do pedido {}", id, erro);
                    } else {
                        log.info("PedidoCriado publicado: pedido {} -> {} [{}]",
                                id, RabbitConfig.EXCHANGE, RabbitConfig.ROUTING_KEY_CRIADO);
                    }
                });
    }
}
