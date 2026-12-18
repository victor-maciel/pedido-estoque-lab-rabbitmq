package br.com.api_pedidos.dto.response;

import java.time.LocalDateTime;

public record PedidoResponse(

        Long id,
        String cliente,
        String produto,
        Integer quantidade,
        String status,
        LocalDateTime dataCriacao,
        String motivo

) {
}