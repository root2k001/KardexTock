package com.example.demo.controller;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/** Arma la respuesta HTTP para descargar un archivo .xlsx. */
final class DescargaExcel {

    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private DescargaExcel() {
    }

    static ResponseEntity<byte[]> respuesta(byte[] contenido, String nombreArchivo) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nombreArchivo, StandardCharsets.UTF_8).build().toString())
                .body(contenido);
    }

    /** Convierte un texto en algo seguro para un nombre de archivo: "Café 1kg" -> "cafe-1kg". */
    static String paraNombreArchivo(String texto) {
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String limpio = sinTildes.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        return limpio.isEmpty() ? "producto" : limpio;
    }
}
