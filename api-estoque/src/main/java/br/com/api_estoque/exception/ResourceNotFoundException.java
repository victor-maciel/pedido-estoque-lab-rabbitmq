package br.com.api_estoque.exception;

/**
 * Indica que o recurso solicitado não foi encontrado.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}