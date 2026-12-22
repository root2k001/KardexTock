package com.example.demo.service;

import com.example.demo.config.EmpresaProperties;
import com.example.demo.config.UsuarioActual;
import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Conteo;
import com.example.demo.model.ConteoDetalle;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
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
 * Genera los reportes en Excel (.xlsx) con Apache POI: el kardex de un producto (en unidades o
 * valorizado), la lista de movimientos, el inventario general y la hoja de conteo físico.
 * Los saldos y totales son fórmulas, para poder revisarlos.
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

    /** Kardex en unidades. */
    public byte[] generarKardex(Kardex kardex) {
        final int entrada = 6, salida = 7, saldo = 8;
        try (HojaReporte hoja = new HojaReporte("Kardex", "KARDEX DE PRODUCTO", empresa, UsuarioActual.nombre(),
                6, 17, 24, 26, 42, 15, 11, 11, 11)) {
            EstilosExcel e = hoja.estilos();
            datosDelProducto(hoja, kardex);
            hoja.encabezado("N°", "Fecha", "Operación", "Documento", "Detalle", "Registrado por",
                    "Entradas", "Salidas", "Saldo");

            Row inicial = hoja.filaResumen(describirSaldoInicial(kardex), saldo - 1);
            numero(inicial, saldo, kardex.getSaldoInicial(), e.resumenEntero);
            int filaInicial = hoja.ultimaFila();

            int n = 1;
            for (FilaKardex f : kardex.getFilas()) {
                Row r = hoja.nuevaFila();
                int fila = hoja.ultimaFila();
                numero(r, 0, n++, e.centro);
                fecha(r, 1, f.getFecha(), e.fechaHora);
                texto(r, 2, describirOperacion(f), f.isEsEntrada() ? e.textoVerde : e.textoRojo);
                texto(r, 3, f.getDocumento(), e.texto);
                texto(r, 4, f.getDetalle(), e.texto);
                texto(r, 5, f.getRegistradoPor(), e.texto);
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

    /** Kardex con cantidad, costo unitario y costo total en entradas, salidas y saldo. */
    public byte[] generarKardexValorizado(Kardex kardex) {
        exigirCostos(kardex);
        final int entrada = 5, salida = 8, saldo = 11;
        try (HojaReporte hoja = new HojaReporte("Kardex valorizado", "KARDEX VALORIZADO", empresa, UsuarioActual.nombre(),
                6, 17, 24, 26, 34, 10, 12, 13, 10, 12, 13, 10, 12, 14)) {
            EstilosExcel e = hoja.estilos();
            datosDelProducto(hoja, kardex);
            hoja.dato("Método de valuación:", "Promedio ponderado móvil. Importes en soles (S/)");
            hoja.encabezadoAgrupado(new String[]{"N°", "Fecha", "Operación", "Documento", "Detalle"},
                    new String[]{"ENTRADAS", "SALIDAS", "SALDO"}, new String[]{"Cantidad", "Costo unit.", "Costo total"});

            Row inicial = hoja.filaResumen(describirSaldoInicial(kardex), saldo - 1);
            int filaInicial = hoja.ultimaFila();
            numero(inicial, saldo, kardex.getSaldoInicial(), e.resumenEntero);
            formula(inicial, saldo + 1, costoUnitario(saldo, filaInicial), e.resumenCosto);
            numero(inicial, saldo + 2, kardex.getValorInicial(), e.resumenImporte);

            int n = 1;
            for (FilaKardex f : kardex.getFilas()) {
                Row r = hoja.nuevaFila();
                int fila = hoja.ultimaFila();
                numero(r, 0, n++, e.centro);
                fecha(r, 1, f.getFecha(), e.fechaHora);
                texto(r, 2, describirOperacion(f), f.isEsEntrada() ? e.textoVerde : e.textoRojo);
                texto(r, 3, f.getDocumento(), e.texto);
                texto(r, 4, f.getDetalle(), e.texto);
                cantidadYCosto(r, entrada, f, f.isEsEntrada(), e);
                cantidadYCosto(r, salida, f, !f.isEsEntrada(), e);
                saldoValorizado(r, fila, fila - 1, entrada, salida, saldo, e.enteroNegrita, e.costo, e.importe);
            }
            if (kardex.getFilas().isEmpty()) {
                hoja.sinDatos("Sin movimientos en el período");
            }

            int ultima = hoja.ultimaFila();
            Row totales = hoja.filaResumen("TOTALES Y SALDO FINAL", entrada - 1);
            for (int c : new int[]{entrada, salida}) {
                formula(totales, c, rango("SUM(", c, filaInicial, ultima), e.resumenEntero);
                formula(totales, c + 2, rango("SUM(", c + 2, filaInicial, ultima), e.resumenImporte);
            }
            saldoValorizado(totales, hoja.ultimaFila(), filaInicial, entrada, salida, saldo,
                    e.resumenEntero, e.resumenCosto, e.resumenImporte);
            return hoja.comoBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el Excel del kardex valorizado", ex);
        }
    }

    private void datosDelProducto(HojaReporte hoja, Kardex kardex) {
        Producto p = kardex.getProducto();
        hoja.dato("Producto:", (p.getCodigo() == null ? "" : p.getCodigo() + " · ") + p.getNombre());
        hoja.dato("Categoría:", kardex.getNombreCategoria());
        hoja.dato("Unidad de medida:", p.getUnidadMedida().getNombre());
        hoja.dato("Stock actual:", p.getStock() + " (mínimo: " + p.getStockMinimo() + ")");
        hoja.dato("Período:", describirPeriodo(kardex.getDesde(), kardex.getHasta()));
    }

    static void exigirCostos(Kardex kardex) {
        if (!kardex.isValorizado()) {
            throw new NegocioException("El kardex de \"" + kardex.getProducto().getNombre()
                    + "\" tiene movimientos sin costo en ese período, así que no se puede valorizar");
        }
    }

    private static void cantidadYCosto(Row r, int columna, FilaKardex f, boolean corresponde, EstilosExcel e) {
        numero(r, columna, corresponde ? (f.isEsEntrada() ? f.getEntrada() : f.getSalida()) : null, e.entero);
        numero(r, columna + 1, corresponde ? f.getCostoUnitario() : null, e.costo);
        numero(r, columna + 2, corresponde ? f.getCostoTotal() : null, e.importe);
    }

    /** Saldo = saldo de {@code filaAnterior} + entradas - salidas de {@code fila}, en cantidad y en valor. */
    static void saldoValorizado(Row r, int fila, int filaAnterior, int entrada, int salida, int saldo,
                                CellStyle cantidad, CellStyle unitario, CellStyle total) {
        formula(r, saldo, ref(saldo, filaAnterior) + "+" + ref(entrada, fila) + "-" + ref(salida, fila), cantidad);
        formula(r, saldo + 1, costoUnitario(saldo, fila), unitario);
        formula(r, saldo + 2, "ROUND(" + ref(saldo + 2, filaAnterior) + "+" + ref(entrada + 2, fila)
                + "-" + ref(salida + 2, fila) + ",2)", total);
    }

    /** Fórmula del costo unitario: costo total entre cantidad, o 0 si no hay unidades. */
    static String costoUnitario(int columnaCantidad, int fila) {
        return "IF(" + ref(columnaCantidad, fila) + "=0,0," + ref(columnaCantidad + 2, fila) + "/"
                + ref(columnaCantidad, fila) + ")";
    }

    private static String describirOperacion(FilaKardex f) {
        return f.getTipo() + (f.getOperacion() == TipoOperacion.OTROS ? "" : ": " + f.getOperacion().getNombre())
                + (f.isAnulado() ? " (anulado)" : "");
    }

    // ------------------------------------------------------------- Movimientos

    @Transactional(readOnly = true)
    public byte[] generarMovimientos(FiltroMovimientos filtro) {
        final int entrada = 7, salida = 8, costo = 10;
        List<Movimiento> movimientos = movimientoService.buscarTodos(filtro);
        try (HojaReporte hoja = new HojaReporte("Movimientos", "REPORTE DE MOVIMIENTOS DE INVENTARIO", empresa,
                UsuarioActual.nombre(), 6, 17, 13, 30, 11, 24, 24, 11, 11, 12, 14, 26, 34, 15)) {
            EstilosExcel e = hoja.estilos();
            hoja.dato("Filtros:", describirFiltro(filtro));
            hoja.dato("Registros:", String.valueOf(movimientos.size()));
            hoja.encabezado("N°", "Fecha", "Código", "Producto", "Tipo", "Operación", "Documento", "Entradas", "Salidas",
                    "Costo unit. (S/)", "Costo total (S/)", "Proveedor", "Observación", "Registrado por");

            int n = 1;
            for (Movimiento m : movimientos) {
                boolean esEntrada = m.getTipo() == TipoMovimiento.ENTRADA;
                Row r = hoja.nuevaFila();
                numero(r, 0, n++, e.centro);
                fecha(r, 1, m.getFecha(), e.fechaHora);
                texto(r, 2, m.getProducto().getCodigo(), e.texto);
                texto(r, 3, m.getProducto().getNombre(), e.texto);
                texto(r, 4, m.getTipo().name(), esEntrada ? e.verde : e.rojo);
                texto(r, 5, m.getOperacion().getNombre() + (m.isAnulado() ? " (anulado)" : ""), e.texto);
                texto(r, 6, m.getDocumento(), e.texto);
                numero(r, entrada, esEntrada ? m.getCantidad() : null, e.entero);
                numero(r, salida, esEntrada ? null : m.getCantidad(), e.entero);
                numero(r, costo - 1, m.getCostoUnitario(), e.costo);
                numero(r, costo, m.getCostoTotal(), e.importe);
                texto(r, 11, m.getProveedor() == null ? "" : m.getProveedor().getRazonSocial(), e.texto);
                texto(r, 12, m.getObservacion(), e.texto);
                texto(r, 13, m.getRegistradoPor(), e.texto);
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
        final int stock = 5, costo = 8, valorCosto = 9, precio = 10, valorVenta = 11;
        List<Producto> productos = productoService.buscarTodos(textoBuscado, categoriaId, soloStockCritico);
        long sinCosto = productos.stream().filter(Producto::isSinCosto).count();
        try (HojaReporte hoja = new HojaReporte("Inventario", "INVENTARIO GENERAL VALORIZADO", empresa,
                UsuarioActual.nombre(), 6, 14, 40, 20, 12, 10, 10, 12, 13, 15, 13, 15)) {
            EstilosExcel e = hoja.estilos();
            hoja.dato("Filtros:", describirFiltroProductos(textoBuscado, categoriaId, soloStockCritico));
            hoja.dato("Productos:", productos.size() + (sinCosto == 0 ? ""
                    : " (" + sinCosto + " sin costo registrado: no suman en el valor al costo)"));
            hoja.encabezado("N°", "Código", "Producto", "Categoría", "Unidad", "Stock", "Stock mínimo", "Estado",
                    "Costo promedio (S/)", "Valor al costo (S/)", "Precio de venta (S/)", "Valor de venta (S/)");

            int n = 1;
            for (Producto p : productos) {
                Row r = hoja.nuevaFila();
                int fila = hoja.ultimaFila();
                numero(r, 0, n++, e.centro);
                texto(r, 1, p.getCodigo(), e.texto);
                texto(r, 2, p.getNombre(), e.texto);
                texto(r, 3, p.getCategoria().getNombre(), e.texto);
                texto(r, 4, p.getUnidadMedida().getNombre(), e.centro);
                numero(r, stock, p.getStock(), e.enteroNegrita);
                numero(r, 6, p.getStockMinimo(), e.entero);
                estado(r, 7, p, e);
                numero(r, costo, p.isSinCosto() ? null : p.getCostoPromedio(), e.costo);
                numero(r, valorCosto, p.getValorStock(), e.importe);
                numero(r, precio, p.getPrecio(), e.importe);
                formula(r, valorVenta, "ROUND(" + ref(stock, fila) + "*" + ref(precio, fila) + ",2)", e.importe);
            }
            if (productos.isEmpty()) {
                hoja.sinDatos("No hay productos con estos filtros");
            } else {
                hoja.autofiltro();
            }

            int primera = hoja.primeraFila();
            int ultima = hoja.ultimaFila();
            // El stock no se suma: mezclaría unidades, cajas y kilos
            Row totales = hoja.filaResumen("TOTALES", valorCosto - 1);
            formula(totales, valorCosto, rango("SUBTOTAL(9,", valorCosto, primera, ultima), e.resumenImporte);
            formula(totales, valorVenta, rango("SUBTOTAL(9,", valorVenta, primera, ultima), e.resumenImporte);
            return hoja.comoBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el Excel del inventario", ex);
        }
    }

    // ----------------------------------------------------------- Conteo físico

    /** Hoja para anotar a mano el conteo. No muestra el stock del sistema, para no influir en quien cuenta. */
    public byte[] generarHojaDeConteo(Conteo conteo, List<ConteoDetalle> detalles) {
        try (HojaReporte hoja = new HojaReporte("Conteo", "HOJA DE CONTEO FÍSICO N° " + conteo.getId(), empresa,
                UsuarioActual.nombre(), 6, 16, 46, 22, 14, 18, 40)) {
            EstilosExcel e = hoja.estilos();
            hoja.dato("Alcance:", conteo.getAlcance());
            hoja.dato("Abierto:", conteo.getFechaApertura().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                    + " por " + conteo.getAbiertoPor());
            hoja.dato("Contado por:", "______________________________    Fecha: ____ / ____ / ________");
            hoja.encabezado("N°", "Código", "Producto", "Categoría", "Unidad", "Cantidad contada", "Observaciones");
            int n = 1;
            for (ConteoDetalle d : detalles) {
                Row r = hoja.nuevaFila();
                r.setHeightInPoints(20); // espacio para escribir
                numero(r, 0, n++, e.centro);
                texto(r, 1, d.getProducto().getCodigo(), e.texto);
                texto(r, 2, d.getProducto().getNombre(), e.texto);
                texto(r, 3, d.getProducto().getCategoria().getNombre(), e.texto);
                texto(r, 4, d.getProducto().getUnidadMedida().getNombre(), e.centro);
                numero(r, 5, d.getCantidadContada(), e.entero);
                texto(r, 6, null, e.texto);
            }
            return hoja.comoBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar la hoja de conteo", ex);
        }
    }

    // ---------------------------------------------------------------- Utilidades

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

    static String rango(String funcion, int columna, int desdeFila, int hastaFila) {
        return funcion + ref(columna, desdeFila) + ":" + ref(columna, hastaFila) + ")";
    }

    private String describirSaldoInicial(Kardex kardex) {
        String texto = "SALDO INICIAL";
        if (kardex.getDesde() != null) {
            texto += " AL " + kardex.getDesde().format(FECHA);
        }
        if (kardex.getSaldoApertura() != 0) {
            texto += " (incluye " + kardex.getSaldoApertura() + " registradas antes del kardex)";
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
            partes.add("Nombre o código contiene: " + textoBuscado.trim());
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
