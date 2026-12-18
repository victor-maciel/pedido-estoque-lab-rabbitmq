package br.com.api_pedidos.exception;


/**
 * Exceção utilizada para representar violações de regras de negócio.
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }

}