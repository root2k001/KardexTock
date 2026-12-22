package com.example.demo.api.dto;

import com.example.demo.model.Movimiento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Movimiento de inventario tal como lo devuelve la API.
 *
 * @param anulaA id del movimiento que este anula, o null
 */
public record MovimientoApi(Long id, LocalDateTime fecha, TipoMovimiento tipo, int cantidad,
                            Long productoId, String producto, Long proveedorId, String proveedor,
                            String observacion, String registradoPor,
                            TipoOperacion operacion, String documento, LocalDate docFecha,
                            BigDecimal costoUnitario, BigDecimal costoTotal,
                            boolean anulado, Long anulaA) {

    public static MovimientoApi de(Movimiento m) {
        return new MovimientoApi(m.getId(), m.getFecha(), m.getTipo(), m.getCantidad(),
                m.getProducto().getId(), m.getProducto().getNombre(),
                m.getProveedor() == null ? null : m.getProveedor().getId(),
                m.getProveedor() == null ? null : m.getProveedor().getRazonSocial(),
                m.getObservacion(), m.getRegistradoPor(),
                m.getOperacion(), m.getDocumento(), m.getDocFecha(),
                m.getCostoUnitario(), m.getCostoTotal(),
                m.isAnulado(), m.getAnulaA() == null ? null : m.getAnulaA().getId());
    }
}
