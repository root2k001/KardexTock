package com.example.demo.dto;

import com.example.demo.model.Movimiento;
import com.example.demo.model.TipoDocumento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Una línea del kardex: el movimiento y el saldo que dejó, en unidades y (si se conoce) en soles. */
public class FilaKardex {

    private final Movimiento movimiento;
    private final String detalle;
    private final int saldo;
    private final BigDecimal saldoValor;

    /** @param saldoValor valor del stock después del movimiento, o null si no se conoce */
    public FilaKardex(Movimiento movimiento, String detalle, int saldo, BigDecimal saldoValor) {
        this.movimiento = movimiento;
        this.detalle = detalle;
        this.saldo = saldo;
        this.saldoValor = saldoValor;
    }

    public LocalDateTime getFecha() {
        return movimiento.getFecha();
    }

    public TipoMovimiento getTipo() {
        return movimiento.getTipo();
    }

    public boolean isEsEntrada() {
        return getTipo() == TipoMovimiento.ENTRADA;
    }

    /** Observación y proveedor del movimiento; null si no tiene. */
    public String getDetalle() {
        return detalle;
    }

    /** Cantidad que entró, o null si fue una salida. */
    public Integer getEntrada() {
        return isEsEntrada() ? movimiento.getCantidad() : null;
    }

    /** Cantidad que salió, o null si fue una entrada. */
    public Integer getSalida() {
        return isEsEntrada() ? null : movimiento.getCantidad();
    }

    public int getSaldo() {
        return saldo;
    }

    /** Usuario que registró el movimiento; null en los movimientos antiguos. */
    public String getRegistradoPor() {
        return movimiento.getRegistradoPor();
    }

    /** OTROS si no se indicó. */
    public TipoOperacion getOperacion() {
        return movimiento.getOperacion() == null ? TipoOperacion.OTROS : movimiento.getOperacion();
    }

    /** "Factura F001-123", o null. */
    public String getDocumento() {
        return movimiento.getDocumento();
    }

    public TipoDocumento getDocTipo() {
        return movimiento.getDocTipo();
    }

    public String getDocSerie() {
        return movimiento.getDocSerie();
    }

    public String getDocNumero() {
        return movimiento.getDocNumero();
    }

    /** Fecha del documento o, si no hay, la del movimiento. */
    public LocalDate getFechaDocumento() {
        return movimiento.getDocFecha() != null ? movimiento.getDocFecha() : movimiento.getFecha().toLocalDate();
    }

    public boolean isAnulado() {
        return movimiento.isAnulado();
    }

    /** Costo de cada unidad que entró o salió; null si no se conoce. */
    public BigDecimal getCostoUnitario() {
        return movimiento.getCostoUnitario();
    }

    public BigDecimal getCostoTotal() {
        return movimiento.getCostoTotal();
    }

    public BigDecimal getSaldoValor() {
        return saldoValor;
    }

    /** Costo promedio después del movimiento; null si no se conoce o si no quedó stock. */
    public BigDecimal getSaldoCostoUnitario() {
        return Kardex.costoUnitario(saldoValor, saldo);
    }

    /** true si el movimiento se registró con costo y dejó un saldo valorizado. */
    public boolean isValorizada() {
        return movimiento.getSaldoValor() != null && movimiento.getCostoTotal() != null;
    }
}
