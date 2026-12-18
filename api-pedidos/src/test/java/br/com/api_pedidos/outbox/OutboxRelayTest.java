package br.com.api_pedidos.outbox;

import br.com.api_pedidos.entity.OutboxEvento;
import br.com.api_pedidos.event.PedidoCriado;
import br.com.api_pedidos.producer.PedidoProducer;
import br.com.api_pedidos.repository.OutboxEventoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    @Mock
    private OutboxEventoRepository outboxRepository;

    @Mock
    private PedidoProducer pedidoProducer;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private OutboxRelay relay;

    private OutboxEvento evento(long id) {
        return OutboxEvento.builder()
                .id(id).routingKey("pedido.criado").mensagemId(String.valueOf(id))
                .payload("{\"pedidoId\":" + id + ",\"cliente\":\"V\",\"produto\":\"P\",\"quantidade\":1}")
                .build();
    }

    @Test
    void deveMarcarComoPublicadoSomenteDepoisDoEnvio() {

        OutboxEvento e = evento(1);
        when(outboxRepository.findTop50ByPublicadoEmIsNullOrderByIdAsc()).thenReturn(List.of(e));
        when(pedidoProducer.enviar(any())).thenReturn(CompletableFuture.completedFuture(null));

        relay.publicarPendentes();

        verify(pedidoProducer).enviar(new PedidoCriado(1L, "V", "P", 1));
        assertThat(e.getPublicadoEm()).isNotNull();
        verify(outboxRepository).save(e);
    }

    @Test
    void deveManterPendenteEPararQuandoOEnvioFalha() {

        OutboxEvento primeiro = evento(1);
        OutboxEvento segundo = evento(2);
        when(outboxRepository.findTop50ByPublicadoEmIsNullOrderByIdAsc())
                .thenReturn(List.of(primeiro, segundo));
        when(pedidoProducer.enviar(any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker fora")));

        relay.publicarPendentes();

        // Nada é marcado e o segundo nem é tentado (preserva a ordem).
        assertThat(primeiro.getPublicadoEm()).isNull();
        verify(pedidoProducer).enviar(any());
        verify(outboxRepository, never()).save(any());
    }
}
