package com.example.demo.controller;

import com.example.demo.model.Movimiento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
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

    @GetMapping("/nuevo")
    public String mostrarFormularioNuevo(Model model) {
        model.addAttribute("movimiento", new Movimiento());
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("tipos", TipoMovimiento.values());
        model.addAttribute("titulo", "Registrar Movimiento");
        return "movimientos/formulario";
    }

    @PostMapping("/guardar")
    public String guardar(@ModelAttribute Movimiento movimiento, RedirectAttributes redirectAttributes) {
        try {
            movimientoService.registrarMovimiento(movimiento);
            redirectAttributes.addFlashAttribute("mensaje", "Movimiento registrado exitosamente");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/movimientos";
    }
}
