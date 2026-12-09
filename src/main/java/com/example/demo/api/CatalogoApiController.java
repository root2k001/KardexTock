package com.example.demo.api;

import com.example.demo.api.dto.CatalogoApi.CategoriaApi;
import com.example.demo.api.dto.CatalogoApi.ProveedorApi;
import com.example.demo.api.dto.CatalogoApi.ResumenApi;
import com.example.demo.service.CategoriaService;
import com.example.demo.service.DashboardService;
import com.example.demo.service.ProveedorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Catálogo", description = "Categorías, proveedores e indicadores del dashboard")
public class CatalogoApiController {

    private final CategoriaService categoriaService;
    private final ProveedorService proveedorService;
    private final DashboardService dashboardService;

    public CatalogoApiController(CategoriaService categoriaService, ProveedorService proveedorService,
                                 DashboardService dashboardService) {
        this.categoriaService = categoriaService;
        this.proveedorService = proveedorService;
        this.dashboardService = dashboardService;
    }

    @GetMapping("/categorias")
    @Operation(summary = "Todas las categorías")
    public List<CategoriaApi> categorias() {
        return categoriaService.listarTodas().stream().map(CategoriaApi::de).toList();
    }

    @GetMapping("/proveedores")
    @Operation(summary = "Todos los proveedores, ordenados por razón social")
    public List<ProveedorApi> proveedores() {
        return proveedorService.listarTodos().stream().map(ProveedorApi::de).toList();
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Indicadores del inventario y productos en stock crítico")
    public ResumenApi dashboard() {
        return ResumenApi.de(dashboardService.obtenerResumen());
    }
}
