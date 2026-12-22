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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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
        List<Movimiento> movimientos = movimientoRepository.findByProductoIdOrderByFechaAscIdAsc(productoId);

        // El saldo final del kardex completo debe ser el stock actual. Si no cuadra, la diferencia
        // es stock que el producto tenía antes de registrar movimientos: se muestra como apertura.
        int netoMovimientos = movimientos.stream().mapToInt(KardexService::efectoEnStock).sum();
        int saldoApertura = producto.getStock() - netoMovimientos;

        LocalDateTime inicio = desde == null ? null : desde.atStartOfDay();
        LocalDateTime fin = hasta == null ? null : hasta.plusDays(1).atStartOfDay();

        int saldoInicial = saldoApertura;
        int saldo = saldoApertura;
        int totalEntradas = 0;
        int totalSalidas = 0;
        List<FilaKardex> filas = new ArrayList<>();

        for (Movimiento m : movimientos) {
            if (fin != null && !m.getFecha().isBefore(fin)) {
                break; // posterior al período
            }
            saldo += efectoEnStock(m);
            if (inicio != null && m.getFecha().isBefore(inicio)) {
                saldoInicial = saldo; // anterior al período: solo cuenta para el saldo inicial
                continue;
            }
            boolean esEntrada = m.getTipo() == TipoMovimiento.ENTRADA;
            if (esEntrada) {
                totalEntradas += m.getCantidad();
            } else {
                totalSalidas += m.getCantidad();
            }
            filas.add(new FilaKardex(m.getFecha(), m.getTipo(), detalle(m),
                    esEntrada ? m.getCantidad() : null,
                    esEntrada ? null : m.getCantidad(),
                    saldo, m.getRegistradoPor()));
        }

        return new Kardex(producto, producto.getCategoria().getNombre(), desde, hasta,
                saldoApertura, saldoInicial, filas, totalEntradas, totalSalidas);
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
