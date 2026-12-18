package br.com.api_pedidos.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record ApiResponse<T> (

    boolean success,
    String message,
    LocalDateTime timestamp,
    T data
) {
}
