package com.example.demo.api;

import com.example.demo.api.dto.KardexApi;
import com.example.demo.api.dto.PaginaApi;
import com.example.demo.api.dto.ProductoApi;
import com.example.demo.api.dto.ProductoSolicitud;
import com.example.demo.model.Producto;
import com.example.demo.service.KardexService;
import com.example.demo.service.ProductoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/productos")
@Tag(name = "Productos", description = "Consulta, alta y edición de productos; kardex por producto")
public class ProductoApiController {

    private final ProductoService productoService;
    private final KardexService kardexService;

    public ProductoApiController(ProductoService productoService, KardexService kardexService) {
        this.productoService = productoService;
        this.kardexService = kardexService;
    }

    @GetMapping
    @Operation(summary = "Lista paginada de productos, ordenada por nombre")
    public PaginaApi<ProductoApi> listar(
            @Parameter(description = "Texto contenido en el nombre o el código") @RequestParam(required = false) String texto,
            @RequestParam(required = false) Long categoriaId,
            @Parameter(description = "Solo productos con stock <= stock mínimo")
            @RequestParam(defaultValue = "false") boolean stockCritico,
            @Parameter(description = "Número de página, desde 0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Elementos por página (máximo 100)") @RequestParam(defaultValue = "20") int tamano) {
        return PaginaApi.de(productoService.buscar(texto, categoriaId, stockCritico,
                ApiPaginas.de(pagina, tamano, Sort.by("nombre"))), ProductoApi::de);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Un producto por su id")
    public ProductoApi obtener(@PathVariable Long id) {
        return ProductoApi.de(productoService.buscarPorId(id));
    }

    @GetMapping("/{id}/kardex")
    @Operation(summary = "Kardex del producto (fechas opcionales, ambas inclusive)")
    public KardexApi kardex(@PathVariable Long id,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return KardexApi.de(kardexService.generar(id, desde, hasta));
    }

    @PostMapping
    @Operation(summary = "Crea un producto (solo ADMIN). El stock inicial se registra como ENTRADA")
    public ResponseEntity<ProductoApi> crear(@Valid @RequestBody ProductoSolicitud solicitud) {
        Producto guardado = productoService.guardar(solicitud.comoProducto(null));
        Producto creado = productoService.buscarPorId(guardado.getId());
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(creado.getId()).toUri();
        return ResponseEntity.created(ubicacion).body(ProductoApi.de(creado));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualiza un producto (solo ADMIN). El stock no cambia: se ignora stockInicial")
    public ProductoApi actualizar(@PathVariable Long id, @Valid @RequestBody ProductoSolicitud solicitud) {
        productoService.guardar(solicitud.comoProducto(id));
        return ProductoApi.de(productoService.buscarPorId(id));
    }
}
