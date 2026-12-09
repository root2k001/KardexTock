package com.example.demo.controller;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.service.FiltroMovimientos;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ProveedorService;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pruebas de la capa web de movimientos con los servicios simulados. */
@WebMvcTest(MovimientoController.class)
@Import(SeguridadConfig.class)
@WithMockUser(roles = "ADMIN")
class MovimientoControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    MovimientoService movimientoService;

    @MockitoBean
    ProductoService productoService;

    @MockitoBean
    ProveedorService proveedorService;

    @MockitoBean
    ReporteExcelService reporteExcelService;

    @Test
    void filtrosLleganAlServicio() throws Exception {
        when(movimientoService.buscar(any(), any())).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 15), 0));

        mvc.perform(get("/movimientos").param("productoId", "7").param("tipo", "SALIDA")
                        .param("desde", "2026-01-01").param("hasta", "2026-01-31"))
                .andExpect(status().isOk());

        ArgumentCaptor<FiltroMovimientos> filtro = ArgumentCaptor.forClass(FiltroMovimientos.class);
        verify(movimientoService).buscar(filtro.capture(), any());
        assertEquals(new FiltroMovimientos(7L, TipoMovimiento.SALIDA,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)), filtro.getValue());
    }

    @Test
    void fechasInvertidasSeIgnoranConAviso() throws Exception {
        when(movimientoService.buscar(any(), any())).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 15), 0));

        mvc.perform(get("/movimientos").param("tipo", "ENTRADA").param("desde", "2026-02-01").param("hasta", "2026-01-01"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("error", containsString("no puede ser posterior")));

        ArgumentCaptor<FiltroMovimientos> filtro = ArgumentCaptor.forClass(FiltroMovimientos.class);
        verify(movimientoService).buscar(filtro.capture(), any());
        assertEquals(TipoMovimiento.ENTRADA, filtro.getValue().tipo(), "conserva los demás filtros");
        assertNull(filtro.getValue().desde());
        assertNull(filtro.getValue().hasta());
    }

    @Test
    void stockInsuficienteVuelveAlFormularioConElMotivo() throws Exception {
        when(movimientoService.registrarMovimiento(any()))
                .thenThrow(new NegocioException("Stock insuficiente para \"Aceite\". Stock actual: 4, cantidad solicitada: 10"));

        mvc.perform(post("/movimientos/guardar").with(csrf()).param("producto.id", "1").param("tipo", "SALIDA").param("cantidad", "10"))
                .andExpect(status().isOk())
                .andExpect(view().name("movimientos/formulario"))
                .andExpect(content().string(containsString("Stock insuficiente")));
    }

    @Test
    void movimientoSinProductoNoLlegaAlServicio() throws Exception {
        mvc.perform(post("/movimientos/guardar").with(csrf()).param("producto.id", "").param("tipo", "ENTRADA").param("cantidad", "5"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("movimiento", "producto"));
        verify(movimientoService, never()).registrarMovimiento(any());
    }

    @Test
    void movimientoValidoRedirigeALaLista() throws Exception {
        mvc.perform(post("/movimientos/guardar").with(csrf()).param("producto.id", "1").param("tipo", "ENTRADA").param("cantidad", "5"))
                .andExpect(redirectedUrl("/movimientos"))
                .andExpect(flash().attribute("mensaje", "Movimiento registrado exitosamente"));
    }
}
