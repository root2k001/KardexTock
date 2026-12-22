package com.example.demo.api.dto;

import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Kardex de un producto en un período, tal como lo devuelve la API.
 *
 * @param valorizado true si se conoce el costo de todo el período; si no, los importes pueden venir en null
 */
public record KardexApi(Long productoId, String producto, String categoria, LocalDate desde, LocalDate hasta,
                        int saldoInicial, List<Fila> filas, int totalEntradas, int totalSalidas, int saldoFinal,
                        boolean valorizado, BigDecimal valorInicial, BigDecimal costoEntradas, BigDecimal costoSalidas,
                        BigDecimal valorFinal) {

    /** Una línea del kardex: entrada o salida (la otra es null) y el saldo que dejó. */
    public record Fila(LocalDateTime fecha, TipoMovimiento tipo, String detalle,
                       Integer entrada, Integer salida, int saldo, TipoOperacion operacion, String documento,
                       BigDecimal costoUnitario, BigDecimal costoTotal, BigDecimal saldoValor, boolean anulado) {

        static Fila de(FilaKardex f) {
            return new Fila(f.getFecha(), f.getTipo(), f.getDetalle(), f.getEntrada(), f.getSalida(), f.getSaldo(),
                    f.getOperacion(), f.getDocumento(), f.getCostoUnitario(), f.getCostoTotal(), f.getSaldoValor(),
                    f.isAnulado());
        }
    }

    public static KardexApi de(Kardex k) {
        return new KardexApi(k.getProducto().getId(), k.getProducto().getNombre(), k.getNombreCategoria(),
                k.getDesde(), k.getHasta(), k.getSaldoInicial(), k.getFilas().stream().map(Fila::de).toList(),
                k.getTotalEntradas(), k.getTotalSalidas(), k.getSaldoFinal(), k.isValorizado(),
                k.getValorInicial(), k.getCostoEntradas(), k.getCostoSalidas(), k.getValorFinal());
    }
}
