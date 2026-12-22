package com.example.demo.dto;

import com.example.demo.model.Producto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Kardex de un producto en un período: saldo inicial, movimientos y totales, en unidades y en soles. */
public class Kardex {

    private final Producto producto;
    private final String nombreCategoria;
    private final LocalDate desde;
    private final LocalDate hasta;
    private final int saldoApertura;
    private final int saldoInicial;
    private final BigDecimal valorInicial;
    private final List<FilaKardex> filas;
    private final int totalEntradas;
    private final int totalSalidas;

    /** @param valorInicial valor del saldo inicial, o null si no se conoce su costo */
    public Kardex(Producto producto, String nombreCategoria, LocalDate desde, LocalDate hasta,
                  int saldoApertura, int saldoInicial, BigDecimal valorInicial, List<FilaKardex> filas) {
        this.producto = producto;
        this.nombreCategoria = nombreCategoria;
        this.desde = desde;
        this.hasta = hasta;
        this.saldoApertura = saldoApertura;
        this.saldoInicial = saldoInicial;
        this.valorInicial = valorInicial;
        this.filas = filas;
        this.totalEntradas = filas.stream().map(FilaKardex::getEntrada).filter(Objects::nonNull).mapToInt(i -> i).sum();
        this.totalSalidas = filas.stream().map(FilaKardex::getSalida).filter(Objects::nonNull).mapToInt(i -> i).sum();
    }

    /** Valor ÷ cantidad con 6 decimales; null si no se conoce el valor o no hay unidades. */
    static BigDecimal costoUnitario(BigDecimal valor, int cantidad) {
        return valor == null || cantidad == 0 ? null
                : valor.divide(BigDecimal.valueOf(cantidad), 6, RoundingMode.HALF_UP);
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

    /** Valor del saldo inicial; null si no se conoce su costo. */
    public BigDecimal getValorInicial() {
        return valorInicial;
    }

    public BigDecimal getCostoInicial() {
        return costoUnitario(valorInicial, saldoInicial);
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

    /** true si se conoce el costo de todo el período: saldo inicial y cada movimiento. */
    public boolean isValorizado() {
        return valorInicial != null && filas.stream().allMatch(FilaKardex::isValorizada);
    }

    public BigDecimal getCostoEntradas() {
        return sumarCostos(true);
    }

    public BigDecimal getCostoSalidas() {
        return sumarCostos(false);
    }

    /** Valor del stock al final del período; null si no se conoce. */
    public BigDecimal getValorFinal() {
        return filas.isEmpty() ? valorInicial : filas.get(filas.size() - 1).getSaldoValor();
    }

    public BigDecimal getCostoFinal() {
        return costoUnitario(getValorFinal(), getSaldoFinal());
    }

    private BigDecimal sumarCostos(boolean entradas) {
        return filas.stream().filter(f -> f.isEsEntrada() == entradas).map(FilaKardex::getCostoTotal)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
