package com.example.demo;

import com.example.demo.model.Categoria;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Subida real a Tomcat (no MockMvc): el token CSRF viaja dentro del formulario multipart,
 * como lo envía el navegador, y Spring Security debe aceptarlo.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImportacionServidorTest {

    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");

    @Value("${local.server.port}") int puerto;
    @Value("${kardextock.admin.password}") String claveAdmin;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired ProveedorRepository proveedores;
    @Autowired MovimientoRepository movimientos;

    HttpClient cliente;

    @BeforeEach
    void setup() {
        movimientos.deleteAll();
        productos.deleteAll();
        proveedores.deleteAll();
        categorias.deleteAll();
        categorias.save(new Categoria("Abarrotes", null));
        cliente = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private URI url(String ruta) {
        return URI.create("http://localhost:" + puerto + ruta);
    }

    private String tokenDe(String ruta) throws Exception {
        String html = cliente.send(HttpRequest.newBuilder(url(ruta)).build(), HttpResponse.BodyHandlers.ofString()).body();
        Matcher m = CSRF.matcher(html);
        assertTrue(m.find(), "la página " + ruta + " debe incluir el token CSRF");
        return m.group(1);
    }

    @Test
    void elFormularioMultipartConCsrfImportaEnElServidorReal() throws Exception {
        // 1. Iniciar sesión como admin
        String login = "username=admin&password=" + URLEncoder.encode(claveAdmin, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(tokenDe("/login"), StandardCharsets.UTF_8);
        HttpResponse<String> sesion = cliente.send(HttpRequest.newBuilder(url("/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(login)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals("/", URI.create(sesion.headers().firstValue("Location").orElseThrow()).getPath(), "login fallido");

        // 2. Subir el archivo con el token del formulario, igual que el navegador
        String limite = "----kardextock" + System.nanoTime();
        ByteArrayOutputStream cuerpo = new ByteArrayOutputStream();
        String token = tokenDe("/importar/productos");
        cuerpo.writeBytes(("--" + limite + "\r\nContent-Disposition: form-data; name=\"_csrf\"\r\n\r\n" + token + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
        cuerpo.writeBytes(("--" + limite + "\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"productos.csv\"\r\n"
                + "Content-Type: text/csv\r\n\r\n"
                + "Nombre;Descripción;Precio;Stock inicial;Stock mínimo;Categoría\r\nArroz Costeño 5kg;;24,50;10;3;Abarrotes\r\n"
                + "\r\n--" + limite + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> subida = cliente.send(HttpRequest.newBuilder(url("/importar/productos"))
                .header("Content-Type", "multipart/form-data; boundary=" + limite)
                .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());

        assertEquals(302, subida.statusCode(), "la subida no debe ser rechazada (403 = CSRF no leído)");
        assertEquals("/importar/productos", URI.create(subida.headers().firstValue("Location").orElseThrow()).getPath());
        assertEquals(1, productos.count());

        // 3. La pantalla siguiente muestra el resumen (flash en la sesión)
        String resultado = cliente.send(HttpRequest.newBuilder(url("/importar/productos")).build(),
                HttpResponse.BodyHandlers.ofString()).body();
        assertTrue(resultado.contains("Se importaron 1 de 1 filas"), "debe mostrarse el resumen");
    }
}
