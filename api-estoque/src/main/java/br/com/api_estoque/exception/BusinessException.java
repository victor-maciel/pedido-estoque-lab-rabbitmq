package br.com.api_estoque.exception;

/**
 * Representa uma violação de regra de negócio.
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }

    /**
     * Outros exemplos de regras
     *
     * Quantidade insuficiente em estoque
     * Produto não pode ser removido
     * Operação não permitida

     */


}