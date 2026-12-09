package com.example.demo.api.dto;

import com.example.demo.model.Producto;

/** Producto tal como lo devuelve la API. */
public record ProductoApi(Long id, String nombre, String descripcion, Double precio,
                          int stock, int stockMinimo, boolean stockCritico,
                          Long categoriaId, String categoria) {

    public static ProductoApi de(Producto p) {
        return new ProductoApi(p.getId(), p.getNombre(), p.getDescripcion(), p.getPrecio(),
                p.getStock(), p.getStockMinimo(), p.isStockBajo(),
                p.getCategoria().getId(), p.getCategoria().getNombre());
    }
}
