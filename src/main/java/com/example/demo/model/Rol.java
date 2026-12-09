package com.example.demo.model;

/**
 * Roles de los usuarios.
 * - ADMIN: acceso total (catálogo, movimientos, importación).
 * - OPERADOR: consulta todo y registra movimientos de entrada/salida.
 */
public enum Rol {
    ADMIN,
    OPERADOR
}
