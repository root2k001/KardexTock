package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Una versión del producto en su historial de auditoría.
 *
 * @param fecha       cuándo se hizo el cambio
 * @param usuario     quién lo hizo ("sistema" si no había sesión iniciada)
 * @param accion      "Creado", "Modificado" o "Eliminado"
 * @param nombre      datos del producto tal como quedaron después del cambio
 * @param cambios     qué cambió respecto a la versión anterior, p. ej. "Precio: S/ 4.00 → S/ 4.50"
 */
public record CambioProducto(LocalDateTime fecha, String usuario, String accion,
                             String nombre, String categoria, BigDecimal precio, Integer stockMinimo,
                             List<String> cambios) {
}
