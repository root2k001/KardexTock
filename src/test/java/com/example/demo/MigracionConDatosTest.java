package com.example.demo;

import org.flywaydb.core.Flyway;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/** Una base que ya tenía datos en la versión 1 (como la publicada) pasa a la última sin perder ni inventar nada. */
class MigracionConDatosTest {

    @Test
    void losDatosDeLaVersion1SeConservan() {
        JdbcDataSource base = new JdbcDataSource();
        base.setURL("jdbc:h2:mem:migracion-con-datos;MODE=MySQL;DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbc = new JdbcTemplate(base);
        Flyway.configure().dataSource(base).target("1").load().migrate();
        jdbc.update("INSERT INTO categorias (nombre) VALUES ('Abarrotes')");
        jdbc.update("INSERT INTO productos (nombre, precio, stock, categoria_id) VALUES ('Arroz', 4.35, 12, 1)");
        jdbc.update("INSERT INTO productos (id, nombre, precio, stock, categoria_id) VALUES (1234567, 'Sal', 1.1, 0, 1)");
        jdbc.update("INSERT INTO movimientos (tipo, cantidad, fecha, observacion, producto_id) "
                + "VALUES ('ENTRADA', 15, '2026-01-05 10:00:00', 'Stock inicial', 1)");
        jdbc.update("INSERT INTO movimientos (tipo, cantidad, fecha, producto_id) VALUES ('SALIDA', 3, '2026-01-06 10:00:00', 1)");

        Flyway.configure().dataSource(base).load().migrate();

        assertEquals("P00001", jdbc.queryForObject("SELECT codigo FROM productos WHERE id = 1", String.class));
        assertEquals("P1234567", jdbc.queryForObject("SELECT codigo FROM productos WHERE id = 1234567", String.class),
                "un id largo no se recorta");
        assertEquals(new BigDecimal("4.35"), jdbc.queryForObject("SELECT precio FROM productos WHERE id = 1", BigDecimal.class));
        assertEquals(12, jdbc.queryForObject("SELECT stock FROM productos WHERE id = 1", Integer.class));
        assertEquals("NIU", jdbc.queryForObject("SELECT unidad_medida FROM productos WHERE id = 1", String.class));
        assertNull(jdbc.queryForObject("SELECT valor_stock FROM productos WHERE id = 1", BigDecimal.class),
                "el costo no se deduce del precio de venta");
        assertEquals("16", jdbc.queryForObject("SELECT tipo_operacion FROM movimientos WHERE id = 1", String.class));
        assertEquals("99", jdbc.queryForObject("SELECT tipo_operacion FROM movimientos WHERE id = 2", String.class));
        assertFalse(jdbc.queryForObject("SELECT anulado FROM movimientos WHERE id = 2", Boolean.class));
    }
}
