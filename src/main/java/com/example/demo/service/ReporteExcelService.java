package com.example.demo.service;

import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.model.Movimiento;
import com.example.demo.model.TipoMovimiento;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Genera los reportes en Excel (.xlsx) con Apache POI: el kardex de un producto
 * y la lista de movimientos filtrada. Quedan listos para imprimir (horizontal,
 * ajustados al ancho de una página y con el encabezado repetido en cada hoja).
 */
@Service
public class ReporteExcelService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Autowired
    private MovimientoService movimientoService;

    @Autowired
    private ProductoService productoService;

    // ------------------------------------------------------------------ Kardex

    public byte[] generarKardex(Kardex kardex) {
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Estilos estilos = new Estilos(libro);
            Sheet hoja = libro.createSheet("Kardex");
            String[] columnas = {"N°", "Fecha", "Tipo", "Detalle", "Entrada", "Salida", "Saldo"};
            int[] anchos = {6, 18, 16, 52, 11, 11, 11};

            int fila = escribirTitulo(hoja, estilos, "KARDEX DE PRODUCTO", columnas.length);
            fila = escribirDato(hoja, estilos, fila, "Producto:", kardex.getProducto().getNombre());
            fila = escribirDato(hoja, estilos, fila, "Categoría:", kardex.getNombreCategoria());
            fila = escribirDato(hoja, estilos, fila, "Stock actual:", kardex.getProducto().getStock() + " unidades");
            fila = escribirDato(hoja, estilos, fila, "Stock mínimo:", kardex.getProducto().getStockMinimo() + " unidades");
            fila = escribirDato(hoja, estilos, fila, "Período:", describirPeriodo(kardex.getDesde(), kardex.getHasta()));
            fila = escribirDato(hoja, estilos, fila, "Emitido el:", LocalDateTime.now().format(FECHA_HORA));
            fila++;

            int filaEncabezado = fila;
            fila = escribirEncabezado(hoja, estilos, fila, columnas);

            // Saldo inicial
            Row inicial = hoja.createRow(fila++);
            celda(inicial, 0, "", estilos.texto);
            if (kardex.getDesde() != null) {
                celda(inicial, 1, kardex.getDesde().format(FECHA), estilos.centro);
            } else {
                celda(inicial, 1, "", estilos.texto);
            }
            celda(inicial, 2, "SALDO INICIAL", estilos.negrita);
            celda(inicial, 3, kardex.getSaldoApertura() != 0
                    ? "Incluye " + kardex.getSaldoApertura() + " u. registradas antes del kardex" : "", estilos.texto);
            celda(inicial, 4, "", estilos.texto);
            celda(inicial, 5, "", estilos.texto);
            numero(inicial, 6, kardex.getSaldoInicial(), estilos.numeroNegrita);

            int n = 1;
            for (FilaKardex f : kardex.getFilas()) {
                Row r = hoja.createRow(fila++);
                numero(r, 0, n++, estilos.centro);
                fecha(r, 1, f.getFecha(), estilos.fechaHora);
                celda(r, 2, f.getTipo().name(), f.getTipo() == TipoMovimiento.ENTRADA ? estilos.entrada : estilos.salida);
                celda(r, 3, f.getDetalle() == null ? "" : f.getDetalle(), estilos.texto);
                numeroOpcional(r, 4, f.getEntrada(), estilos.numero, estilos.texto);
                numeroOpcional(r, 5, f.getSalida(), estilos.numero, estilos.texto);
                numero(r, 6, f.getSaldo(), estilos.numeroNegrita);
            }

            Row totales = hoja.createRow(fila);
            for (int c = 0; c < 4; c++) {
                celda(totales, c, "", estilos.total);
            }
            totales.getCell(2).setCellValue("TOTALES");
            numero(totales, 4, kardex.getTotalEntradas(), estilos.totalNumero);
            numero(totales, 5, kardex.getTotalSalidas(), estilos.totalNumero);
            numero(totales, 6, kardex.getSaldoFinal(), estilos.totalNumero);

            configurarHoja(hoja, anchos, filaEncabezado);
            return comoBytes(libro);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el Excel del kardex", e);
        }
    }

    // ------------------------------------------------------------- Movimientos

    @Transactional(readOnly = true)
    public byte[] generarMovimientos(FiltroMovimientos filtro) {
        List<Movimiento> movimientos = movimientoService.buscarTodos(filtro);
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Estilos estilos = new Estilos(libro);
            Sheet hoja = libro.createSheet("Movimientos");
            String[] columnas = {"N°", "Fecha", "Producto", "Categoría", "Tipo", "Cantidad", "Proveedor", "Observación"};
            int[] anchos = {6, 18, 32, 20, 12, 11, 30, 40};

            int fila = escribirTitulo(hoja, estilos, "REPORTE DE MOVIMIENTOS DE INVENTARIO", columnas.length);
            fila = escribirDato(hoja, estilos, fila, "Filtros:", describirFiltro(filtro));
            fila = escribirDato(hoja, estilos, fila, "Registros:", String.valueOf(movimientos.size()));
            fila = escribirDato(hoja, estilos, fila, "Emitido el:", LocalDateTime.now().format(FECHA_HORA));
            fila++;

            int filaEncabezado = fila;
            fila = escribirEncabezado(hoja, estilos, fila, columnas);

            int n = 1;
            for (Movimiento m : movimientos) {
                Row r = hoja.createRow(fila++);
                numero(r, 0, n++, estilos.centro);
                fecha(r, 1, m.getFecha(), estilos.fechaHora);
                celda(r, 2, m.getProducto().getNombre(), estilos.texto);
                celda(r, 3, m.getProducto().getCategoria().getNombre(), estilos.texto);
                celda(r, 4, m.getTipo().name(), m.getTipo() == TipoMovimiento.ENTRADA ? estilos.entrada : estilos.salida);
                numero(r, 5, m.getCantidad(), estilos.numero);
                celda(r, 6, m.getProveedor() == null ? "" : m.getProveedor().getRazonSocial(), estilos.texto);
                celda(r, 7, m.getObservacion() == null ? "" : m.getObservacion(), estilos.texto);
            }

            if (!movimientos.isEmpty()) {
                hoja.setAutoFilter(new CellRangeAddress(filaEncabezado, fila - 1, 0, columnas.length - 1));
            }
            configurarHoja(hoja, anchos, filaEncabezado);
            return comoBytes(libro);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el Excel de movimientos", e);
        }
    }

    // ---------------------------------------------------------------- Utilidades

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

    private int escribirTitulo(Sheet hoja, Estilos estilos, String titulo, int columnas) {
        Row r0 = hoja.createRow(0);
        r0.setHeightInPoints(24);
        celda(r0, 0, titulo, estilos.titulo);
        hoja.addMergedRegion(new CellRangeAddress(0, 0, 0, columnas - 1));
        Row r1 = hoja.createRow(1);
        celda(r1, 0, "KardexTock — Sistema de Gestión de Inventarios", estilos.subtitulo);
        hoja.addMergedRegion(new CellRangeAddress(1, 1, 0, columnas - 1));
        return 3;
    }

    private int escribirDato(Sheet hoja, Estilos estilos, int fila, String etiqueta, String valor) {
        Row r = hoja.createRow(fila);
        celda(r, 0, etiqueta, estilos.etiqueta);
        hoja.addMergedRegion(new CellRangeAddress(fila, fila, 0, 1));
        celda(r, 2, valor, estilos.valor);
        return fila + 1;
    }

    private int escribirEncabezado(Sheet hoja, Estilos estilos, int fila, String[] columnas) {
        Row r = hoja.createRow(fila);
        r.setHeightInPoints(20);
        for (int c = 0; c < columnas.length; c++) {
            celda(r, c, columnas[c], estilos.encabezado);
        }
        return fila + 1;
    }

    private void configurarHoja(Sheet hoja, int[] anchos, int filaEncabezado) {
        for (int c = 0; c < anchos.length; c++) {
            hoja.setColumnWidth(c, anchos[c] * 256);
        }
        hoja.createFreezePane(0, filaEncabezado + 1);
        hoja.setRepeatingRows(new CellRangeAddress(filaEncabezado, filaEncabezado, -1, -1));
        hoja.setFitToPage(true);
        PrintSetup impresion = hoja.getPrintSetup();
        impresion.setLandscape(true);
        impresion.setPaperSize(PrintSetup.A4_PAPERSIZE);
        impresion.setFitWidth((short) 1);
        impresion.setFitHeight((short) 0);
    }

    private static void celda(Row fila, int columna, String valor, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static void numero(Row fila, int columna, double valor, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static void numeroOpcional(Row fila, int columna, Integer valor, CellStyle estiloNumero, CellStyle estiloVacio) {
        if (valor == null) {
            celda(fila, columna, "", estiloVacio);
        } else {
            numero(fila, columna, valor, estiloNumero);
        }
    }

    private static void fecha(Row fila, int columna, LocalDateTime valor, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static byte[] comoBytes(XSSFWorkbook libro) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        libro.write(salida);
        return salida.toByteArray();
    }

    /** Estilos del reporte, con los colores de la interfaz de KardexTock. */
    private static class Estilos {
        final CellStyle titulo, subtitulo, etiqueta, valor, encabezado, texto, centro, negrita;
        final CellStyle numero, numeroNegrita, fechaHora, entrada, salida, total, totalNumero;

        Estilos(XSSFWorkbook libro) {
            XSSFColor indigo = new XSSFColor(new byte[]{(byte) 0x4f, (byte) 0x46, (byte) 0xe5}, null);
            XSSFColor grisClaro = new XSSFColor(new byte[]{(byte) 0xf1, (byte) 0xf5, (byte) 0xf9}, null);
            XSSFColor verde = new XSSFColor(new byte[]{(byte) 0x05, (byte) 0x96, (byte) 0x69}, null);
            XSSFColor rojo = new XSSFColor(new byte[]{(byte) 0xdc, (byte) 0x26, (byte) 0x26}, null);

            titulo = estilo(libro, fuente(libro, 14, true, null), false);
            subtitulo = estilo(libro, fuente(libro, 10, false, null), false);
            etiqueta = estilo(libro, fuente(libro, 10, true, null), false);
            valor = estilo(libro, fuente(libro, 10, false, null), false);

            encabezado = estilo(libro, fuente(libro, 10, true, new XSSFColor(new byte[]{-1, -1, -1}, null)), true);
            ((XSSFCellStyle) encabezado).setFillForegroundColor(indigo);
            encabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            encabezado.setAlignment(HorizontalAlignment.CENTER);
            encabezado.setVerticalAlignment(VerticalAlignment.CENTER);

            texto = estilo(libro, fuente(libro, 10, false, null), true);
            texto.setWrapText(true);
            centro = estilo(libro, fuente(libro, 10, false, null), true);
            centro.setAlignment(HorizontalAlignment.CENTER);
            negrita = estilo(libro, fuente(libro, 10, true, null), true);

            numero = estilo(libro, fuente(libro, 10, false, null), true);
            numero.setAlignment(HorizontalAlignment.CENTER);
            numero.setDataFormat(libro.createDataFormat().getFormat("#,##0"));
            numeroNegrita = estilo(libro, fuente(libro, 10, true, null), true);
            numeroNegrita.setAlignment(HorizontalAlignment.CENTER);
            numeroNegrita.setDataFormat(libro.createDataFormat().getFormat("#,##0"));

            fechaHora = estilo(libro, fuente(libro, 10, false, null), true);
            fechaHora.setAlignment(HorizontalAlignment.CENTER);
            fechaHora.setDataFormat(libro.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));

            entrada = estilo(libro, fuente(libro, 10, true, verde), true);
            entrada.setAlignment(HorizontalAlignment.CENTER);
            salida = estilo(libro, fuente(libro, 10, true, rojo), true);
            salida.setAlignment(HorizontalAlignment.CENTER);

            total = estilo(libro, fuente(libro, 10, true, null), true);
            ((XSSFCellStyle) total).setFillForegroundColor(grisClaro);
            total.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            totalNumero = estilo(libro, fuente(libro, 10, true, null), true);
            ((XSSFCellStyle) totalNumero).setFillForegroundColor(grisClaro);
            totalNumero.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            totalNumero.setAlignment(HorizontalAlignment.CENTER);
            totalNumero.setDataFormat(libro.createDataFormat().getFormat("#,##0"));
        }

        private static XSSFFont fuente(XSSFWorkbook libro, int tamano, boolean negrita, XSSFColor color) {
            XSSFFont f = libro.createFont();
            f.setFontName("Calibri");
            f.setFontHeightInPoints((short) tamano);
            f.setBold(negrita);
            if (color != null) {
                f.setColor(color);
            }
            return f;
        }

        private static CellStyle estilo(XSSFWorkbook libro, XSSFFont fuente, boolean bordes) {
            CellStyle s = libro.createCellStyle();
            s.setFont(fuente);
            s.setVerticalAlignment(VerticalAlignment.CENTER);
            if (bordes) {
                s.setBorderTop(BorderStyle.THIN);
                s.setBorderBottom(BorderStyle.THIN);
                s.setBorderLeft(BorderStyle.THIN);
                s.setBorderRight(BorderStyle.THIN);
            }
            return s;
        }
    }
}
