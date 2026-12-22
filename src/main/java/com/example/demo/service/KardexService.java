package com.example.demo.service;

import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.MovimientoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Arma el kardex (tarjeta de control de existencias) de un producto:
 * cada movimiento con su entrada o salida y el saldo acumulado.
 */
@Service
public class KardexService {

    @Autowired
    private ProductoService productoService;

    @Autowired
    private MovimientoRepository movimientoRepository;

    /**
     * @param desde primer día del período (inclusive), o null para desde el inicio
     * @param hasta último día del período (inclusive), o null para hasta hoy
     */
    @Transactional(readOnly = true)
    public Kardex generar(Long productoId, LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new NegocioException("La fecha \"desde\" no puede ser posterior a la fecha \"hasta\"");
        }
        Producto producto = productoService.buscarPorId(productoId);
        return armar(producto, movimientoRepository.findByProductoIdOrderByFechaAscIdAsc(productoId), desde, hasta);
    }

    /**
     * Kardex de cada producto con saldo o movimientos en el período, ordenados por nombre.
     * Lee todos los movimientos en una sola consulta, en vez de una por producto.
     */
    @Transactional(readOnly = true)
    public List<Kardex> generarTodos(LocalDate desde, LocalDate hasta) {
        Map<Long, List<Movimiento>> porProducto = movimientoRepository.findAllByOrderByFechaAscIdAsc().stream()
                .collect(Collectors.groupingBy(m -> m.getProducto().getId()));
        return productoService.buscarTodos(null, null, false).stream()
                .map(p -> armar(p, porProducto.getOrDefault(p.getId(), List.of()), desde, hasta))
                .filter(k -> k.getSaldoInicial() != 0 || !k.getFilas().isEmpty())
                .toList();
    }

    /** @param movimientos todos los movimientos del producto, en orden cronológico */
    private static Kardex armar(Producto producto, List<Movimiento> movimientos, LocalDate desde, LocalDate hasta) {
        // El saldo final del kardex completo debe ser el stock actual. Si no cuadra, la diferencia
        // es stock que el producto tenía antes de registrar movimientos: se muestra como apertura.
        int netoMovimientos = movimientos.stream().mapToInt(KardexService::efectoEnStock).sum();
        int saldoApertura = producto.getStock() - netoMovimientos;

        LocalDateTime inicio = desde == null ? null : desde.atStartOfDay();
        LocalDateTime fin = hasta == null ? null : hasta.plusDays(1).atStartOfDay();

        int saldoInicial = saldoApertura;
        BigDecimal valorInicial = valorAntesDe(0, saldoApertura, movimientos, producto);
        int saldo = saldoApertura;
        List<FilaKardex> filas = new ArrayList<>();

        for (int i = 0; i < movimientos.size(); i++) {
            Movimiento m = movimientos.get(i);
            if (fin != null && !m.getFecha().isBefore(fin)) {
                break; // posterior al período
            }
            saldo += efectoEnStock(m);
            BigDecimal valor = m.getSaldoValor() != null ? m.getSaldoValor()
                    : valorAntesDe(i + 1, saldo, movimientos, producto);
            if (inicio != null && m.getFecha().isBefore(inicio)) {
                saldoInicial = saldo; // anterior al período: solo cuenta para el saldo inicial
                valorInicial = valor;
                continue;
            }
            filas.add(new FilaKardex(m, detalle(m), saldo, valor));
        }

        return new Kardex(producto, producto.getCategoria().getNombre(), desde, hasta,
                saldoApertura, saldoInicial, valorInicial, filas);
    }

    /**
     * Valor del stock justo antes del movimiento {@code i}, o el valor actual del producto si ya no hay
     * más movimientos. Sirve cuando el saldo no quedó valorizado: el costo inicial se ingresó después.
     */
    private static BigDecimal valorAntesDe(int i, int saldo, List<Movimiento> movimientos, Producto producto) {
        if (saldo == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (i >= movimientos.size()) {
            return producto.getValorStock();
        }
        Movimiento m = movimientos.get(i);
        if (m.getSaldoValor() == null || m.getCostoTotal() == null) {
            return null;
        }
        return m.getTipo() == TipoMovimiento.ENTRADA ? m.getSaldoValor().subtract(m.getCostoTotal())
                : m.getSaldoValor().add(m.getCostoTotal());
    }

    private static int efectoEnStock(Movimiento m) {
        return m.getTipo() == TipoMovimiento.ENTRADA ? m.getCantidad() : -m.getCantidad();
    }

    private static String detalle(Movimiento m) {
        List<String> partes = new ArrayList<>();
        if (m.getObservacion() != null && !m.getObservacion().isBlank()) {
            partes.add(m.getObservacion());
        }
        if (m.getProveedor() != null) {
            partes.add("Proveedor: " + m.getProveedor().getRazonSocial());
        }
        return partes.isEmpty() ? null : String.join(" · ", partes);
    }
}
