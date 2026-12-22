package com.example.demo.service.excel;

import com.example.demo.config.EmpresaProperties;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Libro con una hoja de reporte: cabecera de la empresa, datos del reporte, una tabla y su fila de
 * totales. Se escribe de arriba hacia abajo y queda lista para imprimir en A4 horizontal.
 */
public class HojaReporte implements AutoCloseable {

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** Columnas que ocupa la etiqueta de cada dato de la cabecera (el valor usa las demás). */
    private static final int COLUMNAS_ETIQUETA = 2;

    private final XSSFWorkbook libro = new XSSFWorkbook();
    private final EstilosExcel estilos = new EstilosExcel(libro);
    private final XSSFSheet hoja;
    private final int ultimaColumna;
    private final String emitidoPor;

    private int siguiente = 0;
    private int filaEncabezado;

    public HojaReporte(String nombreHoja, String titulo, EmpresaProperties empresa, String emitidoPor, int... anchos) {
        this.hoja = libro.createSheet(nombreHoja);
        this.ultimaColumna = anchos.length - 1;
        this.emitidoPor = emitidoPor;
        for (int c = 0; c < anchos.length; c++) {
            hoja.setColumnWidth(c, anchos[c] * 256);
        }
        libro.getProperties().getCoreProperties().setTitle(titulo);
        libro.getProperties().getCoreProperties().setCreator("KardexTock");

        lineaCompleta(empresa.getNombre(), estilos.empresa, 18);
        if (!empresa.getDetalle().isEmpty()) {
            lineaCompleta(empresa.getDetalle(), estilos.empresaDetalle, 14);
        }
        lineaCompleta(titulo, estilos.titulo, 28);
    }

    public EstilosExcel estilos() {
        return estilos;
    }

    public void dato(String etiqueta, String valor) {
        Row r = nuevaFila();
        texto(r, 0, etiqueta, estilos.etiqueta);
        combinar(r, 0, COLUMNAS_ETIQUETA - 1);
        texto(r, COLUMNAS_ETIQUETA, valor, estilos.valor);
        combinar(r, COLUMNAS_ETIQUETA, ultimaColumna);
    }

    /** Fecha y usuario de emisión, una fila en blanco y los títulos de la tabla. */
    public void encabezado(String... columnas) {
        String emision = emision(emitidoPor);
        dato("Emitido:", emision);
        siguiente++;

        filaEncabezado = siguiente;
        filaDeTitulos(columnas).setHeightInPoints(30);
        configurarImpresion(hoja, filaEncabezado, filaEncabezado, emision);
    }

    /**
     * Títulos en dos niveles: las columnas sueltas ocupan ambos y las demás van agrupadas de
     * {@code subtitulos.length} en {@code subtitulos.length} bajo cada grupo.
     */
    public void encabezadoAgrupado(String[] sueltas, String[] grupos, String[] subtitulos) {
        String emision = emision(emitidoPor);
        dato("Emitido:", emision);
        siguiente++;

        int filaGrupos = siguiente;
        dosNiveles(hoja, estilos, filaGrupos, sueltas, grupos, subtitulos);
        siguiente += 2;
        filaEncabezado = filaGrupos + 1;
        configurarImpresion(hoja, filaGrupos, filaEncabezado, emision);
    }

    /** Escribe los títulos en dos niveles en las filas {@code fila} y {@code fila + 1}. */
    static void dosNiveles(XSSFSheet hoja, EstilosExcel estilos, int fila,
                           String[] sueltas, String[] grupos, String[] subtitulos) {
        Row arriba = hoja.createRow(fila);
        Row abajo = hoja.createRow(fila + 1);
        arriba.setHeightInPoints(18);
        abajo.setHeightInPoints(28);
        for (int c = 0; c < sueltas.length; c++) {
            texto(arriba, c, sueltas[c], estilos.encabezado);
            texto(abajo, c, null, estilos.encabezado);
            hoja.addMergedRegion(new CellRangeAddress(fila, fila + 1, c, c));
        }
        int columna = sueltas.length;
        for (String grupo : grupos) {
            int inicio = columna;
            for (String subtitulo : subtitulos) {
                texto(arriba, columna, columna == inicio ? grupo : null, estilos.encabezado);
                texto(abajo, columna++, subtitulo, estilos.encabezado);
            }
            if (columna - 1 > inicio) {
                hoja.addMergedRegion(new CellRangeAddress(fila, fila, inicio, columna - 1));
            }
        }
    }

    private Row filaDeTitulos(String[] columnas) {
        Row r = nuevaFila();
        for (int c = 0; c < columnas.length; c++) {
            texto(r, c, columnas[c], estilos.encabezado);
        }
        return r;
    }

    static String emision(String usuario) {
        return LocalDateTime.now().format(FECHA_HORA) + " por " + usuario;
    }

    public Row nuevaFila() {
        return hoja.createRow(siguiente++);
    }

    /** Primera fila de datos, contada como en Excel (desde 1). */
    public int primeraFila() {
        return filaEncabezado + 2;
    }

    /** Última fila escrita, contada como en Excel (desde 1). */
    public int ultimaFila() {
        return siguiente;
    }

    /** Fila resaltada con un texto que ocupa desde la primera columna hasta {@code hastaColumna}. */
    public Row filaResumen(String etiqueta, int hastaColumna) {
        Row r = nuevaFila();
        for (int c = 0; c <= ultimaColumna; c++) {
            r.createCell(c).setCellStyle(estilos.resumenTexto);
        }
        r.getCell(0).setCellValue(etiqueta);
        combinar(r, 0, hastaColumna);
        return r;
    }

    /** Fila que ocupa toda la tabla, para avisar que no hay datos. */
    public void sinDatos(String mensaje) {
        Row r = nuevaFila();
        for (int c = 0; c <= ultimaColumna; c++) {
            r.createCell(c).setCellStyle(estilos.centro);
        }
        r.getCell(0).setCellValue(mensaje);
        combinar(r, 0, ultimaColumna);
    }

    /** Autofiltro sobre los datos escritos hasta ahora (llamar antes de la fila de totales). */
    public void autofiltro() {
        hoja.setAutoFilter(new CellRangeAddress(filaEncabezado, siguiente - 1, 0, ultimaColumna));
    }

    /**
     * Calcula las fórmulas y devuelve el .xlsx. POI no guarda el resultado de las fórmulas por sí
     * solo, y sin él las vistas previas (correo, celular) muestran las celdas vacías o en cero.
     */
    public byte[] comoBytes() throws IOException {
        libro.getCreationHelper().createFormulaEvaluator().evaluateAll();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        libro.write(salida);
        return salida.toByteArray();
    }

    @Override
    public void close() throws IOException {
        libro.close();
    }

    // ------------------------------------------------------------------ celdas

    public static void texto(Row fila, int columna, String valor, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellStyle(estilo);
        if (valor != null && !valor.isEmpty()) {
            c.setCellValue(valor);
        }
    }

    /** Número, o una celda realmente vacía si es null (un texto vacío rompería las fórmulas). */
    public static void numero(Row fila, int columna, Number valor, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellStyle(estilo);
        if (valor != null) {
            c.setCellValue(valor.doubleValue());
        }
    }

    public static void fecha(Row fila, int columna, LocalDateTime valor, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellStyle(estilo);
        c.setCellValue(valor);
    }

    public static void formula(Row fila, int columna, String formula, CellStyle estilo) {
        Cell c = fila.createCell(columna);
        c.setCellStyle(estilo);
        c.setCellFormula(formula);
    }

    /** Referencia como "F12" (la fila se cuenta desde 1). */
    public static String ref(int columna, int fila) {
        return CellReference.convertNumToColString(columna) + fila;
    }

    // -------------------------------------------------------------- utilidades

    private void lineaCompleta(String valor, CellStyle estilo, float alto) {
        Row r = nuevaFila();
        r.setHeightInPoints(alto);
        texto(r, 0, valor, estilo);
        combinar(r, 0, ultimaColumna);
    }

    private void combinar(Row fila, int desde, int hasta) {
        if (hasta > desde) {
            hoja.addMergedRegion(new CellRangeAddress(fila.getRowNum(), fila.getRowNum(), desde, hasta));
        }
    }

    private static void configurarImpresion(XSSFSheet hoja, int primeraTitulos, int ultimaTitulos, String emision) {
        hoja.createFreezePane(0, ultimaTitulos + 1);
        hoja.setRepeatingRows(new CellRangeAddress(primeraTitulos, ultimaTitulos, -1, -1));
        paginaA4(hoja, emision);
    }

    /** A4 horizontal ajustado al ancho, con la emisión y el número de página al pie. */
    static void paginaA4(XSSFSheet hoja, String emision) {
        hoja.setDisplayGridlines(false);
        hoja.setFitToPage(true);
        hoja.setHorizontallyCenter(true);
        PrintSetup impresion = hoja.getPrintSetup();
        impresion.setLandscape(true);
        impresion.setPaperSize(PrintSetup.A4_PAPERSIZE);
        impresion.setFitWidth((short) 1);
        impresion.setFitHeight((short) 0); // tantas páginas de alto como hagan falta
        // En el pie "&" inicia un código (como &P), por eso se duplica en el texto
        hoja.getFooter().setLeft("Emitido: " + emision.replace("&", "&&"));
        hoja.getFooter().setRight("Página &P de &N");
    }
}
