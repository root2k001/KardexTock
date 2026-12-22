package com.example.demo.model;

import jakarta.persistence.AttributeConverter;

import java.util.Arrays;

/** Valor de una tabla de la SUNAT: se guarda por su código (p. ej. "02") y se muestra con su nombre. */
public interface ConCodigo {

    String getCodigo();

    String getNombre();

    /** Guarda en la base el código en lugar del nombre de la constante. */
    abstract class Conversor<E extends Enum<E> & ConCodigo> implements AttributeConverter<E, String> {

        private final Class<E> tipo;

        protected Conversor(Class<E> tipo) {
            this.tipo = tipo;
        }

        @Override
        public String convertToDatabaseColumn(E valor) {
            return valor == null ? null : valor.getCodigo();
        }

        @Override
        public E convertToEntityAttribute(String codigo) {
            if (codigo == null) {
                return null;
            }
            return Arrays.stream(tipo.getEnumConstants()).filter(v -> v.getCodigo().equals(codigo)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Código desconocido de " + tipo.getSimpleName() + ": " + codigo));
        }
    }
}
