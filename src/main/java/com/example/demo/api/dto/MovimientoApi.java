package com.example.demo.api.dto;

import com.example.demo.model.Movimiento;
import com.example.demo.model.TipoMovimiento;

import java.time.LocalDateTime;

/** Movimiento de inventario tal como lo devuelve la API. */
public record MovimientoApi(Long id, LocalDateTime fecha, TipoMovimiento tipo, int cantidad,
                            Long productoId, String producto, Long proveedorId, String proveedor,
                            String observacion, String registradoPor) {

    public static MovimientoApi de(Movimiento m) {
        return new MovimientoApi(m.getId(), m.getFecha(), m.getTipo(), m.getCantidad(),
                m.getProducto().getId(), m.getProducto().getNombre(),
                m.getProveedor() == null ? null : m.getProveedor().getId(),
                m.getProveedor() == null ? null : m.getProveedor().getRazonSocial(),
                m.getObservacion(), m.getRegistradoPor());
    }
}
