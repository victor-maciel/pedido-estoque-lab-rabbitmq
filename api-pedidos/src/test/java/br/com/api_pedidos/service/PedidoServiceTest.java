package br.com.api_pedidos.service;

import br.com.api_pedidos.entity.Pedido;
import br.com.api_pedidos.enums.StatusPedido;
import br.com.api_pedidos.event.PedidoProcessado;
import br.com.api_pedidos.exception.BusinessException;
import br.com.api_pedidos.exception.ResourceNotFoundException;
import br.com.api_pedidos.mapper.PedidoMapper;
import br.com.api_pedidos.dto.request.PedidoRequest;
import br.com.api_pedidos.entity.OutboxEvento;
import br.com.api_pedidos.repository.OutboxEventoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mockito.ArgumentCaptor;
import org.mockito.Spy;
import br.com.api_pedidos.repository.PedidoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

/**
 * Testa a criação do pedido (gravação na outbox) e o recebimento
 * do resultado do Estoque (processarResultado).
 */
@ExtendWith(MockitoExtension.class)
class PedidoServiceTest {

    @Mock
    private PedidoRepository pedidoRepository;

    @Mock
    private PedidoMapper pedidoMapper;

    @Mock
    private OutboxEventoRepository outboxRepository;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private PedidoService pedidoService;

    private Pedido pedidoComStatus(StatusPedido status) {
        return Pedido.builder()
                .id(5L)
                .cliente("Victor")
                .produto("Mouse")
                .quantidade(2)
                .status(status)
                .build();
    }

    @Test
    void deveAprovarPedidoPendente() {

        Pedido pedido = pedidoComStatus(StatusPedido.PENDENTE);
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));

        pedidoService.processarResultado(new PedidoProcessado(5L, "APROVADO", null));

        assertThat(pedido.getStatus()).isEqualTo(StatusPedido.APROVADO);
        assertThat(pedido.getMotivo()).isNull();
        verify(pedidoRepository).save(pedido);
    }

    @Test
    void deveRejeitarPedidoPendente() {

        Pedido pedido = pedidoComStatus(StatusPedido.PENDENTE);
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));

        pedidoService.processarResultado(
                new PedidoProcessado(5L, "REJEITADO", "Estoque insuficiente"));

        assertThat(pedido.getStatus()).isEqualTo(StatusPedido.REJEITADO);
        // O motivo enviado pelo Estoque fica guardado no pedido.
        assertThat(pedido.getMotivo()).isEqualTo("Estoque insuficiente");
        verify(pedidoRepository).save(pedido);
    }

    @Test
    void deveIgnorarResultadoRepetidoParaPedidoJaProcessado() {

        Pedido pedido = pedidoComStatus(StatusPedido.APROVADO);
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));

        // Chega uma segunda mensagem dizendo o contrário: nada pode mudar.
        pedidoService.processarResultado(new PedidoProcessado(5L, "REJEITADO", "x"));

        assertThat(pedido.getStatus()).isEqualTo(StatusPedido.APROVADO);
        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void naoDevePermitirQueOEstoqueCancelePedido() {

        Pedido pedido = pedidoComStatus(StatusPedido.PENDENTE);
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));

        assertThatThrownBy(() ->
                pedidoService.processarResultado(new PedidoProcessado(5L, "CANCELADO", null)))
                .isInstanceOf(BusinessException.class);

        assertThat(pedido.getStatus()).isEqualTo(StatusPedido.PENDENTE);
        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void deveFalharQuandoOStatusNaoExiste() {

        Pedido pedido = pedidoComStatus(StatusPedido.PENDENTE);
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));

        assertThatThrownBy(() ->
                pedidoService.processarResultado(new PedidoProcessado(5L, "TALVEZ", null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveFalharQuandoOPedidoNaoExiste() {

        when(pedidoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                pedidoService.processarResultado(new PedidoProcessado(99L, "APROVADO", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deveGravarPedidoEEventoNaOutboxSemChamarOBroker() throws Exception {

        PedidoRequest request = new PedidoRequest("Victor", "Mouse", 2);
        Pedido novo = Pedido.builder().cliente("Victor").produto("Mouse").quantidade(2).build();
        Pedido salvo = pedidoComStatus(StatusPedido.PENDENTE);

        when(pedidoMapper.toEntity(request)).thenReturn(novo);
        when(pedidoRepository.save(novo)).thenReturn(salvo);

        pedidoService.criar(request);

        ArgumentCaptor<OutboxEvento> captor = ArgumentCaptor.forClass(OutboxEvento.class);
        verify(outboxRepository).save(captor.capture());

        OutboxEvento outbox = captor.getValue();
        assertThat(outbox.getRoutingKey()).isEqualTo("pedido.criado");
        assertThat(outbox.getMensagemId()).isEqualTo("5");
        assertThat(outbox.getPublicadoEm()).isNull();
        assertThat(objectMapper.readTree(outbox.getPayload()).get("pedidoId").asLong()).isEqualTo(5L);
    }
}
