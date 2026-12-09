package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lee la primera hoja de un .xlsx o un .csv como una lista de filas de texto.
 * <p>
 * CSV: acepta coma o punto y coma como separador (Excel en español usa punto y coma), comillas
 * dobles con "" para escapar, UTF-8 (con o sin BOM) y, si el archivo no es UTF-8 válido,
 * Windows-1252 (el "CSV" que guarda Excel en Windows).
 */
final class LectorTabla {

    /** Una fila del archivo; {@code numero} empieza en 1, como en Excel. */
    record Fila(int numero, List<String> celdas) {

        boolean enBlanco() {
            return celdas.stream().allMatch(String::isBlank);
        }
    }

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private LectorTabla() {
    }

    static List<Fila> leer(String nombreArchivo, byte[] contenido) {
        String nombre = nombreArchivo == null ? "" : nombreArchivo.toLowerCase(Locale.ROOT);
        boolean excel = nombre.endsWith(".xlsx");
        if (!excel && !nombre.endsWith(".csv")) {
            throw new NegocioException("Formato no soportado: use un archivo .xlsx o .csv");
        }
        if (contenido == null || contenido.length == 0) {
            throw new NegocioException("El archivo está vacío");
        }
        return excel ? leerExcel(contenido) : leerCsv(contenido);
    }

    // ---------- Excel ----------

    private static List<Fila> leerExcel(byte[] contenido) {
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(contenido))) {
            Sheet hoja = libro.getSheetAt(0);
            DataFormatter formato = new DataFormatter(Locale.ROOT);
            List<Fila> filas = new ArrayList<>();
            for (int r = 0; r <= hoja.getLastRowNum(); r++) {
                Row fila = hoja.getRow(r);
                List<String> celdas = new ArrayList<>();
                if (fila != null) {
                    for (int c = 0; c < fila.getLastCellNum(); c++) {
                        celdas.add(texto(fila.getCell(c), formato));
                    }
                }
                filas.add(new Fila(r + 1, celdas));
            }
            return filas;
        } catch (Exception e) {
            throw new NegocioException("No se pudo leer el archivo Excel. Verifique que sea un .xlsx válido");
        }
    }

    private static String texto(Cell celda, DataFormatter formato) {
        if (celda == null) {
            return "";
        }
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType() : celda.getCellType();
        return switch (tipo) {
            case STRING -> celda.getStringCellValue().trim();
            // Números tal cual (sin formato regional ni notación científica): 24.5, 20100070970
            case NUMERIC -> DateUtil.isCellDateFormatted(celda)
                    ? formato.formatCellValue(celda)
                    : BigDecimal.valueOf(celda.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN -> String.valueOf(celda.getBooleanCellValue());
            default -> "";
        };
    }

    // ---------- CSV ----------

    private static List<Fila> leerCsv(byte[] contenido) {
        String texto = decodificar(contenido);
        if (texto.startsWith("﻿")) {
            texto = texto.substring(1);
        }
        char separador = separador(texto);

        List<Fila> filas = new ArrayList<>();
        List<String> actual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean enComillas = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (enComillas) {
                if (c == '"' && i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                    campo.append('"');
                    i++;
                } else if (c == '"') {
                    enComillas = false;
                } else {
                    campo.append(c);
                }
            } else if (c == '"' && campo.isEmpty()) {
                enComillas = true;
            } else if (c == separador) {
                actual.add(campo.toString().trim());
                campo.setLength(0);
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                actual.add(campo.toString().trim());
                campo.setLength(0);
                filas.add(new Fila(filas.size() + 1, actual));
                actual = new ArrayList<>();
            } else {
                campo.append(c);
            }
        }
        if (!campo.isEmpty() || !actual.isEmpty()) {
            actual.add(campo.toString().trim());
            filas.add(new Fila(filas.size() + 1, actual));
        }
        return filas;
    }

    /** UTF-8 si el archivo lo es; si no, Windows-1252. */
    private static String decodificar(byte[] contenido) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(contenido)).toString();
        } catch (CharacterCodingException e) {
            return new String(contenido, WINDOWS_1252);
        }
    }

    /** Punto y coma si la primera línea tiene más ";" que ","; si no, coma. */
    private static char separador(String texto) {
        int fin = texto.indexOf('\n');
        String primera = fin < 0 ? texto : texto.substring(0, fin);
        long puntoYComa = primera.chars().filter(ch -> ch == ';').count();
        long comas = primera.chars().filter(ch -> ch == ',').count();
        return puntoYComa > comas ? ';' : ',';
    }
}
