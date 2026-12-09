package com.example.demo.dto;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Qué se puede importar desde un archivo y con qué columnas (en este orden). */
public enum TipoImportacion {

    PRODUCTOS("productos", "Productos",
            List.of("Nombre", "Descripción", "Precio", "Stock inicial", "Stock mínimo", "Categoría")),
    PROVEEDORES("proveedores", "Proveedores",
            List.of("RUC", "Razón social", "Dirección", "Teléfono", "Correo"));

    private final String ruta;
    private final String titulo;
    private final List<String> columnas;

    TipoImportacion(String ruta, String titulo, List<String> columnas) {
        this.ruta = ruta;
        this.titulo = titulo;
        this.columnas = columnas;
    }

    /** Segmento de la URL: /importar/{ruta}. */
    public String getRuta() {
        return ruta;
    }

    public String getTitulo() {
        return titulo;
    }

    public List<String> getColumnas() {
        return columnas;
    }

    public static Optional<TipoImportacion> deRuta(String ruta) {
        return Arrays.stream(values()).filter(t -> t.ruta.equals(ruta)).findFirst();
    }
}
