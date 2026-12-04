package com.example.demo.controller;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/movimientos")
public class MovimientoController {

    @Autowired
    private MovimientoService movimientoService;

    @Autowired
    private ProductoService productoService;

    @GetMapping
    public String listar(Model model) {
        model.addAttribute("movimientos", movimientoService.listarTodos());
        return "movimientos/lista";
    }

    /**
     * @param productoId opcional: preselecciona un producto (p. ej. desde la edición de un producto)
     */
    @GetMapping("/nuevo")
    public String mostrarFormularioNuevo(@RequestParam(required = false) Long productoId, Model model) {
        Movimiento movimiento = new Movimiento();
        if (productoId != null) {
            Producto producto = new Producto();
            producto.setId(productoId);
            movimiento.setProducto(producto);
        }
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

    private void prepararFormulario(Model model) {
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("tipos", TipoMovimiento.values());
        model.addAttribute("titulo", "Registrar Movimiento");
    }
}
