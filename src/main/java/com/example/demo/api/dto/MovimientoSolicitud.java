package com.example.demo.api.dto;

import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.model.TipoDocumento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Datos para registrar un movimiento.
 *
 * @param proveedorId   opcional; solo se guarda en las ENTRADAS
 * @param operacion     opcional; OTROS si no se indica
 * @param costoUnitario obligatorio en las compras; las salidas usan siempre el costo promedio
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
        String observacion,
        TipoOperacion operacion,
        @PositiveOrZero(message = "El costo no puede ser negativo")
        @Digits(integer = 10, fraction = 6, message = "El costo admite como máximo 6 decimales")
        BigDecimal costoUnitario,
        TipoDocumento docTipo,
        @Size(max = 10, message = "La serie no puede superar los 10 caracteres")
        String docSerie,
        @Size(max = 20, message = "El número no puede superar los 20 caracteres")
        String docNumero,
        @PastOrPresent(message = "La fecha del documento no puede ser futura")
        LocalDate docFecha) {

    public Movimiento comoMovimiento() {
        Producto producto = new Producto();
        producto.setId(productoId);
        Movimiento m = new Movimiento(producto, tipo, cantidad, observacion);
        m.setOperacion(operacion);
        m.setCostoUnitario(costoUnitario);
        m.setDocTipo(docTipo);
        m.setDocSerie(docSerie);
        m.setDocNumero(docNumero);
        m.setDocFecha(docFecha);
        if (proveedorId != null) {
            Proveedor proveedor = new Proveedor();
            proveedor.setId(proveedorId);
            m.setProveedor(proveedor);
        }
        return m;
    }
}
