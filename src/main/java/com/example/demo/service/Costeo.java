package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Promedio ponderado móvil: cada entrada recalcula el costo promedio y cada salida sale a ese costo.
 * <p>
 * Un producto con stock pero sin costo conocido ({@link Producto#isSinCosto()}) se sigue controlando
 * solo en unidades, hasta que un administrador ingrese su costo inicial o su stock llegue a cero.
 */
final class Costeo {

    private static final int DECIMALES_COSTO = 6;
    private static final int DECIMALES_IMPORTE = 2;
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(DECIMALES_IMPORTE);

    private Costeo() {
    }

    /** Aplica el movimiento al stock y al costo del producto, y completa los costos del movimiento. */
    static void aplicar(Producto producto, Movimiento movimiento) {
        aplicar(producto, movimiento, null);
    }

    /**
     * @param costoTotalFijo costo con el que debe entrar o salir la mercadería (al anular se usa el del
     *                       movimiento original), o null para calcularlo
     */
    static void aplicar(Producto producto, Movimiento movimiento, BigDecimal costoTotalFijo) {
        int cantidad = movimiento.getCantidad();
        boolean esEntrada = movimiento.getTipo() == TipoMovimiento.ENTRADA;
        int stockNuevo = esEntrada ? Math.addExact(producto.getStock(), cantidad) : producto.getStock() - cantidad;

        if (producto.isSinCosto()) {
            // No se puede promediar con unidades de costo desconocido; el costo de la compra queda anotado
            movimiento.setCostoTotal(esEntrada ? importe(cantidad, movimiento.getCostoUnitario()) : null);
            movimiento.setCostoUnitario(esEntrada ? movimiento.getCostoUnitario() : null);
            movimiento.setSaldoValor(null);
            producto.setStock(stockNuevo);
            return;
        }
        BigDecimal valorActual = producto.getValorStock() == null ? CERO : producto.getValorStock();
        if (esEntrada) {
            entrada(producto, movimiento, costoTotalFijo, valorActual, stockNuevo);
        } else {
            salida(producto, movimiento, costoTotalFijo, valorActual, stockNuevo);
        }
        producto.setStock(stockNuevo);
    }

    private static void entrada(Producto producto, Movimiento m, BigDecimal costoTotalFijo,
                                BigDecimal valorActual, int stockNuevo) {
        BigDecimal unitario = m.getCostoUnitario() != null ? m.getCostoUnitario() : producto.getCostoPromedio();
        BigDecimal total = costoTotalFijo != null ? costoTotalFijo : importe(m.getCantidad(), unitario);
        if (total == null) {
            m.setSaldoValor(null); // primera entrada sin costo: el producto queda solo en unidades
            producto.setValorStock(null);
            return;
        }
        BigDecimal valorNuevo = valorActual.add(total);
        m.setCostoUnitario(costoTotalFijo != null ? dividir(total, m.getCantidad()) : unitario);
        m.setCostoTotal(total);
        m.setSaldoValor(valorNuevo);
        producto.setValorStock(valorNuevo);
        producto.setCostoPromedio(dividir(valorNuevo, stockNuevo));
    }

    private static void salida(Producto producto, Movimiento m, BigDecimal costoTotalFijo,
                               BigDecimal valorActual, int stockNuevo) {
        BigDecimal total;
        if (stockNuevo == 0) {
            total = valorActual; // la última salida se lleva todo el valor: no quedan céntimos por redondeo
        } else if (costoTotalFijo != null) {
            total = costoTotalFijo;
            if (total.compareTo(valorActual) > 0) {
                throw new NegocioException("No se puede anular: el valor del stock de \"" + producto.getNombre()
                        + "\" quedaría en negativo. Registre un ajuste en su lugar");
            }
        } else {
            total = importe(m.getCantidad(), producto.getCostoPromedio()).min(valorActual);
        }
        BigDecimal valorNuevo = valorActual.subtract(total);
        m.setCostoUnitario(dividir(total, m.getCantidad()));
        m.setCostoTotal(total);
        m.setSaldoValor(valorNuevo);
        producto.setValorStock(valorNuevo);
        if (costoTotalFijo != null && stockNuevo > 0) {
            // Quitar una compra a su costo original cambia el promedio de lo que queda
            producto.setCostoPromedio(dividir(valorNuevo, stockNuevo));
        }
    }

    /** Valoriza el stock que ya existía sin costo. */
    static void asignarCostoInicial(Producto producto, BigDecimal costoUnitario) {
        if (!producto.isSinCosto()) {
            throw new NegocioException("El producto \"" + producto.getNombre() + "\" ya tiene costo o no tiene stock");
        }
        producto.setCostoPromedio(costoUnitario.setScale(DECIMALES_COSTO, RoundingMode.HALF_UP));
        producto.setValorStock(importe(producto.getStock(), costoUnitario));
    }

    private static BigDecimal importe(int cantidad, BigDecimal costoUnitario) {
        return costoUnitario == null ? null
                : costoUnitario.multiply(BigDecimal.valueOf(cantidad)).setScale(DECIMALES_IMPORTE, RoundingMode.HALF_UP);
    }

    private static BigDecimal dividir(BigDecimal importe, int cantidad) {
        return importe.divide(BigDecimal.valueOf(cantidad), DECIMALES_COSTO, RoundingMode.HALF_UP);
    }
}
