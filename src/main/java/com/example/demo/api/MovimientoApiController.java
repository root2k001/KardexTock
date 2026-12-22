package com.example.demo.api;

import com.example.demo.api.dto.AnulacionSolicitud;
import com.example.demo.api.dto.MovimientoApi;
import com.example.demo.api.dto.MovimientoSolicitud;
import com.example.demo.api.dto.PaginaApi;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.service.FiltroMovimientos;
import com.example.demo.service.MovimientoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/movimientos")
@Tag(name = "Movimientos", description = "Entradas y salidas de inventario")
public class MovimientoApiController {

    private final MovimientoService movimientoService;

    public MovimientoApiController(MovimientoService movimientoService) {
        this.movimientoService = movimientoService;
    }

    @GetMapping
    @Operation(summary = "Lista paginada de movimientos, los más recientes primero")
    public PaginaApi<MovimientoApi> listar(
            @RequestParam(required = false) Long productoId,
            @RequestParam(required = false) TipoMovimiento tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @Parameter(description = "Número de página, desde 0") @RequestParam(defaultValue = "0") int pagina,
            @Parameter(description = "Elementos por página (máximo 100)") @RequestParam(defaultValue = "20") int tamano) {
        FiltroMovimientos filtro = new FiltroMovimientos(productoId, tipo, desde, hasta);
        if (filtro.fechasInvalidas()) {
            throw new NegocioException("La fecha \"desde\" no puede ser posterior a la fecha \"hasta\"");
        }
        return PaginaApi.de(movimientoService.buscar(filtro,
                ApiPaginas.de(pagina, tamano, MovimientoService.RECIENTES_PRIMERO)), MovimientoApi::de);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Un movimiento por su id")
    public MovimientoApi obtener(@PathVariable Long id) {
        return MovimientoApi.de(movimientoService.buscarPorId(id));
    }

    @PostMapping
    @Operation(summary = "Registra una entrada o salida y actualiza el stock (ADMIN u OPERADOR)")
    public ResponseEntity<MovimientoApi> registrar(@Valid @RequestBody MovimientoSolicitud solicitud) {
        Movimiento registrado = movimientoService.registrarMovimiento(solicitud.comoMovimiento());
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(registrado.getId()).toUri();
        return ResponseEntity.created(ubicacion).body(MovimientoApi.de(registrado));
    }

    @PostMapping("/{id}/anulacion")
    @Operation(summary = "Anula un movimiento registrando otro inverso al mismo costo (solo ADMIN)")
    public ResponseEntity<MovimientoApi> anular(@PathVariable Long id, @Valid @RequestBody AnulacionSolicitud solicitud) {
        Movimiento anulacion = movimientoService.anular(id, solicitud.motivo());
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/movimientos/{id}")
                .buildAndExpand(anulacion.getId()).toUri();
        return ResponseEntity.created(ubicacion).body(MovimientoApi.de(anulacion));
    }
}
