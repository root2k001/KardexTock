package com.example.demo.service.excel;

import com.example.demo.config.EmpresaProperties;
import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoOperacion;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.example.demo.service.excel.HojaReporte.formula;
import static com.example.demo.service.excel.HojaReporte.numero;
import static com.example.demo.service.excel.HojaReporte.ref;
import static com.example.demo.service.excel.HojaReporte.texto;

/**
 * Registro de Inventario Permanente con la estructura de la Resolución 234-2006/SUNAT: formato 12.1
 * (unidades físicas) o 13.1 (valorizado). Escribe un bloque por producto, cada uno en su propia página,
 * y una hoja de resumen si hay más de un producto.
 */
public class LibroSunat {

    public enum Formato {
        UNIDADES("12.1", "REGISTRO DEL INVENTARIO PERMANENTE EN UNIDADES FÍSICAS - DETALLE DEL INVENTARIO PERMANENTE EN UNIDADES FÍSICAS"),
        VALORIZADO("13.1", "REGISTRO DE INVENTARIO PERMANENTE VALORIZADO - DETALLE DEL INVENTARIO VALORIZADO");

        private final String numero;
        private final String titulo;

        Formato(String numero, String titulo) {
            this.numero = numero;
            this.titulo = titulo;
        }

        public String getNumero() {
            return numero;
        }
    }

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Locale.forLanguageTag("es-PE"));
    private static final String SIN_DATO = "NO CONFIGURADO";

    private static final String[] SUELTAS = {"Fecha", "Tipo\n(tabla 10)", "Serie", "Número", "Tipo de operación\n(tabla 12)"};
    private static final int ENTRADA = SUELTAS.length;

    /** Dónde quedaron los totales de un producto, para enlazarlos desde el resumen. */
    private record Bloque(Kardex kardex, int filaTotales) {
    }

    private final Formato formato;
    private final EmpresaProperties empresa;
    private final YearMonth mes;
    private final XSSFWorkbook libro = new XSSFWorkbook();
    private final EstilosExcel estilos = new EstilosExcel(libro);
    private final XSSFSheet hoja;
    private final int ancho; // columnas de cada grupo: 1 en unidades, 3 en valorizado
    private final int salida;
    private final int saldo;
    private final int ultimaColumna;
    private int fila = 0;

    private LibroSunat(Formato formato, EmpresaProperties empresa, YearMonth mes) {
        this.formato = formato;
        this.empresa = empresa;
        this.mes = mes;
        this.ancho = formato == Formato.VALORIZADO ? 3 : 1;
        this.salida = ENTRADA + ancho;
        this.saldo = salida + ancho;
        this.ultimaColumna = saldo + ancho - 1;
        this.hoja = libro.createSheet("Formato " + formato.numero);
        int[] anchos = {13, 12, 11, 16, 20};
        for (int c = 0; c <= ultimaColumna; c++) {
            hoja.setColumnWidth(c, (c < anchos.length ? anchos[c] : 15) * 256);
        }
        libro.getProperties().getCoreProperties().setTitle("Formato " + formato.numero + " - " + nombreDelMes());
        libro.getProperties().getCoreProperties().setCreator("KardexTock");
    }

    /** @param kardex uno por producto, ya calculados para ese mes (en 13.1, todos valorizados) */
    public static byte[] generar(Formato formato, EmpresaProperties empresa, YearMonth mes, List<Kardex> kardex,
                                 String emitidoPor) throws IOException {
        LibroSunat l = new LibroSunat(formato, empresa, mes);
        try (l.libro) {
            String emision = HojaReporte.emision(emitidoPor);
            List<Bloque> bloques = new ArrayList<>();
            for (Kardex k : kardex) {
                if (!bloques.isEmpty()) {
                    l.hoja.setRowBreak(l.fila - 1);
                }
                bloques.add(l.bloque(k));
            }
            HojaReporte.paginaA4(l.hoja, emision);
            if (kardex.size() > 1) {
                l.resumen(bloques, emision);
            }
            l.libro.getCreationHelper().createFormulaEvaluator().evaluateAll();
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            l.libro.write(salida);
            return salida.toByteArray();
        }
    }

    private Bloque bloque(Kardex k) {
        Producto p = k.getProducto();
        Row titulo = hoja.createRow(fila++);
        titulo.setHeightInPoints(34);
        texto(titulo, 0, "FORMATO " + formato.numero + ": " + formato.titulo, estilos.tituloLargo);
        combinar(titulo, 0, ultimaColumna);
        dato("PERÍODO:", nombreDelMes().toUpperCase(Locale.ROOT));
        dato("RUC:", empresa.getRuc().isEmpty() ? SIN_DATO : empresa.getRuc());
        dato("RAZÓN SOCIAL:", empresa.isCompleta() ? empresa.getNombre() : SIN_DATO);
        dato("ESTABLECIMIENTO:", empresa.getDireccion().isEmpty() ? "ALMACÉN PRINCIPAL" : empresa.getDireccion());
        dato("CÓDIGO DE LA EXISTENCIA:", p.getCodigo());
        dato("TIPO (TABLA 5):", p.getTipoExistencia().getCodigo() + " - " + p.getTipoExistencia().getNombre());
        dato("DESCRIPCIÓN:", p.getNombre());
        dato("UNIDAD DE MEDIDA (TABLA 6):", p.getUnidadMedida().getCodigo() + " - " + p.getUnidadMedida().getNombre());
        if (formato == Formato.VALORIZADO) {
            dato("MÉTODO DE VALUACIÓN:", "PROMEDIO PONDERADO");
        }
        fila++;

        String[] grupos = {"ENTRADAS", "SALIDAS", "SALDO FINAL"};
        HojaReporte.dosNiveles(hoja, estilos, fila, SUELTAS, grupos,
                formato == Formato.VALORIZADO ? new String[]{"Cantidad", "Costo unitario", "Costo total"} : new String[]{"Cantidad"});
        fila += 2;

        int primera = fila + 1; // desde 1, como en Excel
        if (k.getSaldoInicial() != 0) {
            filaMovimiento(mes.atDay(1), null, null, null, TipoOperacion.SALDO_INICIAL, true,
                    k.getSaldoInicial(), k.getCostoInicial(), k.getValorInicial(), primera);
        }
        for (FilaKardex f : k.getFilas()) {
            filaMovimiento(f.getFechaDocumento(), f.getDocTipo() == null ? null : f.getDocTipo().getCodigo(),
                    f.getDocSerie(), f.getDocNumero(), f.getOperacion(), f.isEsEntrada(),
                    f.isEsEntrada() ? f.getEntrada() : f.getSalida(), f.getCostoUnitario(), f.getCostoTotal(), primera);
        }
        if (k.getFilas().isEmpty()) {
            Row r = hoja.createRow(fila++);
            bordes(r, estilos.centro);
            r.getCell(0).setCellValue("SIN OPERACIONES");
            combinar(r, 0, ultimaColumna);
        }

        int ultima = fila;
        Row totales = hoja.createRow(fila++);
        int filaTotales = fila;
        bordes(totales, estilos.resumenTexto);
        totales.getCell(0).setCellValue("TOTALES");
        combinar(totales, 0, ENTRADA - 1);
        for (int c : new int[]{ENTRADA, salida}) {
            formula(totales, c, suma(c, primera, ultima), estilos.resumenEntero);
            if (ancho == 3) {
                formula(totales, c + 2, suma(c + 2, primera, ultima), estilos.resumenImporte);
            }
        }
        formula(totales, saldo, ref(ENTRADA, filaTotales) + "-" + ref(salida, filaTotales), estilos.resumenEntero);
        if (ancho == 3) {
            formula(totales, saldo + 1, costoUnitario(filaTotales), estilos.resumenCosto);
            formula(totales, saldo + 2, "ROUND(" + ref(ENTRADA + 2, filaTotales) + "-" + ref(salida + 2, filaTotales) + ",2)",
                    estilos.resumenImporte);
        }
        fila++;
        return new Bloque(k, filaTotales);
    }

    private void filaMovimiento(LocalDate fecha, String docTipo, String serie, String numeroDoc, TipoOperacion operacion,
                                boolean esEntrada, int cantidad, BigDecimal unitario, BigDecimal total, int primera) {
        Row r = hoja.createRow(fila++);
        int n = fila;
        bordes(r, estilos.centro);
        r.getCell(0).setCellValue(fecha.format(FECHA));
        texto(r, 1, docTipo, estilos.centro);
        texto(r, 2, serie, estilos.centro);
        texto(r, 3, numeroDoc, estilos.centro);
        texto(r, 4, operacion.getCodigo(), estilos.centro);
        grupo(r, ENTRADA, esEntrada, cantidad, unitario, total);
        grupo(r, salida, !esEntrada, cantidad, unitario, total);

        boolean esPrimera = n == primera;
        formula(r, saldo, (esPrimera ? "" : ref(saldo, n - 1) + "+") + ref(ENTRADA, n) + "-" + ref(salida, n), estilos.enteroNegrita);
        if (ancho == 3) {
            formula(r, saldo + 1, costoUnitario(n), estilos.costo);
            formula(r, saldo + 2, "ROUND(" + (esPrimera ? "" : ref(saldo + 2, n - 1) + "+") + ref(ENTRADA + 2, n)
                    + "-" + ref(salida + 2, n) + ",2)", estilos.importe);
        }
    }

    private void grupo(Row r, int columna, boolean corresponde, int cantidad, BigDecimal unitario, BigDecimal total) {
        numero(r, columna, corresponde ? cantidad : null, estilos.entero);
        if (ancho == 3) {
            numero(r, columna + 1, corresponde ? unitario : null, estilos.costo);
            numero(r, columna + 2, corresponde ? total : null, estilos.importe);
        }
    }

    /** Totales de cada producto, enlazados a su bloque. */
    private void resumen(List<Bloque> bloques, String emision) {
        XSSFSheet r = libro.createSheet("Resumen");
        String[] columnas = ancho == 3
                ? new String[]{"Código", "Descripción", "Unidad", "Saldo inicial + entradas", "Salidas", "Saldo final", "Valor final (S/)"}
                : new String[]{"Código", "Descripción", "Unidad", "Saldo inicial + entradas", "Salidas", "Saldo final"};
        int[] anchos = {16, 50, 14, 24, 14, 14, 18};
        for (int c = 0; c < columnas.length; c++) {
            r.setColumnWidth(c, anchos[c] * 256);
        }
        Row titulo = r.createRow(0);
        titulo.setHeightInPoints(24);
        texto(titulo, 0, "RESUMEN DEL FORMATO " + formato.numero + " - " + nombreDelMes().toUpperCase(Locale.ROOT), estilos.titulo);
        r.addMergedRegion(new CellRangeAddress(0, 0, 0, columnas.length - 1));
        Row encabezado = r.createRow(2);
        for (int c = 0; c < columnas.length; c++) {
            texto(encabezado, c, columnas[c], estilos.encabezado);
        }

        int n = 3;
        String origen = "'" + hoja.getSheetName() + "'!";
        for (Bloque b : bloques) {
            Row f = r.createRow(n++);
            Producto p = b.kardex().getProducto();
            texto(f, 0, p.getCodigo(), estilos.texto);
            texto(f, 1, p.getNombre(), estilos.texto);
            texto(f, 2, p.getUnidadMedida().getNombre(), estilos.centro);
            formula(f, 3, origen + ref(ENTRADA, b.filaTotales()), estilos.entero);
            formula(f, 4, origen + ref(salida, b.filaTotales()), estilos.entero);
            formula(f, 5, origen + ref(saldo, b.filaTotales()), estilos.enteroNegrita);
            if (ancho == 3) {
                formula(f, 6, origen + ref(saldo + 2, b.filaTotales()), estilos.importe);
            }
        }
        if (ancho == 3) {
            Row total = r.createRow(n);
            for (int c = 0; c < columnas.length; c++) {
                texto(total, c, null, estilos.resumenTexto);
            }
            total.getCell(0).setCellValue("VALOR TOTAL DEL INVENTARIO");
            r.addMergedRegion(new CellRangeAddress(n, n, 0, 5));
            formula(total, 6, suma(6, 4, n), estilos.resumenImporte);
        }
        r.createFreezePane(0, 3);
        r.setRepeatingRows(new CellRangeAddress(2, 2, -1, -1));
        HojaReporte.paginaA4(r, emision);
        libro.setSheetOrder("Resumen", 0);
        libro.setActiveSheet(0);
        libro.setSelectedTab(0);
    }

    // -------------------------------------------------------------- utilidades

    private void dato(String etiqueta, String valor) {
        Row r = hoja.createRow(fila++);
        texto(r, 0, etiqueta, estilos.etiqueta);
        combinar(r, 0, 2);
        texto(r, 3, valor, estilos.valor);
        combinar(r, 3, ultimaColumna);
    }

    private void bordes(Row r, CellStyle estilo) {
        for (int c = 0; c <= ultimaColumna; c++) {
            r.createCell(c).setCellStyle(estilo);
        }
    }

    private void combinar(Row r, int desde, int hasta) {
        hoja.addMergedRegion(new CellRangeAddress(r.getRowNum(), r.getRowNum(), desde, hasta));
    }

    private String costoUnitario(int n) {
        return "IF(" + ref(saldo, n) + "=0,0," + ref(saldo + 2, n) + "/" + ref(saldo, n) + ")";
    }

    private static String suma(int columna, int desde, int hasta) {
        return "SUM(" + ref(columna, desde) + ":" + ref(columna, hasta) + ")";
    }

    private String nombreDelMes() {
        return mes.format(MES);
    }
}
