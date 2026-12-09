package com.example.demo.dto;

import com.example.demo.model.Producto;

import java.time.LocalDate;
import java.util.List;

/** Kardex de un producto en un período: saldo inicial, movimientos y totales. */
public class Kardex {

    private final Producto producto;
    private final String nombreCategoria;
    private final LocalDate desde;
    private final LocalDate hasta;
    private final int saldoApertura;
    private final int saldoInicial;
    private final List<FilaKardex> filas;
    private final int totalEntradas;
    private final int totalSalidas;

    public Kardex(Producto producto, String nombreCategoria, LocalDate desde, LocalDate hasta,
                  int saldoApertura, int saldoInicial, List<FilaKardex> filas,
                  int totalEntradas, int totalSalidas) {
        this.producto = producto;
        this.nombreCategoria = nombreCategoria;
        this.desde = desde;
        this.hasta = hasta;
        this.saldoApertura = saldoApertura;
        this.saldoInicial = saldoInicial;
        this.filas = filas;
        this.totalEntradas = totalEntradas;
        this.totalSalidas = totalSalidas;
    }

    public Producto getProducto() {
        return producto;
    }

    public String getNombreCategoria() {
        return nombreCategoria;
    }

    public LocalDate getDesde() {
        return desde;
    }

    public LocalDate getHasta() {
        return hasta;
    }

    /**
     * Stock que el producto ya tenía antes de su primer movimiento registrado
     * (productos creados antes de que el stock inicial se registrara como ENTRADA).
     * Normalmente es 0.
     */
    public int getSaldoApertura() {
        return saldoApertura;
    }

    /** Saldo al inicio del período consultado. */
    public int getSaldoInicial() {
        return saldoInicial;
    }

    public List<FilaKardex> getFilas() {
        return filas;
    }

    public int getTotalEntradas() {
        return totalEntradas;
    }

    public int getTotalSalidas() {
        return totalSalidas;
    }

    /** Saldo al final del período: saldo inicial + entradas - salidas. */
    public int getSaldoFinal() {
        return saldoInicial + totalEntradas - totalSalidas;
    }
}
