package com.example.demo;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Conteo;
import com.example.demo.model.ConteoDetalle;
import com.example.demo.model.EstadoConteo;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.service.ConteoService;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Conteo físico de punta a punta: abrir, anotar, aprobar y los ajustes que deja en el kardex. */
@SpringBootTest
class ConteoIntegracionTest {

    private static final RequestPostProcessor OPERADOR = user("operador").roles("OPERADOR");

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    @Autowired ProductoService productoService;
    @Autowired MovimientoService movimientoService;
    @Autowired ConteoService conteoService;
    MockMvc mvc;
    Categoria abarrotes;
    Long arroz;
    Long azucar;

    @BeforeEach
    void setup() {
        BaseDeDatosDePrueba.vaciar(jdbc);
        abarrotes = categorias.save(new Categoria("Abarrotes", null));
        arroz = crear("Arroz", 10, abarrotes);
        azucar = crear("Azúcar", 20, abarrotes);
        crear("Lejía", 7, categorias.save(new Categoria("Limpieza", null)));
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity())
                .defaultRequest(get("/").with(user("admin").roles("ADMIN")).with(csrf())).build();
    }

    @AfterEach
    void limpiar() {
        BaseDeDatosDePrueba.vaciar(jdbc);
    }

    private Long crear(String nombre, int stock, Categoria categoria) {
        Producto p = new Producto(nombre, null, new BigDecimal("8"), stock, categoria);
        p.setCostoInicial(new BigDecimal("5"));
        return productoService.guardar(p).getId();
    }

    private void contar(Conteo conteo, Map<Long, Integer> porProducto) {
        Map<Long, Integer> porDetalle = new HashMap<>();
        for (ConteoDetalle d : conteoService.detallesDe(conteo.getId())) {
            if (porProducto.containsKey(d.getProducto().getId())) {
                porDetalle.put(d.getId(), porProducto.get(d.getProducto().getId()));
            }
        }
        conteoService.guardarCantidades(conteo.getId(), porDetalle);
    }

    private int stock(Long id) {
        return productos.findById(id).orElseThrow().getStock();
    }

    @Test
    void aprobarRegistraUnAjusteSoloPorCadaDiferencia() {
        Conteo conteo = conteoService.abrir(abarrotes.getId());
        assertEquals(2, conteoService.detallesDe(conteo.getId()).size(), "solo la categoría elegida");
        contar(conteo, Map.of(arroz, 8, azucar, 20));

        assertEquals(1, conteoService.aprobar(conteo.getId(), false));

        assertEquals(8, stock(arroz));
        assertEquals(20, stock(azucar));
        List<Movimiento> deArroz = movimientos.findByProductoIdOrderByFechaAscIdAsc(arroz);
        Movimiento ajuste = deArroz.get(deArroz.size() - 1);
        assertEquals(TipoMovimiento.SALIDA, ajuste.getTipo());
        assertEquals(TipoOperacion.AJUSTE, ajuste.getOperacion());
        assertEquals(2, ajuste.getCantidad());
        assertEquals(0, new BigDecimal("10").compareTo(ajuste.getCostoTotal()));
        assertEquals(EstadoConteo.APROBADO, conteoService.buscarPorId(conteo.getId()).getEstado());
        ConteoDetalle detalle = conteoService.detallesDe(conteo.getId()).get(0);
        assertEquals(-2, detalle.getDiferencia(), "la diferencia queda guardada después de ajustar");
    }

    @Test
    void losProductosSinContarNoCambian() {
        Conteo conteo = conteoService.abrir(null);
        assertThrows(NegocioException.class, () -> conteoService.aprobar(conteo.getId(), false), "nadie contó nada");
        contar(conteo, Map.of(arroz, 0));
        assertEquals(1, conteoService.aprobar(conteo.getId(), false));
        assertEquals(0, stock(arroz));
        assertEquals(20, stock(azucar));
    }

    @Test
    void siHuboMovimientosDuranteElConteoPideConfirmarlo() {
        Conteo conteo = conteoService.abrir(null);
        contar(conteo, Map.of(arroz, 10));
        Producto p = new Producto();
        p.setId(arroz);
        movimientoService.registrarMovimiento(new Movimiento(p, TipoMovimiento.SALIDA, 3, null));

        NegocioException e = assertThrows(NegocioException.class, () -> conteoService.aprobar(conteo.getId(), false));
        assertTrue(e.getMessage().contains("Arroz"), e.getMessage());
        assertEquals(7, stock(arroz));

        contar(conteo, Map.of(arroz, 7));
        assertEquals(0, conteoService.aprobar(conteo.getId(), true));
        assertEquals(7, stock(arroz));
    }

    @Test
    void soloHayUnConteoAbiertoYUnoCerradoNoSeToca() {
        Conteo conteo = conteoService.abrir(null);
        assertThrows(NegocioException.class, () -> conteoService.abrir(null));
        conteoService.cancelar(conteo.getId());
        assertThrows(NegocioException.class, () -> contar(conteo, Map.of(arroz, 1)));
        assertThrows(NegocioException.class, () -> conteoService.aprobar(conteo.getId(), true));
        assertEquals(10, stock(arroz));
        assertNotEquals(conteo.getId(), conteoService.abrir(null).getId());
    }

    @Test
    void elOperadorCuentaSinVerElStockYSoloElAdminAprueba() throws Exception {
        mvc.perform(post("/conteos/abrir").with(OPERADOR)).andExpect(status().isForbidden());
        mvc.perform(post("/conteos/abrir").param("categoriaId", "")).andExpect(status().is3xxRedirection());
        Conteo conteo = conteoService.listar().get(0);
        String url = "/conteos/" + conteo.getId();
        Long detalle = conteoService.detallesDe(conteo.getId()).get(0).getId();

        mvc.perform(get(url).with(OPERADOR)).andExpect(status().isOk())
                .andExpect(content().string(containsString("cantidad_" + detalle)))
                .andExpect(content().string(not(containsString("Stock del sistema"))));
        mvc.perform(post(url + "/cantidades").param("cantidad_" + detalle, "9").with(OPERADOR))
                .andExpect(redirectedUrl(url)).andExpect(flash().attributeExists("mensaje"));
        mvc.perform(post(url + "/cantidades").param("cantidad_" + detalle, "nueve").with(OPERADOR))
                .andExpect(flash().attribute("error", "\"nueve\" no es una cantidad entera válida"));
        mvc.perform(post(url + "/aprobar").with(OPERADOR)).andExpect(status().isForbidden());

        mvc.perform(get(url)).andExpect(content().string(containsString("Stock del sistema")));
        mvc.perform(post(url + "/aprobar")).andExpect(flash().attributeExists("mensaje"));
        assertEquals(9, stock(arroz));
        mvc.perform(get(url)).andExpect(status().isOk());
        mvc.perform(get("/conteos")).andExpect(content().string(containsString("APROBADO")));
        mvc.perform(get(url + "/excel")).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("hoja-de-conteo-")));
        mvc.perform(get("/conteos/99999")).andExpect(redirectedUrl("/conteos"));
    }

    @Test
    void unProductoDeUnConteoNoSeElimina() {
        Long nuevo = crear("Sin movimientos", 0, abarrotes);
        conteoService.abrir(null);
        assertThrows(NegocioException.class, () -> productoService.eliminar(nuevo));
    }
}
