package com.example.demo.api.dto;

import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoExistencia;
import com.example.demo.model.UnidadMedida;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Datos para crear o actualizar un producto.
 *
 * @param stockInicial solo se usa al crear (se registra como ENTRADA "Stock inicial");
 *                     al actualizar se ignora: el stock cambia solo con movimientos
 * @param codigo       opcional; si falta al crear, se genera uno (P00001)
 * @param costoInicial opcional; costo de cada unidad del stock inicial
 */
public record ProductoSolicitud(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 150, message = "El nombre no puede superar los 150 caracteres")
        String nombre,
        @Size(max = 500, message = "La descripción no puede superar los 500 caracteres")
        String descripcion,
        @NotNull(message = "El precio es obligatorio")
        @PositiveOrZero(message = "El precio no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El precio admite como máximo 10 enteros y 2 decimales")
        BigDecimal precio,
        @PositiveOrZero(message = "El stock inicial no puede ser negativo")
        Integer stockInicial,
        @NotNull(message = "El stock mínimo es obligatorio")
        @PositiveOrZero(message = "El stock mínimo no puede ser negativo")
        Integer stockMinimo,
        @NotNull(message = "La categoría es obligatoria")
        Long categoriaId,
        @Size(max = 30, message = "El código no puede superar los 30 caracteres")
        String codigo,
        UnidadMedida unidadMedida,
        TipoExistencia tipoExistencia,
        @PositiveOrZero(message = "El costo no puede ser negativo")
        @Digits(integer = 10, fraction = 6, message = "El costo admite como máximo 6 decimales")
        BigDecimal costoInicial) {

    public Producto comoProducto(Long id) {
        Categoria categoria = new Categoria();
        categoria.setId(categoriaId);
        Producto p = new Producto(nombre, descripcion, precio, stockInicial == null ? 0 : stockInicial, categoria);
        p.setId(id);
        p.setStockMinimo(stockMinimo);
        p.setCodigo(codigo);
        p.setCostoInicial(costoInicial);
        // Al crear, si faltan se usan los valores por defecto; al actualizar, null conserva los que tenía
        if (unidadMedida != null || id != null) {
            p.setUnidadMedida(unidadMedida);
        }
        if (tipoExistencia != null || id != null) {
            p.setTipoExistencia(tipoExistencia);
        }
        return p;
    }
}
