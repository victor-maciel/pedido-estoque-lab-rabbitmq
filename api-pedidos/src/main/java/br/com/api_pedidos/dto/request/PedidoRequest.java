package br.com.api_pedidos.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PedidoRequest(

        @NotBlank(message = "Cliente é obrigatório.")
        String cliente,

        @NotBlank(message = "Produto é obrigatório.")
        String produto,

        @NotNull(message = "Quantidade é obrigatória.")
        @Positive(message = "Quantidade deve ser maior que zero.")
        Integer quantidade

) {
}