package br.com.api_estoque.consumer;

import br.com.api_estoque.event.PedidoCriado;
import br.com.api_estoque.event.PedidoProcessado;
import br.com.api_estoque.producer.PedidoProcessadoProducer;
import br.com.api_estoque.service.EstoqueService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PedidoCriadoConsumerTest {

    @Mock
    private EstoqueService estoqueService;

    @Mock
    private PedidoProcessadoProducer producer;

    @InjectMocks
    private PedidoCriadoConsumer consumer;

    private final PedidoCriado evento = new PedidoCriado(5L, "Victor", "Mouse", 2);
    private final PedidoProcessado resultado = new PedidoProcessado(5L, "APROVADO", null);

    @Test
    void deveProcessarEPublicarNessaOrdem() {

        when(estoqueService.processarPedido(evento)).thenReturn(resultado);

        consumer.consumir(evento);

        // A ordem é o ponto central: o ack só vem depois que este método retorna,
        // então publicar antes de retornar garante que a resposta não se perde.
        InOrder ordem = inOrder(estoqueService, producer);
        ordem.verify(estoqueService).processarPedido(evento);
        ordem.verify(producer).enviar(resultado);
    }

    @Test
    void naoDevePublicarNemConfirmarQuandoOProcessamentoFalha() {

        when(estoqueService.processarPedido(evento))
                .thenThrow(new IllegalStateException("banco indisponível"));

        assertThatThrownBy(() -> consumer.consumir(evento))
                .isInstanceOf(IllegalStateException.class);

        verify(producer, never()).enviar(any());
            }

    @Test
    void naoDeveConfirmarQuandoAPublicacaoDoResultadoFalha() {

        when(estoqueService.processarPedido(evento)).thenReturn(resultado);
        doThrow(new IllegalStateException("broker indisponível"))
                .when(producer).enviar(resultado);

        assertThatThrownBy(() -> consumer.consumir(evento))
                .isInstanceOf(IllegalStateException.class);

        // A exceção chega ao container, que não dá ack: retry e, se esgotar, DLQ.
        // Se a mensagem voltar, a idempotência evita a baixa dupla.
            }
}
