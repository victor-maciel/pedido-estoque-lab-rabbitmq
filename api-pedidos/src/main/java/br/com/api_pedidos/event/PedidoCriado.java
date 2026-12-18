package br.com.api_pedidos.event;

/**
 * Evento publicado quando um pedido é criado.
 *
 * Representa o fato de que um novo pedido foi registrado
 * na API e poderá ser processado por outros serviços.
 */
public record PedidoCriado(

        Long pedidoId,
        String cliente,
        String produto,
        Integer quantidade

) {
}