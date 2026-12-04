package com.example.demo.exception;

/**
 * Error de una regla de negocio (stock insuficiente, registro inexistente,
 * borrado no permitido...). Su mensaje está pensado para mostrarse al usuario.
 */
public class NegocioException extends RuntimeException {

    public NegocioException(String mensaje) {
        super(mensaje);
    }
}
