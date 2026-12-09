package com.example.demo.api;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Paginación de la API: página desde 0 y como máximo 100 elementos por página. */
final class ApiPaginas {

    static final int TAMANO_MAXIMO = 100;

    private ApiPaginas() {
    }

    static Pageable de(int pagina, int tamano, Sort orden) {
        int tamanoValido = Math.min(Math.max(tamano, 1), TAMANO_MAXIMO);
        return PageRequest.of(Math.max(pagina, 0), tamanoValido, orden);
    }
}
