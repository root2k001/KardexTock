package com.example.demo.service;

import com.example.demo.config.EmpresaProperties;
import com.example.demo.config.UsuarioActual;
import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.service.excel.LibroSunat;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.YearMonth;
import java.util.List;

/** Exporta el registro de inventario permanente de un mes con la estructura de los formatos de la SUNAT. */
@Service
public class ReporteSunatService {

    private static final int MAX_NOMBRES = 5;

    private final KardexService kardexService;
    private final EmpresaProperties empresa;

    public ReporteSunatService(KardexService kardexService, EmpresaProperties empresa) {
        this.kardexService = kardexService;
        this.empresa = empresa;
    }

    /** @param productoId producto a exportar, o null para todos los que tuvieron saldo o movimientos */
    public byte[] generar(LibroSunat.Formato formato, YearMonth mes, Long productoId) {
        if (mes.isAfter(YearMonth.now())) {
            throw new NegocioException("El mes no puede ser futuro");
        }
        List<Kardex> kardex = productoId == null
                ? kardexService.generarTodos(mes.atDay(1), mes.atEndOfMonth())
                : List.of(kardexService.generar(productoId, mes.atDay(1), mes.atEndOfMonth()));
        if (kardex.isEmpty()) {
            throw new NegocioException("Ningún producto tuvo saldo ni movimientos en ese mes");
        }
        if (formato == LibroSunat.Formato.VALORIZADO) {
            exigirCostos(kardex);
        }
        try {
            return LibroSunat.generar(formato, empresa, mes, kardex, UsuarioActual.nombre());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el formato " + formato.getNumero(), e);
        }
    }

    private static void exigirCostos(List<Kardex> kardex) {
        List<String> sinCosto = kardex.stream().filter(k -> !k.isValorizado()).map(k -> k.getProducto().getNombre()).toList();
        if (!sinCosto.isEmpty()) {
            String nombres = String.join(", ", sinCosto.subList(0, Math.min(MAX_NOMBRES, sinCosto.size())));
            int otros = sinCosto.size() - MAX_NOMBRES;
            throw new NegocioException("No se puede generar el formato 13.1: hay saldos o movimientos sin costo ese mes en "
                    + nombres + (otros > 0 ? " y " + otros + " productos más" : ""));
        }
    }
}
