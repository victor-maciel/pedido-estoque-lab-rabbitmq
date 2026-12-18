package br.com.api_pedidos.outbox;

import br.com.api_pedidos.entity.OutboxEvento;
import br.com.api_pedidos.event.PedidoCriado;
import br.com.api_pedidos.producer.PedidoProducer;
import br.com.api_pedidos.repository.OutboxEventoRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Relay do Transactional Outbox: lê os eventos pendentes do banco,
 * publica no RabbitMQ e só então os marca como publicados.
 *
 * Garantia: pelo menos uma vez. Se a aplicação cair entre o envio e a marcação,
 * o evento sai de novo; o Estoque trata duplicatas (processamentos_pedido).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventoRepository outboxRepository;
    private final PedidoProducer pedidoProducer;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelayString = "${outbox.relay.intervalo-ms:1000}")
    public void publicarPendentes() {

        List<OutboxEvento> pendentes = outboxRepository.findTop50ByPublicadoEmIsNullOrderByIdAsc();

        for (OutboxEvento evento : pendentes) {
            try {
                PedidoCriado payload = objectMapper.readValue(evento.getPayload(), PedidoCriado.class);

                // Espera o publisher confirm do broker antes de marcar como publicado.
                pedidoProducer.enviar(payload).join();

                evento.setPublicadoEm(LocalDateTime.now());
                outboxRepository.save(evento);

            } catch (JsonProcessingException e) {
                // Payload ilegível não se resolve sozinho; segue para o próximo.
                log.error("Outbox {} com payload inválido, ignorado", evento.getId(), e);
            } catch (Exception e) {
                // Mantém a ordem: para aqui e tenta de novo no próximo ciclo.
                log.warn("Falha ao publicar outbox {}: {}. Nova tentativa no próximo ciclo.",
                        evento.getId(), e.getMessage());
                return;
            }
        }
    }
}
