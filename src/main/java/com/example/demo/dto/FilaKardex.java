package com.example.demo.dto;

import com.example.demo.model.TipoMovimiento;

import java.time.LocalDateTime;

/** Una línea del kardex: el movimiento y el saldo que dejó. */
public class FilaKardex {

    private final LocalDateTime fecha;
    private final TipoMovimiento tipo;
    private final String detalle;
    private final Integer entrada;
    private final Integer salida;
    private final int saldo;
    private final String registradoPor;

    public FilaKardex(LocalDateTime fecha, TipoMovimiento tipo, String detalle,
                      Integer entrada, Integer salida, int saldo, String registradoPor) {
        this.fecha = fecha;
        this.tipo = tipo;
        this.detalle = detalle;
        this.entrada = entrada;
        this.salida = salida;
        this.saldo = saldo;
        this.registradoPor = registradoPor;
    }

    public LocalDateTime getFecha() {
        return fecha;
    }

    public TipoMovimiento getTipo() {
        return tipo;
    }

    /** Observación y proveedor del movimiento; null si no tiene. */
    public String getDetalle() {
        return detalle;
    }

    /** Cantidad que entró, o null si fue una salida. */
    public Integer getEntrada() {
        return entrada;
    }

    /** Cantidad que salió, o null si fue una entrada. */
    public Integer getSalida() {
        return salida;
    }

    public int getSaldo() {
        return saldo;
    }

    /** Usuario que registró el movimiento; null en los movimientos antiguos. */
    public String getRegistradoPor() {
        return registradoPor;
    }
}
