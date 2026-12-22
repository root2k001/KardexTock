package com.example.demo.service;

import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.MovimientoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias del cálculo del kardex (sin base de datos): períodos vacíos,
 * productos sin movimientos, saldo de apertura y límites de las fechas.
 */
@ExtendWith(MockitoExtension.class)
class KardexServiceTest {

    private static final long PRODUCTO_ID = 1L;

    @Mock
    ProductoService productoService;

    @Mock
    MovimientoRepository movimientoRepository;

    @InjectMocks
    KardexService kardexService;

    private Producto producto(int stockActual) {
        Producto p = new Producto("Arroz", null, new BigDecimal("4.5"), stockActual, new Categoria("Abarrotes", null));
        p.setId(PRODUCTO_ID);
        return p;
    }

    private static Movimiento mov(TipoMovimiento tipo, int cantidad, LocalDateTime fecha) {
        Movimiento m = new Movimiento();
        m.setTipo(tipo);
        m.setCantidad(cantidad);
        m.setFecha(fecha);
        return m;
    }

    private void dado(int stockActual, Movimiento... movimientos) {
        when(productoService.buscarPorId(PRODUCTO_ID)).thenReturn(producto(stockActual));
        when(movimientoRepository.findByProductoIdOrderByFechaAscIdAsc(PRODUCTO_ID))
                .thenReturn(new ArrayList<>(List.of(movimientos)));
    }

    private static List<Integer> saldos(Kardex k) {
        return k.getFilas().stream().map(FilaKardex::getSaldo).toList();
    }

    // ============================================================ sin movimientos

    @Test
    void productoSinMovimientosYSinStockDaKardexVacio() {
        dado(0);

        Kardex k = kardexService.generar(PRODUCTO_ID, null, null);

        assertTrue(k.getFilas().isEmpty());
        assertEquals(0, k.getSaldoApertura());
        assertEquals(0, k.getSaldoInicial());
        assertEquals(0, k.getTotalEntradas());
        assertEquals(0, k.getTotalSalidas());
        assertEquals(0, k.getSaldoFinal());
        assertEquals("Abarrotes", k.getNombreCategoria());
    }

    @Test
    void productoSinMovimientosConStockLoMuestraComoApertura() {
        dado(7); // producto creado antes de que el stock inicial se registrara como ENTRADA

        Kardex k = kardexService.generar(PRODUCTO_ID, null, null);

        assertTrue(k.getFilas().isEmpty());
        assertEquals(7, k.getSaldoApertura());
        assertEquals(7, k.getSaldoInicial());
        assertEquals(7, k.getSaldoFinal());
    }

    // ============================================================ saldo de apertura

    @Test
    void saldoDeAperturaEsElStockQueLosMovimientosNoExplican() {
        // stock actual 10 = apertura 12 - salida 2
        dado(10, mov(TipoMovimiento.SALIDA, 2, LocalDateTime.of(2026, 5, 10, 9, 0)));

        Kardex k = kardexService.generar(PRODUCTO_ID, null, null);

        assertEquals(12, k.getSaldoApertura());
        assertEquals(12, k.getSaldoInicial());
        assertEquals(List.of(10), saldos(k));
        assertEquals(10, k.getSaldoFinal());
    }

    @Test
    void sinAperturaElSaldoArrancaEnCero() {
        dado(15,
                mov(TipoMovimiento.ENTRADA, 20, LocalDateTime.of(2026, 5, 1, 8, 0)),
                mov(TipoMovimiento.SALIDA, 8, LocalDateTime.of(2026, 5, 2, 8, 0)),
                mov(TipoMovimiento.ENTRADA, 3, LocalDateTime.of(2026, 5, 3, 8, 0)));

        Kardex k = kardexService.generar(PRODUCTO_ID, null, null);

        assertEquals(0, k.getSaldoApertura());
        assertEquals(List.of(20, 12, 15), saldos(k));
        assertEquals(23, k.getTotalEntradas());
        assertEquals(8, k.getTotalSalidas());
        assertEquals(15, k.getSaldoFinal());
    }

    @Test
    void aperturaSeSumaAlSaldoInicialDeUnPeriodoPosterior() {
        // apertura 5; ENTRADA 10 en abril (saldo 15); SALIDA 4 en mayo (saldo 11)
        dado(11,
                mov(TipoMovimiento.ENTRADA, 10, LocalDateTime.of(2026, 4, 10, 8, 0)),
                mov(TipoMovimiento.SALIDA, 4, LocalDateTime.of(2026, 5, 10, 8, 0)));

        Kardex k = kardexService.generar(PRODUCTO_ID, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31));

        assertEquals(5, k.getSaldoApertura());
        assertEquals(15, k.getSaldoInicial());
        assertEquals(List.of(11), saldos(k));
        assertEquals(11, k.getSaldoFinal());
    }

    // ============================================================ períodos vacíos

    @Test
    void periodoSinMovimientosConservaElSaldoAnterior() {
        dado(6,
                mov(TipoMovimiento.ENTRADA, 10, LocalDateTime.of(2026, 1, 5, 8, 0)),
                mov(TipoMovimiento.SALIDA, 4, LocalDateTime.of(2026, 1, 20, 8, 0)));

        Kardex k = kardexService.generar(PRODUCTO_ID, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

        assertTrue(k.getFilas().isEmpty());
        assertEquals(6, k.getSaldoInicial());
        assertEquals(0, k.getTotalEntradas());
        assertEquals(0, k.getTotalSalidas());
        assertEquals(6, k.getSaldoFinal());
    }

    @Test
    void periodoAnteriorAlPrimerMovimientoArrancaEnLaApertura() {
        dado(10, mov(TipoMovimiento.ENTRADA, 10, LocalDateTime.of(2026, 6, 1, 8, 0)));

        Kardex k = kardexService.generar(PRODUCTO_ID, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

        assertTrue(k.getFilas().isEmpty());
        assertEquals(0, k.getSaldoInicial());
        assertEquals(0, k.getSaldoFinal(), "lo posterior al período no se cuenta");
    }

    // ============================================================ límites de fechas

    @Test
    void ambasFechasSonInclusivasHastaLaMedianoche() {
        dado(7,
                mov(TipoMovimiento.ENTRADA, 1, LocalDateTime.of(2026, 2, 28, 23, 59, 59)), // antes
                mov(TipoMovimiento.ENTRADA, 2, LocalDateTime.of(2026, 3, 1, 0, 0)),        // primer instante
                mov(TipoMovimiento.ENTRADA, 3, LocalDateTime.of(2026, 3, 31, 23, 59, 59)), // último instante
                mov(TipoMovimiento.ENTRADA, 1, LocalDateTime.of(2026, 4, 1, 0, 0)));       // después

        Kardex k = kardexService.generar(PRODUCTO_ID, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

        assertEquals(1, k.getSaldoInicial());
        assertEquals(List.of(3, 6), saldos(k));
        assertEquals(5, k.getTotalEntradas());
        assertEquals(6, k.getSaldoFinal());
    }

    @Test
    void periodoDeUnSoloDia() {
        dado(4,
                mov(TipoMovimiento.ENTRADA, 5, LocalDateTime.of(2026, 7, 14, 10, 0)),
                mov(TipoMovimiento.SALIDA, 1, LocalDateTime.of(2026, 7, 15, 10, 0)));

        LocalDate dia = LocalDate.of(2026, 7, 15);
        Kardex k = kardexService.generar(PRODUCTO_ID, dia, dia);

        assertEquals(5, k.getSaldoInicial());
        assertEquals(List.of(4), saldos(k));
        assertEquals(1, k.getTotalSalidas());
    }

    @Test
    void soloDesdeIncluyeTodoLoPosterior() {
        dado(9,
                mov(TipoMovimiento.ENTRADA, 10, LocalDateTime.of(2026, 1, 1, 8, 0)),
                mov(TipoMovimiento.SALIDA, 1, LocalDateTime.of(2026, 12, 1, 8, 0)));

        Kardex k = kardexService.generar(PRODUCTO_ID, LocalDate.of(2026, 6, 1), null);

        assertEquals(10, k.getSaldoInicial());
        assertEquals(List.of(9), saldos(k));
    }

    @Test
    void soloHastaArrancaDesdeElInicio() {
        dado(9,
                mov(TipoMovimiento.ENTRADA, 10, LocalDateTime.of(2026, 1, 1, 8, 0)),
                mov(TipoMovimiento.SALIDA, 1, LocalDateTime.of(2026, 12, 1, 8, 0)));

        Kardex k = kardexService.generar(PRODUCTO_ID, null, LocalDate.of(2026, 6, 30));

        assertEquals(0, k.getSaldoInicial());
        assertEquals(List.of(10), saldos(k));
        assertEquals(10, k.getSaldoFinal());
    }

    @Test
    void desdePosteriorAHastaEsError() {
        NegocioException e = assertThrows(NegocioException.class, () ->
                kardexService.generar(PRODUCTO_ID, LocalDate.of(2026, 5, 2), LocalDate.of(2026, 5, 1)));
        assertTrue(e.getMessage().contains("no puede ser posterior"));
    }

    // ============================================================ detalle de cada fila

    @Test
    void filasSeparanEntradasDeSalidasYArmanElDetalle() {
        Movimiento entrada = mov(TipoMovimiento.ENTRADA, 10, LocalDateTime.of(2026, 5, 1, 8, 0));
        entrada.setObservacion("Compra semanal");
        entrada.setProveedor(new Proveedor("20123456786", "Distribuidora Andina SAC"));
        Movimiento salida = mov(TipoMovimiento.SALIDA, 3, LocalDateTime.of(2026, 5, 2, 8, 0));
        dado(7, entrada, salida);

        List<FilaKardex> filas = kardexService.generar(PRODUCTO_ID, null, null).getFilas();

        assertEquals(10, filas.get(0).getEntrada());
        assertNull(filas.get(0).getSalida());
        assertEquals("Compra semanal · Proveedor: Distribuidora Andina SAC", filas.get(0).getDetalle());
        assertNull(filas.get(1).getEntrada());
        assertEquals(3, filas.get(1).getSalida());
        assertNull(filas.get(1).getDetalle());
    }
}
