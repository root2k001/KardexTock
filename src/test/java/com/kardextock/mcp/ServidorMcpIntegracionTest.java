package com.kardextock.mcp;

import com.kardextock.model.Categoria;
import com.kardextock.model.Movimiento;
import com.kardextock.model.Producto;
import com.kardextock.model.TipoMovimiento;
import com.kardextock.model.Usuario;
import com.kardextock.repository.CategoriaRepository;
import com.kardextock.repository.UsuarioRepository;
import com.kardextock.service.MovimientoService;
import com.kardextock.service.ProductoService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Servidor MCP encendido, con el esquema que crean las migraciones: conexión por OAuth de principio
 * a fin, herramientas de consulta y rechazo de todo lo que no tenga un token válido.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mcp;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "kardextock.mcp.habilitado=true",
        "kardextock.mcp.cliente-secreto=" + ServidorMcpIntegracionTest.SECRETO})
@ActiveProfiles("prod")
class ServidorMcpIntegracionTest {

    static final String SECRETO = "secreto-solo-de-prueba-0123456789";
    private static final String CLIENTE = "kardextock-mcp";
    private static final String CLAUDE = "https://claude.ai/api/mcp/auth_callback";
    private static final String VERIFICADOR = "verificador-pkce-de-prueba-con-mas-de-43-caracteres";

    @Autowired WebApplicationContext ctx;
    @Autowired JdbcTemplate jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoService productos;
    @Autowired MovimientoService movimientos;
    @Autowired OAuth2AuthorizationConsentService permisos;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        jdbc.update("DELETE FROM oauth2_authorization");
        for (String usuario : List.of("admin", "operador")) {
            var otorgado = permisos.findById(CLIENTE, usuario);
            if (otorgado != null) {
                permisos.remove(otorgado);
            }
        }
    }

    // ============================================================ conexión

    @Test
    void sinTokenResponde401EIndicaDondeAutorizarse() throws Exception {
        llamar(null, "tools/list", "{}")
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate",
                        containsString("resource_metadata=\"http://localhost/.well-known/oauth-protected-resource/mcp\"")));

        mvc.perform(get("/.well-known/oauth-protected-resource/mcp"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resource").value("http://localhost/mcp"))
                .andExpect(jsonPath("$.authorization_servers", contains("http://localhost")))
                .andExpect(jsonPath("$.scopes_supported", contains("inventario.leer")));

        mvc.perform(get("/.well-known/oauth-authorization-server"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code_challenge_methods_supported", contains("S256")))
                .andExpect(jsonPath("$.grant_types_supported",
                        containsInAnyOrder("authorization_code", "refresh_token")))
                .andExpect(jsonPath("$.registration_endpoint").doesNotExist());
    }

    @Test
    void autorizarPideIniciarSesion() throws Exception {
        mvc.perform(get(autorizar(CLAUDE, true)).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
    }

    @Test
    void elUsuarioVeAQuienDaAccesoYPuedeCancelar() throws Exception {
        String estado = pedirPermiso("operador");
        mvc.perform(get("/oauth2/consentimiento").param("client_id", CLIENTE).param("state", estado)
                        .with(user("operador")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<strong>claude.ai</strong>")));
        // Otra persona no puede aceptar una solicitud ajena
        mvc.perform(get("/oauth2/consentimiento").param("client_id", CLIENTE).param("state", estado)
                        .with(user("admin")))
                .andExpect(redirectedUrl("/"));

        mvc.perform(post("/oauth2/authorize").param("client_id", CLIENTE).param("state", estado).with(user("operador")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", allOf(startsWith(CLAUDE), containsString("error=access_denied"))));
    }

    @Test
    void rechazaRedireccionesDesconocidasYSolicitudesSinPkce() throws Exception {
        mvc.perform(get(autorizar("https://otro-sitio.example/callback", true)).with(user("operador")))
                .andExpect(status().isBadRequest());
        mvc.perform(get(autorizar(CLAUDE, false)).with(user("operador")))
                .andExpect(header().string("Location", containsString("error=invalid_request")));
    }

    @Test
    void sinElSecretoDelClienteNoSeCanjeaElCodigo() throws Exception {
        String codigo = codigo("operador");
        mvc.perform(post("/oauth2/token").with(httpBasic(CLIENTE, "otro-secreto"))
                        .param("grant_type", "authorization_code").param("code", codigo)
                        .param("redirect_uri", CLAUDE).param("code_verifier", VERIFICADOR))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void elTokenSeRenuevaYLaConexionQuedaEnLaBase() throws Exception {
        String respuesta = conectar("operador");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM oauth2_authorization", Integer.class));

        String nueva = mvc.perform(post("/oauth2/token").with(httpBasic(CLIENTE, SECRETO))
                        .param("grant_type", "refresh_token")
                        .param("refresh_token", JsonPath.<String>read(respuesta, "$.refresh_token")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        llamar(JsonPath.read(nueva, "$.access_token"), "tools/list", "{}").andExpect(status().isOk());
        llamar(JsonPath.read(respuesta, "$.access_token"), "tools/list", "{}").andExpect(status().isUnauthorized());
    }

    // ============================================================ límites del acceso

    @Test
    void elTokenSoloSirveParaElServidorMcp() throws Exception {
        String token = token("admin");
        mvc.perform(get("/api/productos").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        // Y la contraseña de un usuario no abre el servidor MCP
        mvc.perform(post("/mcp").with(httpBasic("admin", "Admin-prueba-123"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void desactivarAlUsuarioCortaElAccesoDeSuIa() throws Exception {
        String token = token("operador");
        Usuario operador = usuarios.findByUsername("operador").orElseThrow();
        operador.setActivo(false);
        usuarios.save(operador);
        try {
            llamar(token, "tools/list", "{}").andExpect(status().isUnauthorized());
        } finally {
            operador.setActivo(true);
            usuarios.save(operador);
        }
    }

    @Test
    void todasLasHerramientasSeDeclaranDeSoloLectura() throws Exception {
        String respuesta = llamar(token("operador"), "tools/list", "{}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(JsonPath.read(respuesta, "$.result.tools[*].name"), "resumen_inventario", "buscar_productos",
                "kardex_producto", "listar_movimientos", "tendencia_mensual", "listar_categorias", "listar_proveedores");
        assertEquals(List.of(), JsonPath.read(respuesta, "$.result.tools[?(@.annotations.readOnlyHint != true)]"));
    }

    private static void assertThat(List<String> nombres, String... esperados) {
        org.hamcrest.MatcherAssert.assertThat(nombres, containsInAnyOrder(esperados));
    }

    // ============================================================ herramientas

    @Test
    void laIaConsultaProductosKardexYMovimientos() throws Exception {
        Producto p = new Producto("Azúcar Rubia 1kg", "Bolsa", new BigDecimal("4.2"), 20,
                categorias.save(new Categoria("Abarrotes MCP", null)));
        p.setStockMinimo(18);
        p.setCostoInicial(new BigDecimal("3"));
        Long id = productos.guardar(p).getId();
        movimientos.registrarMovimiento(new Movimiento(productos.buscarPorId(id), TipoMovimiento.SALIDA, 5, "Venta"));
        String token = token("operador");

        usar(token, "buscar_productos", "{\"texto\":\"rubia\",\"soloStockCritico\":true}")
                .andExpect(jsonPath("$.result.isError").value(false))
                .andExpect(texto(allOf(containsString("\"stock\":15"), containsString("Azúcar Rubia 1kg"),
                        containsString("Abarrotes MCP"))));
        usar(token, "kardex_producto", "{\"productoId\":" + id + ",\"desde\":\"2020-01-01\"}")
                .andExpect(texto(allOf(containsString("\"saldoFinal\":15"), containsString("\"valorFinal\":45.00"),
                        containsString("\"filasOmitidas\":0"))));
        usar(token, "listar_movimientos", "{\"productoId\":" + id + ",\"tipo\":\"SALIDA\"}")
                .andExpect(texto(allOf(containsString("\"totalElementos\":1"), containsString("\"cantidad\":5"))));
        usar(token, "resumen_inventario", "{}").andExpect(texto(containsString("\"unidadesEnStock\"")));
        usar(token, "tendencia_mensual", "{\"meses\":99}").andExpect(texto(containsString("\"meses\"")));
        usar(token, "listar_categorias", "{}").andExpect(texto(containsString("Abarrotes MCP")));
        usar(token, "listar_proveedores", "{}").andExpect(texto(containsString("\"proveedores\"")));
    }

    @Test
    void losErroresDeNegocioLleganComoMensajeALaIa() throws Exception {
        String token = token("operador");
        usar(token, "kardex_producto", "{\"productoId\":999999}")
                .andExpect(jsonPath("$.result.isError").value(true))
                .andExpect(texto(containsString("El producto solicitado no existe")));
        usar(token, "listar_movimientos", "{\"desde\":\"2026-02-01\",\"hasta\":\"2026-01-01\"}")
                .andExpect(jsonPath("$.result.isError").value(true));
    }

    // ============================================================ apoyo

    private static org.springframework.test.web.servlet.ResultMatcher texto(org.hamcrest.Matcher<String> esperado) {
        return resultado -> org.hamcrest.MatcherAssert.assertThat(JsonPath.<String>read(
                resultado.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.result.content[0].text"), esperado);
    }

    private ResultActions usar(String token, String herramienta, String argumentos) throws Exception {
        return llamar(token, "tools/call", "{\"name\":\"" + herramienta + "\",\"arguments\":" + argumentos + "}")
                .andExpect(status().isOk());
    }

    private ResultActions llamar(String token, String metodo, String parametros) throws Exception {
        var peticion = post("/mcp").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + metodo + "\",\"params\":" + parametros + "}");
        if (token != null) {
            peticion.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(peticion);
    }

    private static String autorizar(String redireccion, boolean conPkce) throws Exception {
        UriComponentsBuilder url = UriComponentsBuilder.fromPath("/oauth2/authorize")
                .queryParam("response_type", "code").queryParam("client_id", CLIENTE)
                .queryParam("redirect_uri", redireccion).queryParam("scope", "inventario.leer")
                .queryParam("state", "estado-de-claude").queryParam("resource", "http://localhost/mcp");
        if (conPkce) {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(VERIFICADOR.getBytes(StandardCharsets.US_ASCII));
            url.queryParam("code_challenge", Base64.getUrlEncoder().withoutPadding().encodeToString(hash))
                    .queryParam("code_challenge_method", "S256");
        }
        return url.build().toUriString();
    }

    /** Abre la solicitud como el usuario y devuelve el estado de la pantalla de permiso. */
    private String pedirPermiso(String username) throws Exception {
        MvcResult r = mvc.perform(get(autorizar(CLAUDE, true)).with(user(username)))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/oauth2/consentimiento"))).andReturn();
        return parametro(r, "state");
    }

    private String codigo(String username) throws Exception {
        MvcResult r = mvc.perform(get(autorizar(CLAUDE, true)).with(user(username))).andReturn();
        if (r.getResponse().getHeader("Location").contains("/oauth2/consentimiento")) {
            r = mvc.perform(post("/oauth2/authorize").param("client_id", CLIENTE).param("scope", "inventario.leer")
                    .param("state", parametro(r, "state")).with(user(username))).andReturn();
        }
        assertEquals("estado-de-claude", parametro(r, "state"));
        return parametro(r, "code");
    }

    private String conectar(String username) throws Exception {
        return mvc.perform(post("/oauth2/token").with(httpBasic(CLIENTE, SECRETO))
                        .param("grant_type", "authorization_code").param("code", codigo(username))
                        .param("redirect_uri", CLAUDE).param("code_verifier", VERIFICADOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("inventario.leer"))
                .andReturn().getResponse().getContentAsString();
    }

    private String token(String username) throws Exception {
        return JsonPath.read(conectar(username), "$.access_token");
    }

    private static String parametro(MvcResult r, String nombre) {
        String valor = UriComponentsBuilder.fromUriString(r.getResponse().getHeader("Location")).build()
                .getQueryParams().getFirst(nombre);
        assertNotNull(valor, nombre);
        return java.net.URLDecoder.decode(valor, StandardCharsets.UTF_8);
    }
}
