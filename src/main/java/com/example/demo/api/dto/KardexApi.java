package com.example.demo.api.dto;

import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.model.TipoMovimiento;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Kardex de un producto en un período, tal como lo devuelve la API. */
public record KardexApi(Long productoId, String producto, String categoria, LocalDate desde, LocalDate hasta,
                        int saldoInicial, List<Fila> filas, int totalEntradas, int totalSalidas, int saldoFinal) {

    /** Una línea del kardex: entrada o salida (la otra es null) y el saldo que dejó. */
    public record Fila(LocalDateTime fecha, TipoMovimiento tipo, String detalle,
                       Integer entrada, Integer salida, int saldo) {

        static Fila de(FilaKardex f) {
            return new Fila(f.getFecha(), f.getTipo(), f.getDetalle(), f.getEntrada(), f.getSalida(), f.getSaldo());
        }
    }

    public static KardexApi de(Kardex k) {
        return new KardexApi(k.getProducto().getId(), k.getProducto().getNombre(), k.getNombreCategoria(),
                k.getDesde(), k.getHasta(), k.getSaldoInicial(), k.getFilas().stream().map(Fila::de).toList(),
                k.getTotalEntradas(), k.getTotalSalidas(), k.getSaldoFinal());
    }
}
