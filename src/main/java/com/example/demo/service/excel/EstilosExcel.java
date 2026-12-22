package com.example.demo.service.excel;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Estilos compartidos por todos los Excel de KardexTock (reportes y plantillas de importación). */
public class EstilosExcel {

    private static final String ENTERO = "#,##0";
    private static final String IMPORTE = "#,##0.00";
    private static final String COSTO = "#,##0.0000";

    private static final XSSFColor INDIGO = color(0x4f46e5);
    private static final XSSFColor BLANCO = color(0xffffff);
    private static final XSSFColor GRIS_FONDO = color(0xf1f5f9);
    private static final XSSFColor GRIS_BORDE = color(0xcbd5e1);
    private static final XSSFColor GRIS_TEXTO = color(0x475569);
    private static final XSSFColor VERDE = color(0x047857);
    private static final XSSFColor AMBAR = color(0xb45309);
    private static final XSSFColor ROJO = color(0xb91c1c);

    // Cabecera del reporte (sin bordes)
    public final CellStyle empresa, empresaDetalle, titulo, tituloLargo, etiqueta, valor;
    // Tabla
    public final CellStyle encabezado, texto, centro, fechaHora, entero, enteroNegrita, importe, costo;
    public final CellStyle verde, ambar, rojo, textoVerde, textoRojo;
    // Filas de saldo inicial y totales
    public final CellStyle resumenTexto, resumenEntero, resumenImporte, resumenCosto;

    private final XSSFWorkbook libro;

    public EstilosExcel(XSSFWorkbook libro) {
        this.libro = libro;

        empresa = estilo(fuente(12, true, null), HorizontalAlignment.LEFT);
        empresaDetalle = estilo(fuente(9, false, GRIS_TEXTO), HorizontalAlignment.LEFT);
        titulo = estilo(fuente(16, true, INDIGO), HorizontalAlignment.LEFT);
        tituloLargo = estilo(fuente(12, true, INDIGO), HorizontalAlignment.LEFT);
        tituloLargo.setWrapText(true);
        etiqueta = estilo(fuente(10, true, GRIS_TEXTO), HorizontalAlignment.LEFT);
        valor = estilo(fuente(10, false, null), HorizontalAlignment.LEFT);
        valor.setWrapText(true);

        encabezado = rellena(conBordes(estilo(fuente(10, true, BLANCO), HorizontalAlignment.CENTER)), INDIGO);
        encabezado.setWrapText(true);

        texto = conBordes(estilo(fuente(10, false, null), HorizontalAlignment.LEFT));
        texto.setWrapText(true);
        centro = conBordes(estilo(fuente(10, false, null), HorizontalAlignment.CENTER));
        fechaHora = conFormato(conBordes(estilo(fuente(10, false, null), HorizontalAlignment.CENTER)), "dd/mm/yyyy hh:mm");
        entero = conFormato(conBordes(estilo(fuente(10, false, null), HorizontalAlignment.RIGHT)), ENTERO);
        enteroNegrita = conFormato(conBordes(estilo(fuente(10, true, null), HorizontalAlignment.RIGHT)), ENTERO);
        importe = conFormato(conBordes(estilo(fuente(10, false, null), HorizontalAlignment.RIGHT)), IMPORTE);

        costo = conFormato(conBordes(estilo(fuente(10, false, null), HorizontalAlignment.RIGHT)), COSTO);

        verde = conBordes(estilo(fuente(10, true, VERDE), HorizontalAlignment.CENTER));
        ambar = conBordes(estilo(fuente(10, true, AMBAR), HorizontalAlignment.CENTER));
        rojo = conBordes(estilo(fuente(10, true, ROJO), HorizontalAlignment.CENTER));

        textoVerde = conBordes(estilo(fuente(10, false, VERDE), HorizontalAlignment.LEFT));
        textoVerde.setWrapText(true);
        textoRojo = conBordes(estilo(fuente(10, false, ROJO), HorizontalAlignment.LEFT));
        textoRojo.setWrapText(true);

        resumenCosto = conFormato(rellena(conBordes(
                estilo(fuente(10, true, null), HorizontalAlignment.RIGHT)), GRIS_FONDO), COSTO);
        resumenTexto = rellena(conBordes(estilo(fuente(10, true, null), HorizontalAlignment.RIGHT)), GRIS_FONDO);
        resumenEntero = conFormato(rellena(conBordes(
                estilo(fuente(10, true, null), HorizontalAlignment.RIGHT)), GRIS_FONDO), ENTERO);
        resumenImporte = conFormato(rellena(conBordes(
                estilo(fuente(10, true, null), HorizontalAlignment.RIGHT)), GRIS_FONDO), IMPORTE);
    }

    private XSSFFont fuente(int tamano, boolean negrita, XSSFColor color) {
        XSSFFont f = libro.createFont();
        f.setFontName("Calibri");
        f.setFontHeightInPoints((short) tamano);
        f.setBold(negrita);
        if (color != null) {
            f.setColor(color);
        }
        return f;
    }

    private XSSFCellStyle estilo(XSSFFont fuente, HorizontalAlignment alineacion) {
        XSSFCellStyle s = libro.createCellStyle();
        s.setFont(fuente);
        s.setAlignment(alineacion);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        return s;
    }

    private static XSSFCellStyle conBordes(XSSFCellStyle s) {
        s.setBorderTop(BorderStyle.THIN);
        s.setBorderBottom(BorderStyle.THIN);
        s.setBorderLeft(BorderStyle.THIN);
        s.setBorderRight(BorderStyle.THIN);
        s.setTopBorderColor(GRIS_BORDE);
        s.setBottomBorderColor(GRIS_BORDE);
        s.setLeftBorderColor(GRIS_BORDE);
        s.setRightBorderColor(GRIS_BORDE);
        if (s.getAlignment() == HorizontalAlignment.LEFT || s.getAlignment() == HorizontalAlignment.RIGHT) {
            s.setIndention((short) 1); // que el contenido no toque el borde
        }
        return s;
    }

    private static XSSFCellStyle rellena(XSSFCellStyle s, XSSFColor fondo) {
        s.setFillForegroundColor(fondo);
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return s;
    }

    private XSSFCellStyle conFormato(XSSFCellStyle s, String formato) {
        s.setDataFormat(libro.createDataFormat().getFormat(formato));
        return s;
    }

    private static XSSFColor color(int rgb) {
        return new XSSFColor(new byte[]{(byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb}, null);
    }
}
