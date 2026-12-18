package br.com.api_pedidos.consumer;

import br.com.api_pedidos.event.PedidoProcessado;
import br.com.api_pedidos.exception.ResourceNotFoundException;
import br.com.api_pedidos.service.PedidoService;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PedidoProcessadoConsumerTest {

    @Mock
    private PedidoService pedidoService;

    @Mock
    private Channel canal;

    @InjectMocks
    private PedidoProcessadoConsumer consumer;

    private final PedidoProcessado evento = new PedidoProcessado(5L, "APROVADO", null);

    @Test
    void deveAtualizarOPedidoEDepoisConfirmarAMensagem() throws Exception {

        consumer.consumir(evento, canal, 42L);

        InOrder ordem = inOrder(pedidoService, canal);
        ordem.verify(pedidoService).processarResultado(evento);
        ordem.verify(canal).basicAck(42L, false);
    }

    @Test
    void naoDeveConfirmarAMensagemQuandoOServiceFalha() throws Exception {

        doThrow(new ResourceNotFoundException("Pedido não encontrado: 5"))
                .when(pedidoService).processarResultado(evento);

        assertThatThrownBy(() -> consumer.consumir(evento, canal, 42L))
                .isInstanceOf(ResourceNotFoundException.class);

        // Sem ack, o retry do container decide: tentar de novo ou mandar para a DLQ.
        verify(canal, never()).basicAck(anyLong(), anyBoolean());
    }
}
