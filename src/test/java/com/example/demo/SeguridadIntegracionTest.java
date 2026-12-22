package com.example.demo;

import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import com.example.demo.model.Rol;
import com.example.demo.model.Usuario;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Inicio de sesión con usuarios guardados en la base de datos y permisos por rol:
 * ADMIN puede todo; OPERADOR solo consulta y registra movimientos.
 */
@SpringBootTest
class SeguridadIntegracionTest {

    // Contraseñas de los usuarios iniciales en las pruebas (src/test/resources/application.properties)
    static final String CLAVE_ADMIN = "Admin-prueba-123";
    static final String CLAVE_OPERADOR = "Operador-prueba-123";

    @Autowired WebApplicationContext ctx;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        movimientos.deleteAll();
        productos.deleteAll();
        categorias.deleteAll();
    }

    private Producto producto() {
        Categoria c = categorias.save(new Categoria("Abarrotes", null));
        return productos.save(new Producto("Arroz", null, new BigDecimal("4.0"), 10, c));
    }

    // ============================================================ inicio de sesión

    @Test
    void sinSesionSeRedirigeAlLogin() throws Exception {
        mvc.perform(get("/productos"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void paginaDeLoginYEstilosSonPublicos() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"username\"")))
                .andExpect(content().string(containsString("name=\"password\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        mvc.perform(get("/css/estilos.css")).andExpect(status().isOk());
    }

    @Test
    void usuariosInicialesPuedenIniciarSesion() throws Exception {
        mvc.perform(formLogin("/login").user("admin").password(CLAVE_ADMIN))
                .andExpect(authenticated().withUsername("admin").withRoles("ADMIN"))
                .andExpect(redirectedUrl("/"));
        mvc.perform(formLogin("/login").user("operador").password(CLAVE_OPERADOR))
                .andExpect(authenticated().withUsername("operador").withRoles("OPERADOR"));
    }

    @Test
    void claveIncorrectaVuelveAlLoginConError() throws Exception {
        mvc.perform(formLogin("/login").user("admin").password("otra-clave"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
        mvc.perform(get("/login").param("error", ""))
                .andExpect(content().string(containsString("Usuario o contraseña incorrectos")));
    }

    @Test
    void usuarioInactivoNoPuedeIniciarSesion() throws Exception {
        Usuario inactivo = new Usuario("ex.empleado", passwordEncoder.encode("Clave-123"), "Ex empleado", Rol.OPERADOR);
        inactivo.setActivo(false);
        usuarios.save(inactivo);
        try {
            mvc.perform(formLogin("/login").user("ex.empleado").password("Clave-123"))
                    .andExpect(unauthenticated());
        } finally {
            usuarios.delete(inactivo);
        }
    }

    @Test
    void lasClavesSeGuardanCifradas() {
        Usuario admin = usuarios.findByUsername("admin").orElseThrow();
        assertNotEquals(CLAVE_ADMIN, admin.getPassword());
        assertTrue(passwordEncoder.matches(CLAVE_ADMIN, admin.getPassword()));
    }

    @Test
    void cerrarSesion() throws Exception {
        mvc.perform(logout())
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?logout"));
    }

    // ============================================================ permisos por rol

    @Test
    void operadorConsultaPeroNoAdministraElCatalogo() throws Exception {
        Producto p = producto();
        var operador = user("operador").roles("OPERADOR");

        for (String url : new String[]{"/", "/productos", "/categorias", "/proveedores", "/movimientos", "/kardex",
                "/kardex?productoId=" + p.getId(), "/movimientos/nuevo"}) {
            mvc.perform(get(url).with(operador)).andExpect(status().isOk());
        }
        for (String url : new String[]{"/productos/nuevo", "/productos/editar/" + p.getId(), "/categorias/nuevo",
                "/proveedores/nuevo"}) {
            mvc.perform(get(url).with(operador)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/productos/guardar").with(operador).with(csrf())
                        .param("nombre", "Intruso").param("precio", "1").param("stockMinimo", "1")
                        .param("categoria.id", p.getCategoria().getId().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/productos/eliminar/" + p.getId()).with(operador).with(csrf()))
                .andExpect(status().isForbidden());
        assertEquals(1, productos.count(), "no se creó ni se borró nada");
    }

    @Test
    void operadorRegistraMovimientos() throws Exception {
        Producto p = producto();
        mvc.perform(post("/movimientos/guardar").with(user("operador").roles("OPERADOR")).with(csrf())
                        .param("producto.id", p.getId().toString()).param("tipo", "SALIDA").param("cantidad", "3"))
                .andExpect(redirectedUrl("/movimientos"));
        assertEquals(7, productos.findById(p.getId()).orElseThrow().getStock());
    }

    @Test
    void adminAdministraElCatalogo() throws Exception {
        Producto p = producto();
        var admin = user("admin").roles("ADMIN");
        mvc.perform(get("/productos/nuevo").with(admin)).andExpect(status().isOk());
        mvc.perform(get("/productos/editar/" + p.getId()).with(admin)).andExpect(status().isOk());
        mvc.perform(post("/categorias/guardar").with(admin).with(csrf()).param("nombre", "Bebidas"))
                .andExpect(redirectedUrl("/categorias"));
    }

    @Test
    void formulariosSinTokenCsrfSonRechazados() throws Exception {
        mvc.perform(post("/categorias/guardar").with(user("admin").roles("ADMIN")).param("nombre", "Sin token"))
                .andExpect(status().isForbidden());
        assertFalse(categorias.findAll().stream().anyMatch(c -> c.getNombre().equals("Sin token")));
    }

    @Test
    void eliminarYaNoFuncionaConUnEnlaceGet() throws Exception {
        Producto p = producto();
        mvc.perform(get("/productos/eliminar/" + p.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isMethodNotAllowed());
        assertTrue(productos.existsById(p.getId()));
    }

    // ============================================================ interfaz según el rol

    @Test
    void menuMuestraElUsuarioYElBotonDeSalir() throws Exception {
        mvc.perform(get("/").with(user("operador").roles("OPERADOR")))
                .andExpect(content().string(containsString("operador")))
                .andExpect(content().string(containsString("Cerrar sesión")));
    }

    @Test
    void operadorNoVeBotonesDeAdministracion() throws Exception {
        producto();
        mvc.perform(get("/productos").with(user("operador").roles("OPERADOR")))
                .andExpect(content().string(not(containsString("/productos/nuevo"))))
                .andExpect(content().string(not(containsString("/productos/editar/"))))
                .andExpect(content().string(not(containsString("/productos/eliminar/"))));
        mvc.perform(get("/productos").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("/productos/nuevo")))
                .andExpect(content().string(containsString("/productos/eliminar/")));
    }
}
