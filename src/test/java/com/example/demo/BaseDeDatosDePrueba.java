package com.example.demo;

import org.springframework.jdbc.core.JdbcTemplate;

/** Vacía las tablas del inventario entre pruebas (las clases de prueba comparten la misma base H2). */
final class BaseDeDatosDePrueba {

    private BaseDeDatosDePrueba() {
    }

    static void vaciar(JdbcTemplate jdbc) {
        jdbc.update("DELETE FROM conteo_detalles");
        jdbc.update("DELETE FROM conteos");
        jdbc.update("UPDATE movimientos SET anula_a_id = NULL");
        for (String tabla : new String[]{"movimientos", "productos", "proveedores", "categorias"}) {
            jdbc.update("DELETE FROM " + tabla);
        }
    }
}
