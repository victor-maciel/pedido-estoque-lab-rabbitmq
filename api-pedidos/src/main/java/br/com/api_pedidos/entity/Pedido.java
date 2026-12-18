package br.com.api_pedidos.entity;

import br.com.api_pedidos.enums.StatusPedido;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;


/**
 * Entidade que representa um pedido no sistema.
 */

@Entity
@Table(name = "pedidos")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cliente")
    private String cliente;

    @Column(name = "produto")
    private String produto;

    @Column(name = "quantidade")
    private Integer quantidade;

    @Enumerated(EnumType.STRING)
    private StatusPedido status;

    @Column(name = "data_criacao")
    private LocalDateTime dataCriacao;

    /** Motivo da rejeição, informado pelo Estoque (nulo se não rejeitado). */
    @Column(name = "motivo")
    private String motivo;
}
