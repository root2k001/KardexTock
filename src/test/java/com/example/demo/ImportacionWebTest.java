package com.example.demo;

import com.example.demo.dto.ResultadoImportacion;
import com.example.demo.model.Categoria;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pantalla de importación masiva: permisos, subida, plantilla y descarga de filas rechazadas. */
@SpringBootTest
class ImportacionWebTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final RequestPostProcessor ADMIN = user("admin").roles("ADMIN");
    private static final RequestPostProcessor OPERADOR = user("operador").roles("OPERADOR");

    @Autowired WebApplicationContext ctx;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired ProveedorRepository proveedores;
    @Autowired MovimientoRepository movimientos;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        movimientos.deleteAll();
        productos.deleteAll();
        proveedores.deleteAll();
        categorias.deleteAll();
        categorias.save(new Categoria("Abarrotes", null));
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
    }

    private static MockMultipartFile csv(String nombre, String contenido) {
        return new MockMultipartFile("archivo", nombre, "text/csv", contenido.getBytes(StandardCharsets.UTF_8));
    }

    private static final String CSV_PRODUCTOS = "Nombre,Descripción,Precio,Stock inicial,Stock mínimo,Categoría\n"
            + "Arroz Costeño 5kg,,24.50,10,3,Abarrotes\n"
            + "Fideos Don Vittorio,,barato,0,5,Abarrotes\n";

    @Test
    void elOperadorNoPuedeImportar() throws Exception {
        mvc.perform(get("/importar/productos").with(OPERADOR)).andExpect(status().isForbidden());
        mvc.perform(get("/importar/productos/plantilla").with(OPERADOR)).andExpect(status().isForbidden());
        mvc.perform(multipart("/importar/productos").file(csv("p.csv", CSV_PRODUCTOS)).with(OPERADOR).with(csrf()))
                .andExpect(status().isForbidden());
        assertEquals(0, productos.count());
    }

    @Test
    void elAdminVeElFormularioConLaPlantilla() throws Exception {
        mvc.perform(get("/importar/proveedores").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Importar proveedores")))
                .andExpect(content().string(containsString("/importar/proveedores/plantilla")))
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")));
    }

    @Test
    void unTipoDesconocidoDa404() throws Exception {
        mvc.perform(get("/importar/clientes").with(ADMIN)).andExpect(status().isNotFound());
    }

    @Test
    void descargaLaPlantilla() throws Exception {
        mvc.perform(get("/importar/proveedores/plantilla").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", containsString("plantilla-proveedores.xlsx")));
    }

    @Test
    void importaMuestraElResumenYPermiteDescargarLasRechazadas() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        MvcResult subida = mvc.perform(multipart("/importar/productos").file(csv("productos.csv", CSV_PRODUCTOS))
                        .session(sesion).with(ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/importar/productos"))
                .andReturn();
        ResultadoImportacion resultado = (ResultadoImportacion) subida.getFlashMap().get("resultado");
        assertEquals(1, resultado.importadas());
        assertEquals(1, productos.count());

        mvc.perform(get("/importar/productos").flashAttr("resultado", resultado).session(sesion).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Se importaron 1 de 2 filas")))
                .andExpect(content().string(containsString("Precio: &quot;barato&quot; no es un número")))
                .andExpect(content().string(containsString("/importar/productos/rechazadas")));

        mvc.perform(get("/importar/productos/rechazadas").session(sesion).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", containsString("rechazadas-productos.xlsx")));
    }

    @Test
    void sinImportacionPreviaNoHayRechazadasParaDescargar() throws Exception {
        mvc.perform(get("/importar/productos/rechazadas").with(ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/importar/productos?expirado"));
        mvc.perform(get("/importar/productos").param("expirado", "").with(ADMIN))
                .andExpect(content().string(containsString("No hay filas rechazadas para descargar")));
    }

    @Test
    void erroresDelArchivoSeMuestranComoMensaje() throws Exception {
        mvc.perform(multipart("/importar/productos").with(ADMIN).with(csrf()))
                .andExpect(redirectedUrl("/importar/productos"))
                .andExpect(flash().attribute("error", containsString("Seleccione un archivo")));
        mvc.perform(multipart("/importar/productos").file(csv("productos.pdf", CSV_PRODUCTOS)).with(ADMIN).with(csrf()))
                .andExpect(flash().attribute("error", containsString("Formato no soportado")));
        byte[] grande = new byte[5 * 1024 * 1024 + 1];
        mvc.perform(multipart("/importar/productos")
                        .file(new MockMultipartFile("archivo", "grande.csv", "text/csv", grande)).with(ADMIN).with(csrf()))
                .andExpect(flash().attribute("error", containsString("máximo es 5 MB")));
        assertEquals(0, productos.count());
    }

    @Test
    void lasListasMuestranImportarSoloAlAdmin() throws Exception {
        mvc.perform(get("/productos").with(ADMIN)).andExpect(content().string(containsString("/importar/productos")));
        mvc.perform(get("/proveedores").with(ADMIN)).andExpect(content().string(containsString("/importar/proveedores")));
        mvc.perform(get("/productos").with(OPERADOR)).andExpect(content().string(not(containsString("/importar/productos"))));
        mvc.perform(get("/proveedores").with(OPERADOR)).andExpect(content().string(not(containsString("/importar/proveedores"))));
    }
}
