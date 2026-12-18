package br.com.api_estoque.event;

/**
 * Resultado do processamento de um pedido.
 *
 * Os nomes dos campos precisam ser iguais aos da API de Pedidos,
 * pois o JSON é o "contrato" entre os dois serviços.
 */
public record PedidoProcessado(

        Long pedidoId,
        String status,  // APROVADO ou REJEITADO
        String motivo   // preenchido só na rejeição

) {
}