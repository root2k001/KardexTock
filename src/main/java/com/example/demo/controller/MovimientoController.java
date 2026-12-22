package com.example.demo.controller;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoDocumento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import com.example.demo.service.FiltroMovimientos;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ProveedorService;
import com.example.demo.service.ReporteExcelService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Controller
@RequestMapping("/movimientos")
public class MovimientoController {

    private static final int TAMANO_PAGINA = 15;

    @Autowired
    private MovimientoService movimientoService;

    @Autowired
    private ProductoService productoService;

    @Autowired
    private ProveedorService proveedorService;

    @Autowired
    private ReporteExcelService reporteExcelService;

    /** Solo los campos del formulario: la fecha, el usuario o los costos calculados no se aceptan del navegador. */
    @InitBinder("movimiento")
    public void camposPermitidos(WebDataBinder binder) {
        binder.setAllowedFields("producto.id", "proveedor.id", "tipo", "operacion", "cantidad", "costoUnitario",
                "docTipo", "docSerie", "docNumero", "docFecha", "observacion");
    }

    /** Lista paginada con filtros por producto, tipo y rango de fechas. */
    @GetMapping
    public String listar(@RequestParam(required = false) Long productoId,
                         @RequestParam(required = false) TipoMovimiento tipo,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                         @RequestParam(defaultValue = "0") int page,
                         Model model) {
        FiltroMovimientos filtro = new FiltroMovimientos(productoId, tipo, desde, hasta);
        if (filtro.fechasInvalidas()) {
            model.addAttribute("error", "La fecha \"desde\" no puede ser posterior a la fecha \"hasta\". Se ignoró el rango de fechas.");
            filtro = new FiltroMovimientos(productoId, tipo, null, null);
        }
        PageRequest pageable = PageRequest.of(Math.max(page, 0), TAMANO_PAGINA, MovimientoService.RECIENTES_PRIMERO);
        Page<Movimiento> pagina = movimientoService.buscar(filtro, pageable);
        if (pagina.getTotalPages() > 0 && pagina.getNumber() >= pagina.getTotalPages()) {
            // Se pidió una página que ya no existe: mostrar la última
            pagina = movimientoService.buscar(filtro, pageable.withPage(pagina.getTotalPages() - 1));
        }
        model.addAttribute("pagina", pagina);
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("tipos", TipoMovimiento.values());
        model.addAttribute("productoId", productoId);
        model.addAttribute("tipo", tipo);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        model.addAttribute("hayFiltros", productoId != null || tipo != null || desde != null || hasta != null);
        model.addAttribute("filtros", UrlUtil.filtrosActuales());
        return "movimientos/lista";
    }

    /** Descarga en Excel los movimientos que cumplen los mismos filtros de la lista. */
    @GetMapping("/excel")
    public ResponseEntity<byte[]> exportarExcel(
            @RequestParam(required = false) Long productoId,
            @RequestParam(required = false) TipoMovimiento tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        FiltroMovimientos filtro = new FiltroMovimientos(productoId, tipo, desde, hasta);
        if (filtro.fechasInvalidas()) {
            filtro = new FiltroMovimientos(productoId, tipo, null, null);
        }
        byte[] excel = reporteExcelService.generarMovimientos(filtro);
        String nombre = "movimientos-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".xlsx";
        return DescargaExcel.respuesta(excel, nombre);
    }

    /**
     * @param productoId opcional: preselecciona un producto (p. ej. desde la edición de un producto)
     * @param tipo       opcional: preselecciona el tipo (p. ej. ENTRADA para reponer stock)
     */
    @GetMapping("/nuevo")
    public String mostrarFormularioNuevo(@RequestParam(required = false) Long productoId,
                                         @RequestParam(required = false) TipoMovimiento tipo,
                                         Model model) {
        Movimiento movimiento = new Movimiento();
        if (productoId != null) {
            Producto producto = new Producto();
            producto.setId(productoId);
            movimiento.setProducto(producto);
        }
        movimiento.setTipo(tipo);
        movimiento.setOperacion(tipo == TipoMovimiento.ENTRADA ? TipoOperacion.COMPRA
                : tipo == TipoMovimiento.SALIDA ? TipoOperacion.VENTA : null);
        model.addAttribute("movimiento", movimiento);
        prepararFormulario(model);
        return "movimientos/formulario";
    }

    @PostMapping("/guardar")
    public String guardar(@Valid @ModelAttribute Movimiento movimiento, BindingResult result,
                          Model model, RedirectAttributes redirectAttributes) {
        // El <select> envía "producto.id"; si viene vacío, Spring crea un Producto sin id.
        if ((movimiento.getProducto() == null || movimiento.getProducto().getId() == null)
                && !result.hasFieldErrors("producto")) {
            result.rejectValue("producto", "NotNull", "Seleccione un producto");
        }

        if (!result.hasErrors()) {
            try {
                movimientoService.registrarMovimiento(movimiento);
                redirectAttributes.addFlashAttribute("mensaje", "Movimiento registrado exitosamente");
                return "redirect:/movimientos";
            } catch (NegocioException e) {
                // Se vuelve a mostrar el formulario con los datos ingresados y el motivo del rechazo
                model.addAttribute("error", e.getMessage());
            }
        }
        prepararFormulario(model);
        return "movimientos/formulario";
    }

    /** Anula un movimiento (solo ADMIN): registra otro inverso, no borra nada. */
    @PostMapping("/anular/{id}")
    public String anular(@PathVariable Long id, @RequestParam(required = false) String motivo,
                         RedirectAttributes redirectAttributes) {
        try {
            movimientoService.anular(id, motivo);
            redirectAttributes.addFlashAttribute("mensaje", "Movimiento #" + id + " anulado");
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/movimientos";
    }

    private void prepararFormulario(Model model) {
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("proveedores", proveedorService.listarTodos());
        model.addAttribute("tipos", TipoMovimiento.values());
        model.addAttribute("operaciones", TipoOperacion.paraFormulario());
        model.addAttribute("documentos", TipoDocumento.values());
        model.addAttribute("titulo", "Registrar Movimiento");
    }
}
