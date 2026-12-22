package com.example.demo.controller;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import com.example.demo.service.AuditoriaService;
import com.example.demo.service.CategoriaService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ReporteExcelService;
import com.example.demo.config.SeguridadConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pruebas de la capa web de productos con los servicios simulados. */
@WebMvcTest(ProductoController.class)
@Import(SeguridadConfig.class)
@WithMockUser(roles = "ADMIN")
class ProductoControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ProductoService productoService;

    @MockitoBean
    CategoriaService categoriaService;

    @MockitoBean
    AuditoriaService auditoriaService;

    @MockitoBean
    ReporteExcelService reporteExcelService;

    private static Producto producto(long id, String nombre) {
        Producto p = new Producto(nombre, null, new BigDecimal("2.5"), 10, new Categoria("Abarrotes", null));
        p.setId(id);
        return p;
    }

    @Test
    void listaPasaLosFiltrosAlServicio() throws Exception {
        when(productoService.buscar(eq("arroz"), eq(2L), eq(true), any()))
                .thenReturn(new PageImpl<>(List.of(producto(1, "Arroz Costeño")), PageRequest.of(0, 10), 1));

        mvc.perform(get("/productos").param("texto", "arroz").param("categoriaId", "2").param("stockCritico", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("productos/lista"))
                .andExpect(model().attribute("hayFiltros", true))
                .andExpect(content().string(containsString("Arroz Costeño")));
    }

    @Test
    void paginaInexistenteMuestraLaUltima() throws Exception {
        // 14 productos, 10 por página: hay páginas 0 y 1. Se pide la 50.
        when(productoService.buscar(isNull(), isNull(), eq(false), any())).thenAnswer(inv -> {
            Pageable pedida = inv.getArgument(3);
            // como Spring Data: una página fuera de rango llega vacía
            List<Producto> contenido = pedida.getPageNumber() <= 1 ? List.of(producto(1, "Último")) : List.of();
            return new PageImpl<>(contenido, pedida, 14);
        });

        mvc.perform(get("/productos").param("page", "50")).andExpect(status().isOk());

        ArgumentCaptor<Pageable> paginas = ArgumentCaptor.forClass(Pageable.class);
        verify(productoService, times(2)).buscar(isNull(), isNull(), eq(false), paginas.capture());
        assertEquals(50, paginas.getAllValues().get(0).getPageNumber());
        assertEquals(1, paginas.getAllValues().get(1).getPageNumber(), "reintenta con la última página");
    }

    @Test
    void paginaNegativaSeTomaComoLaPrimera() throws Exception {
        when(productoService.buscar(any(), any(), anyBoolean(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        mvc.perform(get("/productos").param("page", "-3")).andExpect(status().isOk());

        ArgumentCaptor<Pageable> pagina = ArgumentCaptor.forClass(Pageable.class);
        verify(productoService).buscar(any(), any(), anyBoolean(), pagina.capture());
        assertEquals(0, pagina.getValue().getPageNumber());
    }

    @Test
    void guardarSinCategoriaVuelveAlFormularioSinGuardar() throws Exception {
        mvc.perform(post("/productos/guardar").with(csrf()).param("nombre", "Pan").param("precio", "1")
                        .param("stockMinimo", "2").param("categoria.id", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("productos/formulario"))
                .andExpect(model().attributeHasFieldErrors("producto", "categoria"))
                .andExpect(content().string(containsString("Seleccione una categoría")));
        verify(productoService, never()).guardar(any());
    }

    @Test
    void guardarValidoRedirigeConMensaje() throws Exception {
        mvc.perform(post("/productos/guardar").with(csrf()).param("nombre", "Pan").param("precio", "1")
                        .param("stockMinimo", "2").param("categoria.id", "4"))
                .andExpect(redirectedUrl("/productos"))
                .andExpect(flash().attribute("mensaje", "Producto guardado exitosamente"));

        ArgumentCaptor<Producto> guardado = ArgumentCaptor.forClass(Producto.class);
        verify(productoService).guardar(guardado.capture());
        assertEquals("Pan", guardado.getValue().getNombre());
        assertEquals(4L, guardado.getValue().getCategoria().getId());
    }

    @Test
    void guardarRechazadoPorNegocioVuelveAlFormularioConLoEscrito() throws Exception {
        when(productoService.guardar(any())).thenThrow(new NegocioException("La categoría solicitada no existe"));

        mvc.perform(post("/productos/guardar").with(csrf()).param("nombre", "Pan").param("precio", "1")
                        .param("stockMinimo", "2").param("categoria.id", "999"))
                .andExpect(status().isOk())
                .andExpect(view().name("productos/formulario"))
                .andExpect(content().string(containsString("La categoría solicitada no existe")))
                .andExpect(content().string(containsString("value=\"Pan\"")));
    }

    @Test
    void editarInexistenteRedirigeConError() throws Exception {
        when(productoService.buscarPorId(99L)).thenThrow(new NegocioException("El producto solicitado no existe"));

        mvc.perform(get("/productos/editar/99"))
                .andExpect(redirectedUrl("/productos"))
                .andExpect(flash().attribute("error", "El producto solicitado no existe"));
    }
}
