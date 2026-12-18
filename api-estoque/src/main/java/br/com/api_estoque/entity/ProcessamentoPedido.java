package br.com.api_estoque.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "processamentos_pedido")
@Getter
@NoArgsConstructor   // exigido pelo JPA
@AllArgsConstructor
public class ProcessamentoPedido {

    // Sem @GeneratedValue: o id vem do evento.
    @Id
    @Column(name = "pedido_id")
    private Long pedidoId;

    private String status;

    private String motivo;

    @Column(name = "processado_em")
    private LocalDateTime processadoEm;
}