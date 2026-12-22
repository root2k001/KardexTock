package com.example.demo.dto;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Qué se puede importar desde un archivo y con qué columnas (en este orden). */
public enum TipoImportacion {

    PRODUCTOS("productos", "Productos",
            List.of("Nombre", "Descripción", "Precio", "Stock inicial", "Stock mínimo", "Categoría"),
            List.of("Código", "Unidad", "Costo unitario")),
    PROVEEDORES("proveedores", "Proveedores",
            List.of("RUC", "Razón social", "Dirección", "Teléfono", "Correo"),
            List.of());

    private final String ruta;
    private final String titulo;
    private final List<String> columnas;
    private final List<String> opcionales;

    TipoImportacion(String ruta, String titulo, List<String> columnas, List<String> opcionales) {
        this.ruta = ruta;
        this.titulo = titulo;
        this.columnas = columnas;
        this.opcionales = opcionales;
    }

    /** Segmento de la URL: /importar/{ruta}. */
    public String getRuta() {
        return ruta;
    }

    public String getTitulo() {
        return titulo;
    }

    /** Columnas que el archivo debe tener siempre. */
    public List<String> getColumnas() {
        return columnas;
    }

    /** Columnas que pueden faltar; si están, van en este orden después de las otras. */
    public List<String> getOpcionales() {
        return opcionales;
    }

    /** Todas las columnas de la plantilla. */
    public List<String> getTodas() {
        return Stream.concat(columnas.stream(), opcionales.stream()).toList();
    }

    public static Optional<TipoImportacion> deRuta(String ruta) {
        return Arrays.stream(values()).filter(t -> t.ruta.equals(ruta)).findFirst();
    }
}
