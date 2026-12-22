package com.example.demo.model;

import jakarta.persistence.Converter;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Optional;

/** Unidad en la que se cuenta un producto, con su código de la Tabla 6 de la SUNAT. */
public enum UnidadMedida implements ConCodigo {

    UNIDAD("NIU", "Unidad", "und."),
    CAJA("BX", "Caja", "cajas"),
    BOLSA("BG", "Bolsa", "bolsas"),
    BOTELLA("BO", "Botella", "botellas"),
    DOCENA("DZN", "Docena", "doc."),
    CIENTO("CEN", "Ciento", "cientos"),
    JUEGO("SET", "Juego", "juegos"),
    KIT("KT", "Kit", "kits"),
    KILOGRAMO("KGM", "Kilogramo", "kg"),
    GRAMO("GRM", "Gramo", "g"),
    LITRO("LTR", "Litro", "L"),
    METRO("MTR", "Metro", "m");

    private final String codigo;
    private final String nombre;
    private final String abreviatura;

    UnidadMedida(String codigo, String nombre, String abreviatura) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.abreviatura = abreviatura;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }

    @Override
    public String getNombre() {
        return nombre;
    }

    public String getAbreviatura() {
        return abreviatura;
    }

    /** Busca por código ("KGM") o por nombre ("kilogramo"), sin distinguir mayúsculas ni tildes. */
    public static Optional<UnidadMedida> deTexto(String texto) {
        String buscado = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return Arrays.stream(values())
                .filter(u -> u.codigo.equalsIgnoreCase(buscado) || u.nombre.equalsIgnoreCase(buscado))
                .findFirst();
    }

    @Converter(autoApply = true)
    public static class EnBase extends Conversor<UnidadMedida> {
        public EnBase() {
            super(UnidadMedida.class);
        }
    }
}
