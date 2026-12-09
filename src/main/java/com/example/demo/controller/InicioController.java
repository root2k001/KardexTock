package com.example.demo.controller;

import com.example.demo.service.DashboardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.YearMonth;

/** Pantalla de inicio: dashboard con indicadores, gráfico mensual y alertas de stock crítico. */
@Controller
public class InicioController {

    /** Meses que muestra el gráfico de entradas y salidas (incluye el mes actual). */
    private static final int MESES_GRAFICO = 6;

    @Autowired
    private DashboardService dashboardService;

    @GetMapping("/")
    public String inicio(Model model) {
        model.addAttribute("resumen", dashboardService.obtenerResumen());
        model.addAttribute("tendencia", dashboardService.tendenciaMensual(YearMonth.now(), MESES_GRAFICO));
        return "inicio";
    }
}
