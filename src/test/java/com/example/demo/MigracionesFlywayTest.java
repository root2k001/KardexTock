package com.example.demo;

import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.UsuarioRepository;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Las migraciones de Flyway crean, en una base vacía, exactamente el esquema que esperan las
 * entidades: con el perfil "prod" Hibernate solo valida (ddl-auto=validate) y el arranque falla
 * si falta una tabla o una columna.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:migraciones;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true"})
@ActiveProfiles("prod")
class MigracionesFlywayTest {

    @Value("${spring.jpa.hibernate.ddl-auto}") String ddlAuto;
    @Autowired Flyway flyway;
    @Autowired JdbcTemplate jdbc;
    @Autowired CategoriaRepository categorias;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProductoService productoService;
    @Autowired MovimientoService movimientoService;

    @Test
    void enProduccionHibernateSoloValidaElEsquema() {
        assertEquals("validate", ddlAuto);
    }

    @Test
    void laBaseQuedaEnLaUltimaVersionDeLasMigraciones() {
        assertEquals("4", flyway.info().current().getVersion().getVersion());
        assertEquals(0, flyway.info().pending().length);
    }

    @Test
    void elEsquemaMigradoGuardaUsuariosProductosMovimientosYAuditoria() {
        // UsuariosIniciales ya sembró admin y operador al arrancar (enum rol, columna activo)
        assertTrue(usuarios.findByUsername("admin").isPresent());

        Producto p = productoService.guardar(new Producto("Azúcar Rubia 1kg", "Bolsa", new BigDecimal("4.2"), 0,
                categorias.save(new Categoria("Abarrotes migrados", null))));
        movimientoService.registrarMovimiento(new Movimiento(p, TipoMovimiento.ENTRADA, 12, "compra"));

        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM movimientos WHERE producto_id = ? AND tipo = 'ENTRADA'", Integer.class, p.getId()));
        assertTrue(jdbc.queryForObject(
                "SELECT COUNT(*) FROM productos_aud WHERE id = ?", Integer.class, p.getId()) >= 1);
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM revisiones", Integer.class) >= 1);
    }
}
