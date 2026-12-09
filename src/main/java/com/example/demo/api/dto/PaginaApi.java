package com.example.demo.api.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Una página de resultados de la API (la numeración de páginas empieza en 0). */
public record PaginaApi<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {

    public static <E, T> PaginaApi<T> de(Page<E> page, Function<E, T> convertir) {
        return new PaginaApi<>(page.getContent().stream().map(convertir).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
