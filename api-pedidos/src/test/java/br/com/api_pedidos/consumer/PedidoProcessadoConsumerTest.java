package br.com.api_pedidos.consumer;

import br.com.api_pedidos.event.PedidoProcessado;
import br.com.api_pedidos.exception.ResourceNotFoundException;
import br.com.api_pedidos.service.PedidoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * O ack é feito pelo container (modo AUTO) quando o método retorna sem erro.
 * Por isso o contrato testado aqui é: retornar = ok; lançar = não confirmar.
 */
@ExtendWith(MockitoExtension.class)
class PedidoProcessadoConsumerTest {

    @Mock
    private PedidoService pedidoService;

    @InjectMocks
    private PedidoProcessadoConsumer consumer;

    private final PedidoProcessado evento = new PedidoProcessado(5L, "APROVADO", null);

    @Test
    void deveAtualizarOPedidoERetornarSemErroParaOContainerConfirmar() {

        assertThatCode(() -> consumer.consumir(evento)).doesNotThrowAnyException();

        verify(pedidoService).processarResultado(evento);
    }

    @Test
    void devePropagarAFalhaParaOContainerAplicarRetryEDlq() {

        doThrow(new ResourceNotFoundException("Pedido não encontrado: 5"))
                .when(pedidoService).processarResultado(evento);

        assertThatThrownBy(() -> consumer.consumir(evento))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
