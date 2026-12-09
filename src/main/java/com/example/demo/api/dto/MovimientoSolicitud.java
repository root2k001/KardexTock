package com.example.demo.api.dto;

import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.model.TipoMovimiento;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Datos para registrar un movimiento.
 *
 * @param proveedorId opcional; solo se guarda en las ENTRADAS
 */
public record MovimientoSolicitud(
        @NotNull(message = "El producto es obligatorio")
        Long productoId,
        @NotNull(message = "El tipo es obligatorio (ENTRADA o SALIDA)")
        TipoMovimiento tipo,
        @NotNull(message = "La cantidad es obligatoria")
        @Positive(message = "La cantidad debe ser mayor que cero")
        Integer cantidad,
        Long proveedorId,
        @Size(max = 500, message = "La observación no puede superar los 500 caracteres")
        String observacion) {

    public Movimiento comoMovimiento() {
        Producto producto = new Producto();
        producto.setId(productoId);
        Movimiento m = new Movimiento(producto, tipo, cantidad, observacion);
        if (proveedorId != null) {
            Proveedor proveedor = new Proveedor();
            proveedor.setId(proveedorId);
            m.setProveedor(proveedor);
        }
        return m;
    }
}
