package com.example.demo.api.dto;

import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Datos para crear o actualizar un producto.
 *
 * @param stockInicial solo se usa al crear (se registra como ENTRADA "Stock inicial");
 *                     al actualizar se ignora: el stock cambia solo con movimientos
 */
public record ProductoSolicitud(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 150, message = "El nombre no puede superar los 150 caracteres")
        String nombre,
        @Size(max = 500, message = "La descripción no puede superar los 500 caracteres")
        String descripcion,
        @NotNull(message = "El precio es obligatorio")
        @PositiveOrZero(message = "El precio no puede ser negativo")
        Double precio,
        @PositiveOrZero(message = "El stock inicial no puede ser negativo")
        Integer stockInicial,
        @NotNull(message = "El stock mínimo es obligatorio")
        @PositiveOrZero(message = "El stock mínimo no puede ser negativo")
        Integer stockMinimo,
        @NotNull(message = "La categoría es obligatoria")
        Long categoriaId) {

    public Producto comoProducto(Long id) {
        Categoria categoria = new Categoria();
        categoria.setId(categoriaId);
        Producto p = new Producto(nombre, descripcion, precio, stockInicial == null ? 0 : stockInicial, categoria);
        p.setId(id);
        p.setStockMinimo(stockMinimo);
        return p;
    }
}
