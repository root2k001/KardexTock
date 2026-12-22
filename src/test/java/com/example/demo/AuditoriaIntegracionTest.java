package com.example.demo;

import com.example.demo.dto.CambioProducto;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.service.AuditoriaService;
import com.example.demo.service.ProductoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Auditoría: quién y cuándo creó o modificó un producto y quién registró cada movimiento. */
@SpringBootTest
class AuditoriaIntegracionTest {

    @Autowired WebApplicationContext ctx;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    @Autowired ProductoService productoService;
    @Autowired AuditoriaService auditoriaService;
    MockMvc mvc;
    Long categoriaId;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        SecurityContextHolder.clearContext();
        movimientos.deleteAll();
        productos.deleteAll();
        categorias.deleteAll();
        categoriaId = categorias.save(new Categoria("Abarrotes", null)).getId();
    }

    private Long crearProductoComo(String usuario, String nombre, int stockInicial) throws Exception {
        mvc.perform(post("/productos/guardar").with(user(usuario).roles("ADMIN")).with(csrf())
                        .param("nombre", nombre).param("precio", "4").param("stockMinimo", "5")
                        .param("categoria.id", categoriaId.toString()).param("stock", String.valueOf(stockInicial)))
                .andExpect(redirectedUrl("/productos"));
        return productos.findAll().stream().filter(p -> p.getNombre().equals(nombre)).findFirst().orElseThrow().getId();
    }

    @Test
    void historialRegistraQuienCreoYQuienModificoElProducto() throws Exception {
        Long id = crearProductoComo("ana", "Arroz", 0);
        mvc.perform(post("/productos/guardar").with(user("luis").roles("ADMIN")).with(csrf())
                        .param("id", id.toString()).param("nombre", "Arroz Costeño").param("precio", "4.5")
                        .param("stockMinimo", "5").param("categoria.id", categoriaId.toString()))
                .andExpect(redirectedUrl("/productos"));

        List<CambioProducto> historial = auditoriaService.historialDeProducto(id);

        assertEquals(2, historial.size());
        CambioProducto modificacion = historial.get(0); // el más reciente primero
        assertEquals("luis", modificacion.usuario());
        assertEquals("Modificado", modificacion.accion());
        assertEquals(List.of("Nombre: Arroz → Arroz Costeño", "Precio: S/ 4.00 → S/ 4.50"), modificacion.cambios());
        assertNotNull(modificacion.fecha());

        CambioProducto creacion = historial.get(1);
        assertEquals("ana", creacion.usuario());
        assertEquals("Creado", creacion.accion());
        assertEquals("Arroz", creacion.nombre());
        assertFalse(modificacion.fecha().isBefore(creacion.fecha()));
    }

    @Test
    void guardarSinCambiosNoAgregaUnaRevision() throws Exception {
        Long id = crearProductoComo("ana", "Azúcar", 0);
        mvc.perform(post("/productos/guardar").with(user("luis").roles("ADMIN")).with(csrf())
                .param("id", id.toString()).param("nombre", "Azúcar").param("precio", "4")
                .param("stockMinimo", "5").param("categoria.id", categoriaId.toString()));

        assertEquals(1, auditoriaService.historialDeProducto(id).size());
    }

    @Test
    void movimientosDeStockNoEnsucianElHistorial() throws Exception {
        Long id = crearProductoComo("ana", "Aceite", 10);
        mvc.perform(post("/movimientos/guardar").with(user("operador").roles("OPERADOR")).with(csrf())
                .param("producto.id", id.toString()).param("tipo", "SALIDA").param("cantidad", "3"));

        assertEquals(7, productos.findById(id).orElseThrow().getStock());
        assertEquals(1, auditoriaService.historialDeProducto(id).size(), "el stock cambia solo por movimientos");
    }

    @Test
    void cadaMovimientoGuardaQuienLoRegistro() throws Exception {
        Long id = crearProductoComo("ana", "Fideos", 10); // stock inicial = ENTRADA registrada por ana
        mvc.perform(post("/movimientos/guardar").with(user("operador").roles("OPERADOR")).with(csrf())
                .param("producto.id", id.toString()).param("tipo", "SALIDA").param("cantidad", "2"));

        List<Movimiento> registrados = movimientos.findAll(Sort.by("id"));
        assertEquals("ana", registrados.get(0).getRegistradoPor());
        assertEquals("operador", registrados.get(1).getRegistradoPor());

        mvc.perform(get("/movimientos").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("operador")));
    }

    @Test
    void cambiosSinSesionSeAtribuyenAlSistema() {
        Producto p = new Producto("Sal", null, new BigDecimal("1.0"), 4, categorias.findById(categoriaId).orElseThrow());
        Long id = productoService.guardar(p).getId();

        assertEquals("sistema", auditoriaService.historialDeProducto(id).get(0).usuario());
        assertEquals("sistema", movimientos.findByProductoIdOrderByFechaAscIdAsc(id).get(0).getRegistradoPor());
    }

    @Test
    void pantallaDeHistorialMuestraLosCambios() throws Exception {
        Long id = crearProductoComo("ana", "Leche", 0);

        mvc.perform(get("/productos/" + id + "/historial").with(user("operador").roles("OPERADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Leche")))
                .andExpect(content().string(containsString("ana")))
                .andExpect(content().string(containsString("Creado")));
    }

    @Test
    void historialDeProductoInexistenteVuelveALaLista() throws Exception {
        mvc.perform(get("/productos/99999/historial").with(user("admin").roles("ADMIN")))
                .andExpect(redirectedUrl("/productos"))
                .andExpect(flash().attribute("error", "El producto solicitado no existe"));
    }
}
