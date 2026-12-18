package br.com.api_pedidos.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Evento aguardando publicação no RabbitMQ (padrão Transactional Outbox).
 *
 * É gravado na mesma transação do pedido; o OutboxRelay o publica depois.
 */
@Entity
@Table(name = "outbox_eventos")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxEvento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Routing key usada na publicação (ex.: pedido.criado). */
    private String routingKey;

    /** Identificador da mensagem (id do pedido), vira o messageId. */
    private String mensagemId;

    @Column(columnDefinition = "TEXT")
    private String payload;

    @Column(name = "criado_em")
    private LocalDateTime criadoEm;

    @Column(name = "publicado_em")
    private LocalDateTime publicadoEm;
}
