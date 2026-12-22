package com.example.demo.controller;

import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import com.example.demo.service.KardexService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ReporteExcelService;
import com.example.demo.service.ReporteSunatService;
import com.example.demo.config.EmpresaProperties;
import com.example.demo.config.SeguridadConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pruebas de la capa web del kardex con los servicios simulados. */
@WebMvcTest(KardexController.class)
@Import(SeguridadConfig.class)
@WithMockUser(roles = "ADMIN")
class KardexControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    KardexService kardexService;

    @MockitoBean
    ProductoService productoService;

    @MockitoBean
    ReporteExcelService reporteExcelService;

    @MockitoBean
    ReporteSunatService reporteSunatService;

    @MockitoBean
    EmpresaProperties empresa;

    private static Kardex kardexDe(String nombreProducto) {
        Producto p = new Producto(nombreProducto, null, new BigDecimal("10.0"), 5, new Categoria("Bebidas", null));
        p.setId(3L);
        return new Kardex(p, "Bebidas", null, null, 0, 0, null, List.of());
    }

    @Test
    void sinProductoSoloMuestraElSelector() throws Exception {
        mvc.perform(get("/kardex"))
                .andExpect(status().isOk())
                .andExpect(view().name("kardex/kardex"))
                .andExpect(model().attributeExists("productos"))
                .andExpect(model().attributeDoesNotExist("kardex"));
        verify(kardexService, never()).generar(any(), any(), any());
    }

    @Test
    void pasaElProductoYLasFechasAlServicio() throws Exception {
        when(kardexService.generar(3L, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)))
                .thenReturn(kardexDe("Agua"));

        mvc.perform(get("/kardex").param("productoId", "3").param("desde", "2026-03-01").param("hasta", "2026-03-31"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("kardex"))
                .andExpect(content().string(containsString("Agua")));
    }

    @Test
    void errorDeNegocioSeMuestraEnLaPagina() throws Exception {
        when(kardexService.generar(eq(99L), any(), any()))
                .thenThrow(new NegocioException("El producto solicitado no existe"));

        mvc.perform(get("/kardex").param("productoId", "99"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("error", "El producto solicitado no existe"))
                .andExpect(model().attributeDoesNotExist("kardex"));
    }

    @Test
    void excelDescargaUnArchivoConNombreLimpio() throws Exception {
        Kardex kardex = kardexDe("Café Altomayo 250g");
        when(kardexService.generar(3L, null, null)).thenReturn(kardex);
        when(reporteExcelService.generarKardex(kardex)).thenReturn(new byte[]{1, 2, 3});
        String hoy = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);

        mvc.perform(get("/kardex/excel").param("productoId", "3"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        containsString("kardex-cafe-altomayo-250g-" + hoy + ".xlsx")))
                .andExpect(content().bytes(new byte[]{1, 2, 3}));
    }

    @Test
    void excelConErrorVuelveAlKardexConMensaje() throws Exception {
        when(kardexService.generar(eq(3L), any(), any()))
                .thenThrow(new NegocioException("La fecha \"desde\" no puede ser posterior a la fecha \"hasta\""));

        mvc.perform(get("/kardex/excel").param("productoId", "3").param("desde", "2026-05-02").param("hasta", "2026-05-01"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/kardex"))
                .andExpect(flash().attribute("error", containsString("no puede ser posterior")));
        verifyNoInteractions(reporteExcelService);
    }

    @Test
    void fechaMalEscritaEsPeticionInvalida() throws Exception {
        mvc.perform(get("/kardex").param("productoId", "3").param("desde", "01/03/2026"))
                .andExpect(status().isBadRequest());
        verify(kardexService, never()).generar(any(), any(), any());
    }
}
