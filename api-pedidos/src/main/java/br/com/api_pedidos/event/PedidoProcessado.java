
package br.com.api_pedidos.event;

/**
 * Evento publicado pela API Estoque após processar um pedido.
 *
 * Informa se o pedido foi aprovado ou rejeitado.
 */
public record PedidoProcessado(

        Long pedidoId,
        String status,
        String motivo

) {
}
