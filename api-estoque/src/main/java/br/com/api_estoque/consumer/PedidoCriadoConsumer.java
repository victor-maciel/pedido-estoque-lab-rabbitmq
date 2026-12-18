package br.com.api_estoque.consumer;

import br.com.api_estoque.config.RabbitConfig;
import br.com.api_estoque.event.PedidoCriado;
import br.com.api_estoque.event.PedidoProcessado;
import br.com.api_estoque.producer.PedidoProcessadoProducer;
import br.com.api_estoque.service.EstoqueService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PedidoCriadoConsumer {

    private final EstoqueService estoqueService;
    private final PedidoProcessadoProducer pedidoProcessadoProducer;

    /**
     * Recebe eventos de criação de pedidos, solicita a baixa do estoque
     * e publica o resultado para a API de Pedidos.
     *
     * Modo de confirmação AUTO: o container só dá o ack quando este método
     * retorna sem erro, isto é, depois de processar E publicar o resultado.
     * Se a aplicação cair antes, a mensagem é entregue de novo e a idempotência
     * do service impede a baixa duplicada. Se lançar exceção, o retry tenta de
     * novo e, esgotado, a mensagem vai para a DLQ.
     */
    @RabbitListener(queues = RabbitConfig.FILA_CRIADO)
    public void consumir(PedidoCriado evento) {

        // 1. Processa; a transação do banco termina quando o método retorna.
        PedidoProcessado resultado = estoqueService.processarPedido(evento);

        // 2. Só então avisa a API de Pedidos (aguarda o publisher confirm;
        //    se falhar, lança exceção e a mensagem de origem não é confirmada).
        pedidoProcessadoProducer.enviar(resultado);
    }
}
