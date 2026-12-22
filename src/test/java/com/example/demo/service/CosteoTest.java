package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.example.demo.model.TipoMovimiento.ENTRADA;
import static com.example.demo.model.TipoMovimiento.SALIDA;
import static org.junit.jupiter.api.Assertions.*;

/** Promedio ponderado móvil, sin base de datos. */
class CosteoTest {

    private final Producto producto = new Producto("Arroz", null, new BigDecimal("20"), 0, new Categoria("Abarrotes", null));

    private Movimiento mover(TipoMovimiento tipo, int cantidad, String costoUnitario) {
        Movimiento m = new Movimiento(producto, tipo, cantidad, null);
        m.setCostoUnitario(costoUnitario == null ? null : new BigDecimal(costoUnitario));
        Costeo.aplicar(producto, m);
        return m;
    }

    private static void assertImporte(String esperado, BigDecimal actual) {
        assertNotNull(actual, "se esperaba " + esperado);
        assertEquals(0, new BigDecimal(esperado).compareTo(actual), "se esperaba " + esperado + " y fue " + actual);
    }

    @Test
    void lasEntradasPromedianYLasSalidasUsanElPromedio() {
        mover(ENTRADA, 100, "10");
        mover(ENTRADA, 50, "13");
        assertImporte("11", producto.getCostoPromedio());
        assertImporte("1650", producto.getValorStock());

        Movimiento venta = mover(SALIDA, 60, null);

        assertImporte("11", venta.getCostoUnitario());
        assertImporte("660", venta.getCostoTotal());
        assertImporte("990", venta.getSaldoValor());
        assertEquals(90, producto.getStock());
        assertImporte("11", producto.getCostoPromedio());
        assertImporte("990", producto.getValorStock());
    }

    @Test
    void elCostoIndicadoEnUnaSalidaSeIgnora() {
        mover(ENTRADA, 10, "5");
        assertImporte("5", mover(SALIDA, 2, "999").getCostoUnitario());
    }

    @Test
    void alAgotarseElStockNoQuedanCentimosPorRedondeo() {
        mover(ENTRADA, 1, "1");
        mover(ENTRADA, 2, "1.01"); // 3.02 entre 3 unidades: 1.006667
        mover(SALIDA, 1, null);
        mover(SALIDA, 1, null);
        mover(SALIDA, 1, null);
        assertEquals(0, producto.getStock());
        assertImporte("0", producto.getValorStock());
    }

    @Test
    void despuesDeAgotarseElPromedioEmpiezaDeNuevo() {
        mover(ENTRADA, 10, "5");
        mover(SALIDA, 10, null);
        mover(ENTRADA, 4, "8");
        assertImporte("8", producto.getCostoPromedio());
        assertImporte("32", producto.getValorStock());
    }

    @Test
    void unaEntradaSinCostoEntraAlPromedioActual() {
        mover(ENTRADA, 10, "5");
        Movimiento devolucion = mover(ENTRADA, 2, null);
        assertImporte("5", devolucion.getCostoUnitario());
        assertImporte("60", producto.getValorStock());
    }

    @Test
    void elStockSinCostoSoloSeControlaEnUnidades() {
        producto.setStock(12);
        assertTrue(producto.isSinCosto());

        Movimiento compra = mover(ENTRADA, 5, "3");
        assertImporte("15", compra.getCostoTotal());
        assertNull(compra.getSaldoValor(), "no se promedia con unidades de costo desconocido");
        Movimiento venta = mover(SALIDA, 4, null);
        assertNull(venta.getCostoTotal());
        assertEquals(13, producto.getStock());
        assertTrue(producto.isSinCosto());

        Costeo.asignarCostoInicial(producto, new BigDecimal("2"));
        assertImporte("26", producto.getValorStock());
        assertImporte("2", mover(SALIDA, 1, null).getCostoTotal());
    }

    @Test
    void elCostoInicialNoReemplazaUnCostoYaConocido() {
        mover(ENTRADA, 10, "5");
        assertThrows(NegocioException.class, () -> Costeo.asignarCostoInicial(producto, BigDecimal.ONE));
    }

    @Test
    void quitarUnaCompraASuCostoOriginalRecalculaElPromedio() {
        mover(ENTRADA, 10, "5");
        Movimiento compra = mover(ENTRADA, 10, "9");
        Movimiento anulacion = new Movimiento(producto, SALIDA, 10, null);

        Costeo.aplicar(producto, anulacion, compra.getCostoTotal());

        assertImporte("5", producto.getCostoPromedio());
        assertImporte("50", producto.getValorStock());
    }
}
