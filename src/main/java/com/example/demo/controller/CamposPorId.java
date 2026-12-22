package com.example.demo.controller;

import com.example.demo.exception.NegocioException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Lee formularios con un campo por registro, p. ej. "costo_12" para el producto 12. */
final class CamposPorId {

    private CamposPorId() {
    }

    /**
     * @param esperado cómo describir el valor en el mensaje de error, p. ej. "un número entero"
     * @return id -> valor; null si el campo quedó vacío
     */
    static <T> Map<Long, T> leer(Map<String, String> parametros, String prefijo, Function<String, T> convertir,
                                 String esperado) {
        Map<Long, T> valores = new LinkedHashMap<>();
        parametros.forEach((nombre, texto) -> {
            if (!nombre.startsWith(prefijo)) {
                return;
            }
            try {
                Long id = Long.valueOf(nombre.substring(prefijo.length()));
                valores.put(id, texto.isBlank() ? null : convertir.apply(texto.trim()));
            } catch (NumberFormatException e) {
                throw new NegocioException("\"" + texto + "\" no es " + esperado);
            }
        });
        return valores;
    }
}
