package com.example.demo;

import com.example.demo.dto.TendenciaMensual;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.service.DashboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Gráfico del dashboard: unidades que entraron y salieron por mes. */
@SpringBootTest
class TendenciaMensualTest {

    @Autowired WebApplicationContext ctx;
    @Autowired DashboardService dashboardService;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    Producto producto;

    @BeforeEach
    void setup() {
        movimientos.deleteAll();
        productos.deleteAll();
        categorias.deleteAll();
        producto = productos.save(new Producto("Arroz", null, new BigDecimal("4.0"), 0, categorias.save(new Categoria("Abarrotes", null))));
    }

    private void mov(TipoMovimiento tipo, int cantidad, LocalDateTime fecha) {
        Movimiento m = new Movimiento(producto, tipo, cantidad, null);
        m.setFecha(fecha);
        movimientos.save(m);
    }

    @Test
    void sumaLasUnidadesPorMesYRellenaLosMesesSinMovimientos() {
        mov(TipoMovimiento.ENTRADA, 99, LocalDateTime.of(2025, 12, 31, 23, 59, 59)); // antes del período
        mov(TipoMovimiento.ENTRADA, 10, LocalDateTime.of(2026, 1, 1, 0, 0));         // primer instante
        mov(TipoMovimiento.ENTRADA, 5, LocalDateTime.of(2026, 3, 10, 9, 0));
        mov(TipoMovimiento.ENTRADA, 2, LocalDateTime.of(2026, 3, 25, 9, 0));
        mov(TipoMovimiento.SALIDA, 4, LocalDateTime.of(2026, 3, 12, 9, 0));
        mov(TipoMovimiento.SALIDA, 2, LocalDateTime.of(2026, 6, 30, 23, 59, 59));    // último instante
        mov(TipoMovimiento.SALIDA, 77, LocalDateTime.of(2026, 7, 1, 0, 0));          // después del período

        TendenciaMensual t = dashboardService.tendenciaMensual(YearMonth.of(2026, 6), 6);

        assertEquals(List.of("ene 2026", "feb 2026", "mar 2026", "abr 2026", "may 2026", "jun 2026"), t.meses());
        assertEquals(List.of(10L, 0L, 7L, 0L, 0L, 0L), t.entradas());
        assertEquals(List.of(0L, 0L, 4L, 0L, 0L, 2L), t.salidas());
    }

    @Test
    void periodoQueCruzaElCambioDeAnio() {
        mov(TipoMovimiento.SALIDA, 3, LocalDateTime.of(2025, 11, 5, 9, 0));
        mov(TipoMovimiento.ENTRADA, 8, LocalDateTime.of(2026, 2, 5, 9, 0));

        TendenciaMensual t = dashboardService.tendenciaMensual(YearMonth.of(2026, 2), 4);

        assertEquals(List.of("nov 2025", "dic 2025", "ene 2026", "feb 2026"), t.meses());
        assertEquals(List.of(0L, 0L, 0L, 8L), t.entradas());
        assertEquals(List.of(3L, 0L, 0L, 0L), t.salidas());
    }

    @Test
    void sinMovimientosTodoEnCero() {
        TendenciaMensual t = dashboardService.tendenciaMensual(YearMonth.of(2026, 6), 3);
        assertEquals(List.of(0L, 0L, 0L), t.entradas());
        assertEquals(List.of(0L, 0L, 0L), t.salidas());
    }

    @Test
    void dashboardMuestraElGraficoYSuTabla() throws Exception {
        mov(TipoMovimiento.ENTRADA, 12, LocalDateTime.now());
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();

        mvc.perform(get("/").with(user("operador").roles("OPERADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"graficoTendencia\"")))
                .andExpect(content().string(containsString("Entradas y salidas por mes")))
                // vista de tabla con los mismos datos (accesible sin el gráfico)
                .andExpect(content().string(containsString("<td class=\"text-end\">12</td>")));
    }
}
