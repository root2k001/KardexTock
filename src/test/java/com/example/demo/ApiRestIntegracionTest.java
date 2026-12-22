package com.example.demo;

import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * API REST (/api/**) para integraciones: autenticación HTTP Basic con los usuarios de la
 * base de datos, respuestas JSON y errores en formato Problem Details (RFC 9457).
 */
@SpringBootTest
class ApiRestIntegracionTest {

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    @Autowired ProveedorRepository proveedores;
    MockMvc mvc;

    final RequestPostProcessor admin = httpBasic("admin", SeguridadIntegracionTest.CLAVE_ADMIN);
    final RequestPostProcessor operador = httpBasic("operador", SeguridadIntegracionTest.CLAVE_OPERADOR);

    Long abarrotes;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        movimientos.deleteAll();
        productos.deleteAll();
        proveedores.deleteAll();
        categorias.deleteAll();
        abarrotes = categorias.save(new Categoria("Abarrotes", "Secos")).getId();
    }

    @AfterEach
    void limpiar() {
        BaseDeDatosDePrueba.vaciar(jdbc);
    }

    private Producto producto(String nombre, int stock, int stockMinimo) {
        Producto p = new Producto(nombre, null, new BigDecimal("2.5"), stock, categorias.findById(abarrotes).orElseThrow());
        p.setStockMinimo(stockMinimo);
        return productos.save(p);
    }

    // ============================================================ autenticación

    @Test
    void sinCredencialesResponde401SinRedirigirAlLogin() throws Exception {
        mvc.perform(get("/api/productos"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location"));
    }

    @Test
    void claveIncorrectaResponde401() throws Exception {
        mvc.perform(get("/api/productos").with(httpBasic("admin", "otra")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void laApiNoCreaSesiones() throws Exception {
        MvcResult r = mvc.perform(get("/api/categorias").with(admin)).andExpect(status().isOk()).andReturn();
        assertNull(r.getRequest().getSession(false));
    }

    // ============================================================ consultas

    @Test
    void listaProductosPaginadosYOrdenadosPorNombre() throws Exception {
        producto("Fideos", 10, 2);
        producto("Arroz", 10, 2);
        producto("Café", 1, 2);

        mvc.perform(get("/api/productos").param("tamano", "2").with(operador))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.contenido", hasSize(2)))
                .andExpect(jsonPath("$.contenido[0].nombre").value("Arroz"))
                .andExpect(jsonPath("$.contenido[0].categoria").value("Abarrotes"))
                .andExpect(jsonPath("$.contenido[1].nombre").value("Café"))
                .andExpect(jsonPath("$.contenido[1].stockCritico").value(true))
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.totalElementos").value(3))
                .andExpect(jsonPath("$.totalPaginas").value(2));
    }

    @Test
    void filtraProductosPorTextoYStockCritico() throws Exception {
        producto("Arroz", 10, 2);
        producto("Arroz integral", 1, 2);

        mvc.perform(get("/api/productos").param("texto", "arroz").param("stockCritico", "true").with(admin))
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].nombre").value("Arroz integral"));
    }

    @Test
    void tamanoDePaginaTieneUnMaximo() throws Exception {
        mvc.perform(get("/api/productos").param("tamano", "5000").with(admin))
                .andExpect(jsonPath("$.tamano").value(100));
    }

    @Test
    void productoPorId() throws Exception {
        Producto p = producto("Azúcar", 7, 2);
        mvc.perform(get("/api/productos/" + p.getId()).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(p.getId()))
                .andExpect(jsonPath("$.stock").value(7))
                .andExpect(jsonPath("$.categoriaId").value(abarrotes));
    }

    @Test
    void productoInexistenteResponde404ConProblemDetails() throws Exception {
        mvc.perform(get("/api/productos/99999").with(admin))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("El producto solicitado no existe"));
    }

    @Test
    void categoriasYProveedores() throws Exception {
        proveedores.save(new Proveedor("20123456786", "Distribuidora Andina SAC"));
        mvc.perform(get("/api/categorias").with(operador))
                .andExpect(jsonPath("$[0].nombre").value("Abarrotes"))
                .andExpect(jsonPath("$[0].descripcion").value("Secos"));
        mvc.perform(get("/api/proveedores").with(operador))
                .andExpect(jsonPath("$[0].ruc").value("20123456786"))
                .andExpect(jsonPath("$[0].razonSocial").value("Distribuidora Andina SAC"));
    }

    @Test
    void kardexDeUnProductoConFechasIso() throws Exception {
        Producto p = producto("Aceite", 0, 1);
        Movimiento entrada = new Movimiento(p, TipoMovimiento.ENTRADA, 10, "Compra");
        entrada.setFecha(LocalDateTime.of(2026, 3, 1, 9, 30));
        movimientos.save(entrada);
        Movimiento salida = new Movimiento(p, TipoMovimiento.SALIDA, 4, null);
        salida.setFecha(LocalDateTime.of(2026, 3, 20, 9, 0));
        movimientos.save(salida);
        p.setStock(6);
        productos.save(p);

        mvc.perform(get("/api/productos/" + p.getId() + "/kardex").param("desde", "2026-03-10").with(operador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.producto").value("Aceite"))
                .andExpect(jsonPath("$.desde").value("2026-03-10"))
                .andExpect(jsonPath("$.saldoInicial").value(10))
                .andExpect(jsonPath("$.filas", hasSize(1)))
                .andExpect(jsonPath("$.filas[0].fecha").value("2026-03-20T09:00:00"))
                .andExpect(jsonPath("$.filas[0].salida").value(4))
                .andExpect(jsonPath("$.filas[0].saldo").value(6))
                .andExpect(jsonPath("$.saldoFinal").value(6));
    }

    @Test
    void kardexConFechasInvertidasResponde422() throws Exception {
        Producto p = producto("Sal", 1, 0);
        mvc.perform(get("/api/productos/" + p.getId() + "/kardex")
                        .param("desde", "2026-05-02").param("hasta", "2026-05-01").with(admin))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("no puede ser posterior")));
    }

    @Test
    void movimientosFiltradosPorTipo() throws Exception {
        Producto p = producto("Leche", 0, 1);
        movimientos.save(new Movimiento(p, TipoMovimiento.ENTRADA, 5, null));
        movimientos.save(new Movimiento(p, TipoMovimiento.SALIDA, 2, null));

        mvc.perform(get("/api/movimientos").param("tipo", "SALIDA").with(operador))
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].tipo").value("SALIDA"))
                .andExpect(jsonPath("$.contenido[0].producto").value("Leche"));
    }

    @Test
    void dashboard() throws Exception {
        producto("Con stock", 50, 5);
        producto("Agotado", 0, 5);

        mvc.perform(get("/api/dashboard").with(operador))
                .andExpect(jsonPath("$.totalProductos").value(2))
                .andExpect(jsonPath("$.unidadesEnStock").value(50))
                .andExpect(jsonPath("$.productosStockCritico", hasSize(1)))
                .andExpect(jsonPath("$.productosStockCritico[0].nombre").value("Agotado"));
    }

    // ============================================================ registro de movimientos

    @Test
    void operadorRegistraUnMovimiento() throws Exception {
        Producto p = producto("Arroz", 10, 2);

        mvc.perform(post("/api/movimientos").with(operador).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productoId\": " + p.getId() + ", \"tipo\": \"SALIDA\", \"cantidad\": 3, \"observacion\": \"Venta\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/movimientos/\\d+")))
                .andExpect(jsonPath("$.tipo").value("SALIDA"))
                .andExpect(jsonPath("$.cantidad").value(3))
                .andExpect(jsonPath("$.registradoPor").value("operador"));

        assertEquals(7, productos.findById(p.getId()).orElseThrow().getStock());
    }

    @Test
    void movimientoPorId() throws Exception {
        Producto p = producto("Arroz", 0, 2);
        Movimiento m = movimientos.save(new Movimiento(p, TipoMovimiento.ENTRADA, 4, null));
        mvc.perform(get("/api/movimientos/" + m.getId()).with(admin))
                .andExpect(jsonPath("$.productoId").value(p.getId()))
                .andExpect(jsonPath("$.cantidad").value(4));
        mvc.perform(get("/api/movimientos/99999").with(admin)).andExpect(status().isNotFound());
    }

    @Test
    void stockInsuficienteResponde422SinCambiarElStock() throws Exception {
        Producto p = producto("Aceite", 4, 1);

        mvc.perform(post("/api/movimientos").with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productoId\": " + p.getId() + ", \"tipo\": \"SALIDA\", \"cantidad\": 10}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("Stock insuficiente")));

        assertEquals(4, productos.findById(p.getId()).orElseThrow().getStock());
    }

    @Test
    void datosInvalidosResponden400ConElErrorDeCadaCampo() throws Exception {
        mvc.perform(post("/api/movimientos").with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\": \"ENTRADA\", \"cantidad\": -1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.productoId").exists())
                .andExpect(jsonPath("$.errores.cantidad").value("La cantidad debe ser mayor que cero"));
    }

    @Test
    void jsonMalFormadoResponde400() throws Exception {
        mvc.perform(post("/api/movimientos").with(admin).contentType(MediaType.APPLICATION_JSON).content("{no es json"))
                .andExpect(status().isBadRequest());
    }

    // ============================================================ productos (solo ADMIN)

    @Test
    void adminCreaYActualizaProductos() throws Exception {
        MvcResult creado = mvc.perform(post("/api/productos").with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\": \"Quinua\", \"precio\": 12.5, \"stockInicial\": 10, \"stockMinimo\": 3, "
                                + "\"categoriaId\": " + abarrotes + "}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/productos/\\d+")))
                .andExpect(jsonPath("$.stock").value(10))
                .andReturn();
        String location = creado.getResponse().getHeader("Location");
        Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
        assertEquals(1, movimientos.findByProductoIdOrderByFechaAscIdAsc(id).size(), "stock inicial = ENTRADA");

        mvc.perform(put("/api/productos/" + id).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\": \"Quinua blanca\", \"precio\": 13, \"stockInicial\": 999, \"stockMinimo\": 4, "
                                + "\"categoriaId\": " + abarrotes + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Quinua blanca"))
                .andExpect(jsonPath("$.stock").value(10));
    }

    @Test
    void operadorNoPuedeCrearNiEditarProductos() throws Exception {
        Producto p = producto("Arroz", 1, 1);
        String json = "{\"nombre\": \"X\", \"precio\": 1, \"stockMinimo\": 1, \"categoriaId\": " + abarrotes + "}";
        mvc.perform(post("/api/productos").with(operador).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/productos/" + p.getId()).with(operador).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isForbidden());
        assertEquals(1, productos.count());
    }

    @Test
    void crearProductoConCategoriaInexistenteResponde404() throws Exception {
        mvc.perform(post("/api/productos").with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\": \"X\", \"precio\": 1, \"stockMinimo\": 1, \"categoriaId\": 99999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La categoría solicitada no existe"));
        assertEquals(0, productos.count());
    }

    // ============================================================ documentación

    @Test
    void documentacionOpenApiDisponibleConSesion() throws Exception {
        mvc.perform(get("/v3/api-docs").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/productos']").exists())
                .andExpect(jsonPath("$.paths['/api/movimientos'].post").exists())
                .andExpect(jsonPath("$.paths['/productos']").doesNotExist())
                .andExpect(jsonPath("$.components.securitySchemes.basicAuth.scheme").value("basic"));
        mvc.perform(get("/swagger-ui/index.html").with(user("operador").roles("OPERADOR")))
                .andExpect(status().isOk());
    }

    @Test
    void documentacionRequiereIniciarSesion() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(redirectedUrl("/login"));
    }

    // =================================================== costos y anulaciones

    @Test
    void compraConCostoYDocumentoYLuegoSeAnula() throws Exception {
        Producto p = producto("Arroz", 0, 1);
        String compra = """
                {"productoId": %d, "tipo": "ENTRADA", "cantidad": 10, "operacion": "COMPRA", "costoUnitario": 4.5,
                 "docTipo": "FACTURA", "docSerie": "F001", "docNumero": "77", "docFecha": "2026-01-15"}""".formatted(p.getId());
        mvc.perform(post("/api/movimientos").with(operador).contentType(MediaType.APPLICATION_JSON).content(compra))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.costoTotal").value(45.0))
                .andExpect(jsonPath("$.documento").value("Factura F001-77"));
        Long id = movimientos.findByProducto(p).get(0).getId();
        String anulacion = "/api/movimientos/" + id + "/anulacion";

        mvc.perform(post(anulacion).with(operador).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"x\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(anulacion).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(anulacion).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Duplicada\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("SALIDA"))
                .andExpect(jsonPath("$.anulaA").value(id));
        mvc.perform(post(anulacion).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Duplicada\"}"))
                .andExpect(status().isUnprocessableContent());

        mvc.perform(get("/api/productos/" + p.getId() + "/kardex").with(operador))
                .andExpect(jsonPath("$.valorizado").value(true))
                .andExpect(jsonPath("$.valorFinal").value(0.0))
                .andExpect(jsonPath("$.filas[0].anulado").value(true));
    }

    @Test
    void actualizarSinIndicarCodigoNiUnidadLosConserva() throws Exception {
        String datos = """
                {"nombre": "Queso", "precio": 30, "stockMinimo": 1, "categoriaId": %d %s}""";
        mvc.perform(post("/api/productos").with(admin).contentType(MediaType.APPLICATION_JSON).content(datos.formatted(abarrotes,
                        ", \"codigo\": \"que-1\", \"unidadMedida\": \"KILOGRAMO\", \"stockInicial\": 2, \"costoInicial\": 18")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("QUE-1"))
                .andExpect(jsonPath("$.valorStock").value(36.0));
        Long id = productos.findByCodigo("QUE-1").orElseThrow().getId();
        mvc.perform(put("/api/productos/" + id).with(admin).contentType(MediaType.APPLICATION_JSON).content(datos.formatted(abarrotes, "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("QUE-1"))
                .andExpect(jsonPath("$.unidadMedida").value("KILOGRAMO"));
    }
}
