package com.example.demo.config;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Nombre del usuario que inició sesión, para la auditoría. */
public final class UsuarioActual {

    /** Se usa cuando no hay sesión (tareas internas, carga inicial de datos). */
    public static final String SISTEMA = "sistema";

    private UsuarioActual() {
    }

    public static String nombre() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return SISTEMA;
        }
        return auth.getName();
    }
}
