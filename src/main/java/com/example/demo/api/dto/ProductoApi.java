package com.example.demo.api.dto;

import com.example.demo.model.Producto;
import com.example.demo.model.TipoExistencia;
import com.example.demo.model.UnidadMedida;

import java.math.BigDecimal;

/** Producto tal como lo devuelve la API. costoPromedio y valorStock son null si no se conoce el costo. */
public record ProductoApi(Long id, String codigo, String nombre, String descripcion, BigDecimal precio,
                          UnidadMedida unidadMedida, TipoExistencia tipoExistencia,
                          int stock, int stockMinimo, boolean stockCritico,
                          BigDecimal costoPromedio, BigDecimal valorStock,
                          Long categoriaId, String categoria) {

    public static ProductoApi de(Producto p) {
        return new ProductoApi(p.getId(), p.getCodigo(), p.getNombre(), p.getDescripcion(), p.getPrecio(),
                p.getUnidadMedida(), p.getTipoExistencia(),
                p.getStock(), p.getStockMinimo(), p.isStockBajo(), p.getCostoPromedio(), p.getValorStock(),
                p.getCategoria().getId(), p.getCategoria().getNombre());
    }
}
