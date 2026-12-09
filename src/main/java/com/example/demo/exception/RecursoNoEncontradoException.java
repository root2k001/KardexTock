package com.example.demo.exception;

/**
 * El registro solicitado no existe (producto, categoría, proveedor, movimiento...).
 * Es una NegocioException, así que las pantallas la muestran igual que cualquier
 * otro error; la API REST la responde con 404.
 */
public class RecursoNoEncontradoException extends NegocioException {

    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}
