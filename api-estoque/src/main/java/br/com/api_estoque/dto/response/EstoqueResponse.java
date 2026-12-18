package br.com.api_estoque.dto.response;

import java.time.LocalDateTime;

public record EstoqueResponse(

        Long id,
        String produto,
        Integer quantidade,
        LocalDateTime dataAtualizacao

) {
}