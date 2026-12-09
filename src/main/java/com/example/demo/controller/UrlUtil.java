package com.example.demo.controller;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponents;

/** Utilidades para armar enlaces que conservan los filtros de la página actual. */
final class UrlUtil {

    private UrlUtil() {
    }

    /**
     * Parámetros de la petición actual sin "page" (p. ej. "texto=arroz&categoriaId=2"),
     * o cadena vacía si no hay filtros. Sirve para los enlaces de paginación y exportación.
     */
    static String filtrosActuales() {
        UriComponents actual = ServletUriComponentsBuilder.fromCurrentRequest()
                .replaceQueryParam("page")
                .build();
        String query = actual.getQuery();
        return query == null ? "" : query;
    }
}
