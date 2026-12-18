package br.com.api_pedidos.consumer;

import br.com.api_pedidos.config.RabbitConfig;
import br.com.api_pedidos.event.PedidoProcessado;
import br.com.api_pedidos.service.PedidoService;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class PedidoProcessadoConsumer {

    private final PedidoService pedidoService;

    /**
     * Recebe o resultado do processamento feito pela API de Estoque.
     *
     * A mensagem só é confirmada (basicAck) depois que o pedido foi atualizado.
     * Se houver exceção, o retry do container tenta de novo e, esgotadas as
     * tentativas, a mensagem vai para a DLQ.
     */
    @RabbitListener(queues = RabbitConfig.FILA_PROCESSADO)
    public void consumir(PedidoProcessado evento,
                         Channel canal,
                         @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {

        // O consumer só recebe e repassa; a regra fica no service.
        pedidoService.processarResultado(evento);

        // Último passo: avisa o broker que pode descartar a mensagem.
        canal.basicAck(deliveryTag, false);
    }
}
