package com.example.demo;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.model.Proveedor;
import com.example.demo.service.CategoriaService;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ProveedorService;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Los logs de la aplicación se guardan en archivos (además de la consola):
 * kardextock.log con todo desde INFO y kardextock-error.log solo con los errores.
 */
@SpringBootTest
class RegistroDeLogsTest {

    @Value("${logging.file.path}")
    String carpetaLogs;

    @Autowired
    MovimientoService movimientoService;

    @Autowired
    ProductoService productoService;

    @Autowired
    CategoriaService categoriaService;

    @Autowired
    ProveedorService proveedorService;

    @Autowired
    CategoriaRepository categorias;

    @Autowired
    ProductoRepository productos;

    private List<String> lineas(String archivo) throws IOException {
        return Files.readAllLines(Path.of(carpetaLogs, archivo), StandardCharsets.UTF_8);
    }

    private Producto productoNuevo(String nombre) {
        Categoria c = categorias.save(new Categoria("Logs " + nombre, null));
        return productos.save(new Producto(nombre, null, new BigDecimal("1.0"), 0, c));
    }

    @Test
    void movimientoRegistradoQuedaEnElArchivo() throws IOException {
        String nombre = "Producto-" + UUID.randomUUID();
        Producto p = productoNuevo(nombre);

        movimientoService.registrarMovimiento(new Movimiento(p, TipoMovimiento.ENTRADA, 5, null));

        assertTrue(lineas("kardextock.log").stream()
                        .anyMatch(l -> l.contains("INFO") && l.contains(nombre) && l.contains("ENTRADA")
                                && l.contains("0 -> 5")),
                "registra tipo, producto y cambio de stock");
    }

    @Test
    void salidaRechazadaQuedaComoAdvertencia() throws IOException {
        String nombre = "Producto-" + UUID.randomUUID();
        Producto p = productoNuevo(nombre);

        assertThrows(NegocioException.class, () ->
                movimientoService.registrarMovimiento(new Movimiento(p, TipoMovimiento.SALIDA, 3, null)));

        assertTrue(lineas("kardextock.log").stream()
                .anyMatch(l -> l.contains("WARN") && l.contains(nombre) && l.contains("Stock insuficiente")));
    }

    @Test
    void cambiosEnElCatalogoQuedanRegistrados() throws IOException {
        String nombre = "Producto-" + UUID.randomUUID();
        Producto conHistorial = productoNuevo(nombre + "-con-historial");
        movimientoService.registrarMovimiento(new Movimiento(conHistorial, TipoMovimiento.ENTRADA, 1, null));
        Producto sinHistorial = productoNuevo(nombre + "-sin-historial");

        assertThrows(NegocioException.class, () -> productoService.eliminar(conHistorial.getId()));
        productoService.eliminar(sinHistorial.getId());

        List<String> log = lineas("kardextock.log");
        assertTrue(log.stream().anyMatch(l -> l.contains("WARN") && l.contains(nombre + "-con-historial")
                && l.contains("movimientos")), "borrado bloqueado = advertencia");
        assertTrue(log.stream().anyMatch(l -> l.contains("INFO") && l.contains("eliminado")
                && l.contains(nombre + "-sin-historial")));
    }

    @Test
    void categoriasYProveedoresTambienQuedanRegistrados() throws IOException {
        String marca = UUID.randomUUID().toString().substring(0, 8);
        Categoria c = categoriaService.guardar(new Categoria("Cat-" + marca, null));
        Proveedor prov = proveedorService.guardar(new Proveedor("10467793549", "Prov-" + marca));
        categoriaService.eliminar(c.getId());
        proveedorService.eliminar(prov.getId());

        List<String> log = lineas("kardextock.log");
        assertTrue(log.stream().anyMatch(l -> l.contains("Categoría creada") && l.contains("Cat-" + marca)));
        assertTrue(log.stream().anyMatch(l -> l.contains("Categoría eliminada") && l.contains("Cat-" + marca)));
        assertTrue(log.stream().anyMatch(l -> l.contains("Proveedor creado") && l.contains("Prov-" + marca)
                && l.contains("10467793549")));
        assertTrue(log.stream().anyMatch(l -> l.contains("Proveedor eliminado") && l.contains("Prov-" + marca)));
    }

    @Test
    void soloLosErroresVanAlArchivoDeErrores() throws IOException {
        String marca = UUID.randomUUID().toString();
        Logger log = LoggerFactory.getLogger("com.example.demo.prueba");

        log.info("info-{}", marca);
        log.error("error-{}", marca);

        List<String> general = lineas("kardextock.log");
        List<String> errores = lineas("kardextock-error.log");
        assertTrue(general.stream().anyMatch(l -> l.contains("info-" + marca)));
        assertTrue(general.stream().anyMatch(l -> l.contains("error-" + marca)));
        assertTrue(errores.stream().anyMatch(l -> l.contains("error-" + marca)));
        assertFalse(errores.stream().anyMatch(l -> l.contains("info-" + marca)), "INFO no va al archivo de errores");
    }
}
