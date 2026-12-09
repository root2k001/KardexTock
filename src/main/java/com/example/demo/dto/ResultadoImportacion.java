package com.example.demo.dto;

import java.util.List;

/**
 * Resumen de una importación: cuántas filas entraron, cuáles se rechazaron y por qué.
 *
 * @param tipo              productos o proveedores
 * @param archivo           nombre del archivo subido
 * @param importadas        filas guardadas
 * @param rechazadas        filas que no se guardaron, con su motivo
 * @param categoriasCreadas categorías que no existían y se crearon (solo productos)
 */
public record ResultadoImportacion(TipoImportacion tipo, String archivo, int importadas,
                                   List<FilaRechazada> rechazadas, List<String> categoriasCreadas) {

    public boolean hayRechazadas() {
        return !rechazadas.isEmpty();
    }

    /** Filas con datos que tenía el archivo (sin contar el encabezado ni las filas en blanco). */
    public int total() {
        return importadas + rechazadas.size();
    }
}
