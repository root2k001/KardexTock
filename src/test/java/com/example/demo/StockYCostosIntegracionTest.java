package com.example.demo;

import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoDocumento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.service.KardexService;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.example.demo.model.TipoMovimiento.ENTRADA;
import static com.example.demo.model.TipoMovimiento.SALIDA;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Stock concurrente, código, costos, anulaciones y lo que un formulario manipulado no debe poder cambiar. */
@SpringBootTest
class StockYCostosIntegracionTest {

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    @Autowired ProductoService productoService;
    @Autowired MovimientoService movimientoService;
    @Autowired KardexService kardexService;
    MockMvc mvc;
    Categoria abarrotes;

    @BeforeEach
    void setup() {
        BaseDeDatosDePrueba.vaciar(jdbc);
        abarrotes = categorias.save(new Categoria("Abarrotes", null));
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity())
                .defaultRequest(get("/").with(user("admin").roles("ADMIN")).with(csrf())).build();
    }

    @AfterEach
    void limpiar() {
        BaseDeDatosDePrueba.vaciar(jdbc);
    }

    private Long crear(String nombre, int stock, String costo) {
        Producto p = new Producto(nombre, null, new BigDecimal("20"), stock, abarrotes);
        p.setCostoInicial(costo == null ? null : new BigDecimal(costo));
        return productoService.guardar(p).getId();
    }

    private Movimiento registrar(Long productoId, TipoMovimiento tipo, TipoOperacion operacion, int cantidad, String costo) {
        Producto p = new Producto();
        p.setId(productoId);
        Movimiento m = new Movimiento(p, tipo, cantidad, null);
        m.setOperacion(operacion);
        m.setCostoUnitario(costo == null ? null : new BigDecimal(costo));
        return movimientoService.registrarMovimiento(m);
    }

    private Producto leer(Long id) {
        return productos.findById(id).orElseThrow();
    }

    private static void assertImporte(String esperado, BigDecimal actual) {
        assertNotNull(actual, "se esperaba " + esperado);
        assertEquals(0, new BigDecimal(esperado).compareTo(actual), "se esperaba " + esperado + " y fue " + actual);
    }

    /** Ejecuta las acciones a la vez y devuelve cuántas fueron rechazadas por una regla de negocio. */
    private static int aLaVez(List<Callable<?>> acciones) throws Exception {
        CountDownLatch salida = new CountDownLatch(1);
        try (ExecutorService hilos = Executors.newFixedThreadPool(acciones.size())) {
            List<Future<Boolean>> resultados = new ArrayList<>();
            for (Callable<?> accion : acciones) {
                resultados.add(hilos.submit(() -> {
                    salida.await();
                    try {
                        accion.call();
                        return false;
                    } catch (NegocioException e) {
                        return true;
                    }
                }));
            }
            salida.countDown();
            int rechazadas = 0;
            for (Future<Boolean> r : resultados) {
                rechazadas += r.get(20, TimeUnit.SECONDS) ? 1 : 0;
            }
            return rechazadas;
        }
    }

    // ============================================================ concurrencia

    @Test
    void dosSalidasSimultaneasNoVendenMasDeLoQueHay() throws Exception {
        Long id = crear("Arroz", 10, "5");
        Callable<?> venta = () -> registrar(id, SALIDA, TipoOperacion.VENTA, 7, null);

        assertEquals(1, aLaVez(List.of(venta, venta)));

        assertEquals(3, leer(id).getStock());
        assertImporte("15", leer(id).getValorStock());
    }

    @Test
    void muchasEntradasSimultaneasSumanTodas() throws Exception {
        Long id = crear("Arroz", 0, null);
        List<Callable<?>> compras = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            compras.add(() -> registrar(id, ENTRADA, TipoOperacion.COMPRA, 5, "2"));
        }
        assertEquals(0, aLaVez(compras));
        assertEquals(40, leer(id).getStock());
        assertImporte("80", leer(id).getValorStock());
    }

    @Test
    void dosAnulacionesSimultaneasSoloAnulanUnaVez() throws Exception {
        Long id = crear("Arroz", 10, "5");
        Long venta = registrar(id, SALIDA, TipoOperacion.VENTA, 4, null).getId();
        Callable<?> anular = () -> movimientoService.anular(venta, "error de tipeo");

        assertEquals(1, aLaVez(List.of(anular, anular)));
        assertEquals(10, leer(id).getStock());
    }

    // ================================================================== código

    @Test
    void elCodigoSeGeneraONoSePuedeRepetir() {
        Producto generado = leer(crear("Arroz", 0, null));
        assertEquals(String.format("P%05d", generado.getId()), generado.getCodigo());

        Producto repetido = new Producto("Azúcar", null, BigDecimal.ONE, 0, abarrotes);
        repetido.setCodigo(" " + generado.getCodigo().toLowerCase() + " ");
        NegocioException e = assertThrows(NegocioException.class, () -> productoService.guardar(repetido));
        assertTrue(e.getMessage().contains("ya lo usa el producto \"Arroz\""), e.getMessage());
        assertEquals(1, productos.count());
    }

    // ================================================================== costos

    @Test
    void elKardexValorizadoCuadraConElProducto() {
        Long id = crear("Arroz", 100, "10");
        registrar(id, ENTRADA, TipoOperacion.COMPRA, 50, "13");
        registrar(id, SALIDA, TipoOperacion.VENTA, 60, null);

        Kardex k = kardexService.generar(id, null, null);

        assertTrue(k.isValorizado());
        assertImporte("1650", k.getCostoEntradas());
        assertImporte("660", k.getCostoSalidas());
        assertImporte("990", k.getValorFinal());
        assertImporte("11", k.getCostoFinal());
        assertImporte("990", leer(id).getValorStock());
    }

    @Test
    void laCompraExigeCostoYLaOperacionDebeCorresponderAlTipo() {
        Long id = crear("Arroz", 10, "5");
        assertThrows(NegocioException.class, () -> registrar(id, ENTRADA, TipoOperacion.COMPRA, 5, null));
        assertThrows(NegocioException.class, () -> registrar(id, ENTRADA, TipoOperacion.VENTA, 5, "1"));
        assertThrows(NegocioException.class, () -> registrar(id, SALIDA, TipoOperacion.COMPRA, 5, "1"));
        assertEquals(10, leer(id).getStock());
    }

    @Test
    void elStockAnteriorALosCostosSeValorizaDesdeQueSeIngresaSuCosto() throws Exception {
        Long id = crear("Arroz", 12, null);
        assertFalse(kardexService.generar(id, null, null).isValorizado());
        mvc.perform(get("/productos/costos")).andExpect(content().string(org.hamcrest.Matchers.containsString("costo_" + id)));

        mvc.perform(post("/productos/costos").param("costo_" + id, "2.5"))
                .andExpect(redirectedUrl("/productos/costos")).andExpect(flash().attributeExists("mensaje"));

        assertImporte("30", leer(id).getValorStock());
        registrar(id, SALIDA, TipoOperacion.VENTA, 2, null);
        assertImporte("25", leer(id).getValorStock());
        assertTrue(productoService.listarSinCosto().isEmpty());
        assertThrows(NegocioException.class, () -> productoService.asignarCostosIniciales(Map.of(id, BigDecimal.ONE)),
                "el costo inicial se ingresa una sola vez");
    }

    @Test
    void unCostoMalEscritoSeRechazaSinGuardarNada() throws Exception {
        Long uno = crear("Arroz", 5, null);
        Long dos = crear("Azúcar", 5, null);
        mvc.perform(post("/productos/costos").param("costo_" + uno, "2").param("costo_" + dos, "abc"))
                .andExpect(flash().attribute("error", "\"abc\" no es un costo válido"));
        mvc.perform(post("/productos/costos").param("costo_" + uno, "2").param("costo_" + dos, "-1"))
                .andExpect(flash().attribute("error", "El costo no puede ser negativo"));
        assertNull(leer(uno).getValorStock());
    }

    // ============================================================= anulaciones

    @Test
    void anularUnaVentaDevuelveElStockASuCostoOriginal() {
        Long id = crear("Arroz", 10, "5");
        Movimiento venta = registrar(id, SALIDA, TipoOperacion.VENTA, 4, null);
        registrar(id, ENTRADA, TipoOperacion.COMPRA, 6, "10"); // el promedio cambia a 7.5

        Movimiento anulacion = movimientoService.anular(venta.getId(), "Cliente desistió");

        assertEquals(ENTRADA, anulacion.getTipo());
        assertImporte("20", anulacion.getCostoTotal());
        assertEquals("Anula el movimiento #" + venta.getId() + ": Cliente desistió", anulacion.getObservacion());
        assertEquals(16, leer(id).getStock());
        assertImporte("110", leer(id).getValorStock());
        assertTrue(movimientos.findById(venta.getId()).orElseThrow().isAnulado());
        assertEquals(4, movimientos.count(), "el original no se borra");
    }

    @Test
    void noSePuedeAnularDosVecesNiAnularUnaAnulacion() {
        Long id = crear("Arroz", 10, "5");
        Long venta = registrar(id, SALIDA, TipoOperacion.VENTA, 4, null).getId();
        Long anulacion = movimientoService.anular(venta, "error").getId();
        assertThrows(NegocioException.class, () -> movimientoService.anular(venta, "otra vez"));
        assertThrows(NegocioException.class, () -> movimientoService.anular(anulacion, "deshacer"));
        assertThrows(NegocioException.class, () -> movimientoService.anular(venta, "  "));
        assertEquals(10, leer(id).getStock());
    }

    @Test
    void noSeAnulaUnaEntradaQueYaSeVendio() {
        Long id = crear("Arroz", 0, null);
        Long compra = registrar(id, ENTRADA, TipoOperacion.COMPRA, 10, "5").getId();
        registrar(id, SALIDA, TipoOperacion.VENTA, 8, null);

        NegocioException e = assertThrows(NegocioException.class, () -> movimientoService.anular(compra, "duplicada"));

        assertTrue(e.getMessage().contains("Stock insuficiente"), e.getMessage());
        assertFalse(movimientos.findById(compra).orElseThrow().isAnulado());
        assertEquals(2, leer(id).getStock());
    }

    @Test
    void elOperadorNoPuedeAnularNiIngresarCostos() throws Exception {
        Long id = crear("Arroz", 10, "5");
        Long venta = registrar(id, SALIDA, TipoOperacion.VENTA, 4, null).getId();
        mvc.perform(post("/movimientos/anular/" + venta).param("motivo", "x").with(user("operador").roles("OPERADOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/productos/costos").with(user("operador").roles("OPERADOR"))).andExpect(status().isForbidden());

        mvc.perform(post("/movimientos/anular/" + venta).param("motivo", "Cantidad equivocada"))
                .andExpect(redirectedUrl("/movimientos")).andExpect(flash().attributeExists("mensaje"));
        assertEquals(10, leer(id).getStock());
        mvc.perform(get("/movimientos")).andExpect(content().string(org.hamcrest.Matchers.containsString("Cantidad equivocada")));
    }

    // ============================================================= formularios

    @Test
    void elFormularioGuardaOperacionCostoYDocumento() throws Exception {
        Long id = crear("Arroz", 0, null);
        mvc.perform(post("/movimientos/guardar").param("producto.id", id.toString()).param("tipo", "ENTRADA")
                        .param("operacion", "COMPRA").param("cantidad", "3").param("costoUnitario", "4.25")
                        .param("docTipo", "FACTURA").param("docSerie", "f001").param("docNumero", "123").param("docFecha", "2026-01-15"))
                .andExpect(redirectedUrl("/movimientos"));
        Movimiento m = movimientos.findAll().get(0);
        assertEquals("Factura F001-123", m.getDocumento());
        assertEquals(TipoDocumento.FACTURA, m.getDocTipo());
        assertImporte("12.75", m.getCostoTotal());
        assertEquals("02", jdbc.queryForObject("SELECT tipo_operacion FROM movimientos WHERE id = ?", String.class, m.getId()),
                "se guarda el código de la tabla 12");

        mvc.perform(post("/movimientos/guardar").param("producto.id", id.toString()).param("tipo", "ENTRADA")
                        .param("cantidad", "3").param("docTipo", "FACTURA"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Ingrese el número del documento")));
    }

    @Test
    void elNavegadorNoPuedeSobrescribirUnMovimientoNiFijarElCostoDelProducto() throws Exception {
        Long id = crear("Arroz", 10, "5");
        Movimiento original = movimientos.findAll().get(0);

        mvc.perform(post("/movimientos/guardar").param("producto.id", id.toString()).param("tipo", "SALIDA")
                .param("cantidad", "1").param("id", original.getId().toString()).param("fecha", "2020-01-01T00:00:00")
                .param("registradoPor", "otro").param("costoTotal", "0.01").param("anulado", "true"));

        assertEquals(2, movimientos.count(), "se registra uno nuevo; el original queda igual");
        Movimiento nuevo = movimientos.findAll().stream().filter(m -> !m.getId().equals(original.getId())).findFirst().orElseThrow();
        assertEquals("admin", nuevo.getRegistradoPor());
        assertTrue(nuevo.getFecha().getYear() > 2020);
        assertImporte("5", nuevo.getCostoTotal());
        assertFalse(nuevo.isAnulado());

        mvc.perform(post("/productos/guardar").param("nombre", "Azúcar").param("precio", "3").param("stockMinimo", "1")
                .param("categoria.id", abarrotes.getId().toString()).param("stock", "4").param("valorStock", "999999")
                .param("costoPromedio", "999999")).andExpect(redirectedUrl("/productos"));
        Producto azucar = productos.findAll().stream().filter(p -> p.getNombre().equals("Azúcar")).findFirst().orElseThrow();
        assertNull(azucar.getValorStock());
        assertNull(azucar.getCostoPromedio());
    }
}
