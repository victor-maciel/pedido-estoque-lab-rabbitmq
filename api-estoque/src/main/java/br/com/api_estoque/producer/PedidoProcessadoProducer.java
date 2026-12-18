package br.com.api_estoque.producer;

import br.com.api_estoque.config.RabbitConfig;
import br.com.api_estoque.event.PedidoProcessado;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class PedidoProcessadoProducer {

    private static final long TIMEOUT_CONFIRMACAO_SEGUNDOS = 10;

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publica o resultado na exchange "pedido.events" (routing key
     * "pedido.processado") e espera o publisher confirm do broker.
     *
     * Lança exceção se o broker recusar, se nenhuma fila receber a mensagem
     * ou se a confirmação não chegar em 10 s. Assim o consumer não dá ack
     * na mensagem de origem e a resposta não se perde.
     */
    public void enviar(PedidoProcessado evento) {

        String id = String.valueOf(evento.pedidoId());
        CorrelationData correlacao = new CorrelationData(id);

        rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE,
                RabbitConfig.ROUTING_KEY_PROCESSADO,
                evento,
                mensagem -> {
                    mensagem.getMessageProperties().setMessageId(id);
                    // Sem nome de classe Java na mensagem: cada serviço tem a sua.
                    mensagem.getMessageProperties().getHeaders().remove("__TypeId__");
                    return mensagem;
                },
                correlacao);

        correlacao.getFuture()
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
                .join();
    }
}
