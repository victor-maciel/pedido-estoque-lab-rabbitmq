package br.com.api_estoque.consumer;

import br.com.api_estoque.config.RabbitConfig;
import br.com.api_estoque.event.PedidoCriado;
import br.com.api_estoque.event.PedidoProcessado;
import br.com.api_estoque.producer.PedidoProcessadoProducer;
import br.com.api_estoque.service.EstoqueService;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class PedidoCriadoConsumer {

    private final EstoqueService estoqueService;
    private final PedidoProcessadoProducer pedidoProcessadoProducer;

    /**
     * Recebe eventos de criação de pedidos, solicita a baixa do estoque
     * e publica o resultado para a API de Pedidos.
     *
     * Se qualquer etapa lançar exceção, o ack não acontece: o retry do
     * container tenta de novo e, esgotadas as tentativas, a mensagem vai para a DLQ.
     */
    @RabbitListener(queues = RabbitConfig.FILA_CRIADO)
    public void consumir(PedidoCriado evento,
                         Channel canal,
                         @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {

        // 1. Processa; a transação do banco termina quando o método retorna.
        PedidoProcessado resultado = estoqueService.processarPedido(evento);

        // 2. Só então avisa a API de Pedidos (aguarda o publisher confirm).
        pedidoProcessadoProducer.enviar(resultado);

        // 3. Por último, confirma a mensagem. Se a aplicação cair antes deste
        //    ponto, ela é entregue de novo e a idempotência do service impede
        //    a baixa duplicada.
        canal.basicAck(deliveryTag, false);
    }
}
