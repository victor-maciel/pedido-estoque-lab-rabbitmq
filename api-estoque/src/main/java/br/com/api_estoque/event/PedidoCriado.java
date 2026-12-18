package br.com.api_estoque.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PedidoCriado {

    private Long pedidoId;

    private String cliente;

    private String produto;

    private Integer quantidade;
}