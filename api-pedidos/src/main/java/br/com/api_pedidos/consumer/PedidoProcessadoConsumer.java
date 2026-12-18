package br.com.api_pedidos.consumer;

import br.com.api_pedidos.config.RabbitConfig;
import br.com.api_pedidos.event.PedidoProcessado;
import br.com.api_pedidos.service.PedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PedidoProcessadoConsumer {

    private final PedidoService pedidoService;

    /**
     * Recebe o resultado do processamento feito pela API de Estoque.
     *
     * Modo de confirmação AUTO: o container só dá o ack quando este método
     * retorna sem erro, ou seja, depois que o pedido foi atualizado.
     * Se lançar exceção, o retry tenta de novo e, esgotadas as tentativas,
     * a mensagem é rejeitada sem voltar à fila e o broker a envia para a DLQ.
     */
    @RabbitListener(queues = RabbitConfig.FILA_PROCESSADO)
    public void consumir(PedidoProcessado evento) {

        // O consumer só recebe e repassa; a regra fica no service.
        pedidoService.processarResultado(evento);
    }
}
