package com.example.demo.service;

import com.example.demo.config.EmpresaProperties;
import com.example.demo.config.UsuarioActual;
import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.service.excel.EstilosExcel;
import com.example.demo.service.excel.HojaReporte;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static com.example.demo.service.excel.HojaReporte.fecha;
import static com.example.demo.service.excel.HojaReporte.formula;
import static com.example.demo.service.excel.HojaReporte.numero;
import static com.example.demo.service.excel.HojaReporte.ref;
import static com.example.demo.service.excel.HojaReporte.texto;

/**
 * Genera los reportes en Excel (.xlsx) con Apache POI: el kardex de un producto, la lista de
 * movimientos y el inventario general. Los saldos y totales son fórmulas, para poder revisarlos.
 * El formato común (cabecera, impresión, estilos) está en {@link HojaReporte}.
 */
@Service
public class ReporteExcelService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired
    private MovimientoService movimientoService;

    @Autowired
    private ProductoService productoService;

    @Autowired
    private CategoriaService categoriaService;

    @Autowired
    private EmpresaProperties empresa;

    // ------------------------------------------------------------------ Kardex

    public byte[] generarKardex(Kardex kardex) {
        final int entrada = 5, salida = 6, saldo = 7;
        try (HojaReporte hoja = new HojaReporte("Kardex", "KARDEX DE PRODUCTO", empresa, UsuarioActual.nombre(),
                6, 17, 12, 46, 16, 12, 12, 12)) {
            EstilosExcel e = hoja.estilos();
            Producto producto = kardex.getProducto();
            hoja.dato("Producto:", producto.getNombre());
            hoja.dato("Categoría:", kardex.getNombreCategoria());
            hoja.dato("Stock actual:", producto.getStock() + " unidades (mínimo: " + producto.getStockMinimo() + ")");
            hoja.dato("Período:", describirPeriodo(kardex.getDesde(), kardex.getHasta()));
            hoja.encabezado("N°", "Fecha", "Tipo", "Detalle", "Registrado por",
                    "Entradas (und.)", "Salidas (und.)", "Saldo (und.)");

            Row inicial = hoja.filaResumen(describirSaldoInicial(kardex), saldo - 1);
            numero(inicial, saldo, kardex.getSaldoInicial(), e.resumenEntero);
            int filaInicial = hoja.ultimaFila();

            int n = 1;
            for (FilaKardex f : kardex.getFilas()) {
                Row r = hoja.nuevaFila();
                int fila = hoja.ultimaFila();
                numero(r, 0, n++, e.centro);
                fecha(r, 1, f.getFecha(), e.fechaHora);
                tipo(r, 2, f.getTipo(), e);
                texto(r, 3, f.getDetalle(), e.texto);
                texto(r, 4, f.getRegistradoPor(), e.texto);
                numero(r, entrada, f.getEntrada(), e.entero);
                numero(r, salida, f.getSalida(), e.entero);
                formula(r, saldo, ref(saldo, fila - 1) + "+" + ref(entrada, fila) + "-" + ref(salida, fila), e.enteroNegrita);
            }
            if (kardex.getFilas().isEmpty()) {
                hoja.sinDatos("Sin movimientos en el período");
            }

            int ultima = hoja.ultimaFila();
            Row totales = hoja.filaResumen("TOTALES Y SALDO FINAL", entrada - 1);
            int filaTotales = hoja.ultimaFila();
            // El rango incluye la fila del saldo inicial (vacía en estas columnas): así nunca queda sin filas
            formula(totales, entrada, rango("SUM(", entrada, filaInicial, ultima), e.resumenEntero);
            formula(totales, salida, rango("SUM(", salida, filaInicial, ultima), e.resumenEntero);
            formula(totales, saldo, ref(saldo, filaInicial) + "+" + ref(entrada, filaTotales) + "-" + ref(salida, filaTotales),
                    e.resumenEntero);
            return hoja.comoBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el Excel del kardex", ex);
        }
    }

    // ------------------------------------------------------------- Movimientos

    @Transactional(readOnly = true)
    public byte[] generarMovimientos(FiltroMovimientos filtro) {
        final int entrada = 5, salida = 6;
        List<Movimiento> movimientos = movimientoService.buscarTodos(filtro);
        try (HojaReporte hoja = new HojaReporte("Movimientos", "REPORTE DE MOVIMIENTOS DE INVENTARIO", empresa,
                UsuarioActual.nombre(), 6, 17, 32, 18, 12, 12, 12, 28, 36, 16)) {
            EstilosExcel e = hoja.estilos();
            hoja.dato("Filtros:", describirFiltro(filtro));
            hoja.dato("Registros:", String.valueOf(movimientos.size()));
            hoja.encabezado("N°", "Fecha", "Producto", "Categoría", "Tipo", "Entradas (und.)", "Salidas (und.)",
                    "Proveedor", "Observación", "Registrado por");

            int n = 1;
            for (Movimiento m : movimientos) {
                boolean esEntrada = m.getTipo() == TipoMovimiento.ENTRADA;
                Row r = hoja.nuevaFila();
                numero(r, 0, n++, e.centro);
                fecha(r, 1, m.getFecha(), e.fechaHora);
                texto(r, 2, m.getProducto().getNombre(), e.texto);
                texto(r, 3, m.getProducto().getCategoria().getNombre(), e.texto);
                tipo(r, 4, m.getTipo(), e);
                numero(r, entrada, esEntrada ? m.getCantidad() : null, e.entero);
                numero(r, salida, esEntrada ? null : m.getCantidad(), e.entero);
                texto(r, 7, m.getProveedor() == null ? "" : m.getProveedor().getRazonSocial(), e.texto);
                texto(r, 8, m.getObservacion(), e.texto);
                texto(r, 9, m.getRegistradoPor(), e.texto);
            }
            if (movimientos.isEmpty()) {
                hoja.sinDatos("No hay movimientos con estos filtros");
            } else {
                hoja.autofiltro();
            }

            int primera = hoja.primeraFila();
            int ultima = hoja.ultimaFila();
            Row totales = hoja.filaResumen("TOTALES", entrada - 1);
            formula(totales, entrada, rango("SUBTOTAL(9,", entrada, primera, ultima), e.resumenEntero);
            formula(totales, salida, rango("SUBTOTAL(9,", salida, primera, ultima), e.resumenEntero);
            return hoja.comoBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el Excel de movimientos", ex);
        }
    }

    // -------------------------------------------------------------- Inventario

    /** Stock actual de los productos que cumplen los filtros de la lista de productos. */
    @Transactional(readOnly = true)
    public byte[] generarInventario(String textoBuscado, Long categoriaId, boolean soloStockCritico) {
        final int stock = 3, precio = 6, valor = 7;
        List<Producto> productos = productoService.buscarTodos(textoBuscado, categoriaId, soloStockCritico);
        try (HojaReporte hoja = new HojaReporte("Inventario", "INVENTARIO GENERAL", empresa, UsuarioActual.nombre(),
                6, 46, 24, 12, 12, 13, 15, 18)) {
            EstilosExcel e = hoja.estilos();
            hoja.dato("Filtros:", describirFiltroProductos(textoBuscado, categoriaId, soloStockCritico));
            hoja.dato("Productos:", String.valueOf(productos.size()));
            hoja.encabezado("N°", "Producto", "Categoría", "Stock (und.)", "Stock mínimo", "Estado",
                    "Precio de venta (S/)", "Valor a precio de venta (S/)");

            int n = 1;
            for (Producto p : productos) {
                Row r = hoja.nuevaFila();
                int fila = hoja.ultimaFila();
                numero(r, 0, n++, e.centro);
                texto(r, 1, p.getNombre(), e.texto);
                texto(r, 2, p.getCategoria().getNombre(), e.texto);
                numero(r, stock, p.getStock(), e.enteroNegrita);
                numero(r, 4, p.getStockMinimo(), e.entero);
                estado(r, 5, p, e);
                numero(r, precio, p.getPrecio(), e.importe);
                formula(r, valor, "ROUND(" + ref(stock, fila) + "*" + ref(precio, fila) + ",2)", e.importe);
            }
            if (productos.isEmpty()) {
                hoja.sinDatos("No hay productos con estos filtros");
            } else {
                hoja.autofiltro();
            }

            int primera = hoja.primeraFila();
            int ultima = hoja.ultimaFila();
            Row totales = hoja.filaResumen("TOTALES", stock - 1);
            formula(totales, stock, rango("SUBTOTAL(9,", stock, primera, ultima), e.resumenEntero);
            formula(totales, valor, rango("SUBTOTAL(9,", valor, primera, ultima), e.resumenImporte);
            return hoja.comoBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el Excel del inventario", ex);
        }
    }

    // ---------------------------------------------------------------- Utilidades

    private static void tipo(Row fila, int columna, TipoMovimiento tipo, EstilosExcel e) {
        texto(fila, columna, tipo.name(), tipo == TipoMovimiento.ENTRADA ? e.verde : e.rojo);
    }

    private static void estado(Row fila, int columna, Producto p, EstilosExcel e) {
        String nombre = "Normal";
        CellStyle estilo = e.verde;
        if (p.getStock() == 0) {
            nombre = "Agotado";
            estilo = e.rojo;
        } else if (p.isStockBajo()) {
            nombre = "Crítico";
            estilo = e.ambar;
        }
        texto(fila, columna, nombre, estilo);
    }

    private static String rango(String funcion, int columna, int desdeFila, int hastaFila) {
        return funcion + ref(columna, desdeFila) + ":" + ref(columna, hastaFila) + ")";
    }

    private String describirSaldoInicial(Kardex kardex) {
        String texto = "SALDO INICIAL";
        if (kardex.getDesde() != null) {
            texto += " AL " + kardex.getDesde().format(FECHA);
        }
        if (kardex.getSaldoApertura() != 0) {
            texto += " (incluye " + kardex.getSaldoApertura() + " u. registradas antes del kardex)";
        }
        return texto;
    }

    private String describirPeriodo(LocalDate desde, LocalDate hasta) {
        if (desde == null && hasta == null) {
            return "Todo el historial";
        }
        return (desde == null ? "Inicio" : desde.format(FECHA)) + " al " + (hasta == null ? "hoy" : hasta.format(FECHA));
    }

    private String describirFiltro(FiltroMovimientos filtro) {
        List<String> partes = new ArrayList<>();
        if (filtro.productoId() != null) {
            partes.add("Producto: " + productoService.buscarPorId(filtro.productoId()).getNombre());
        }
        if (filtro.tipo() != null) {
            partes.add("Tipo: " + filtro.tipo().name());
        }
        if (filtro.desde() != null || filtro.hasta() != null) {
            partes.add("Período: " + describirPeriodo(filtro.desde(), filtro.hasta()));
        }
        return partes.isEmpty() ? "Ninguno (todos los movimientos)" : String.join("  |  ", partes);
    }

    private String describirFiltroProductos(String textoBuscado, Long categoriaId, boolean soloStockCritico) {
        List<String> partes = new ArrayList<>();
        if (textoBuscado != null && !textoBuscado.isBlank()) {
            partes.add("Nombre contiene: " + textoBuscado.trim());
        }
        if (categoriaId != null) {
            partes.add("Categoría: " + categoriaService.buscarPorId(categoriaId).getNombre());
        }
        if (soloStockCritico) {
            partes.add("Solo stock crítico");
        }
        return partes.isEmpty() ? "Ninguno (todos los productos)" : String.join("  |  ", partes);
    }
}
