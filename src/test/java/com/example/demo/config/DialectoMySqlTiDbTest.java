package com.example.demo.config;

import com.example.demo.model.Producto;
import com.example.demo.service.BloqueoProducto;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TiDB rechaza "FOR UPDATE OF alias": el SQL del bloqueo no debe llevarlo. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dialecto;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.database-platform=com.example.demo.config.DialectoMySqlTiDb",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
                + "com.example.demo.config.DialectoMySqlTiDbTest$Registro"})
class DialectoMySqlTiDbTest {

    /** Guarda cada sentencia SQL que envía Hibernate. */
    public static class Registro implements StatementInspector {
        static final List<String> SENTENCIAS = new CopyOnWriteArrayList<>();

        @Override
        public String inspect(String sql) {
            SENTENCIAS.add(sql);
            return sql;
        }
    }

    @Autowired BloqueoProducto bloqueo;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaccion;

    @Test
    void elBloqueoNoUsaElAliasDeLaTabla() {
        jdbc.update("INSERT INTO categorias (id, nombre) VALUES (1, 'Abarrotes')");
        jdbc.update("INSERT INTO productos (id, nombre, precio, stock, categoria_id) VALUES (1, 'Arroz', 4, 3, 1)");
        Registro.SENTENCIAS.clear();

        int stock = transaccion.execute(t -> bloqueo.bloquear(1L).map(Producto::getStock).orElseThrow());

        assertEquals(3, stock);
        List<String> bloqueos = Registro.SENTENCIAS.stream().filter(s -> s.toLowerCase().contains("for update")).toList();
        assertEquals(1, bloqueos.size(), Registro.SENTENCIAS::toString);
        assertTrue(bloqueos.get(0).toLowerCase().trim().endsWith("for update"), bloqueos.get(0));
    }
}
