package com.example.demo.service;

/**
 * Se publica cuando una salida deja un producto en su stock mínimo o por debajo
 * (y antes del movimiento estaba por encima).
 *
 * @param productoId    id del producto
 * @param producto      nombre del producto
 * @param stock         stock que quedó después del movimiento
 * @param stockMinimo   stock mínimo del producto
 * @param registradoPor usuario que registró la salida
 */
public record StockCriticoEvento(Long productoId, String producto, int stock, int stockMinimo,
                                 String registradoPor) {
}
