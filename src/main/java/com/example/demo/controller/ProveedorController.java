package com.example.demo.controller;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Proveedor;
import com.example.demo.service.ProveedorService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/proveedores")
public class ProveedorController {

    @Autowired
    private ProveedorService proveedorService;

    @GetMapping
    public String listar(Model model) {
        model.addAttribute("proveedores", proveedorService.listarTodos());
        return "proveedores/lista";
    }

    @GetMapping("/nuevo")
    public String mostrarFormularioNuevo(Model model) {
        model.addAttribute("proveedor", new Proveedor());
        model.addAttribute("titulo", "Nuevo Proveedor");
        return "proveedores/formulario";
    }

    @PostMapping("/guardar")
    public String guardar(@Valid @ModelAttribute Proveedor proveedor, BindingResult result,
                          Model model, RedirectAttributes redirectAttributes) {
        if (!result.hasFieldErrors("ruc") && proveedorService.rucDuplicado(proveedor)) {
            result.rejectValue("ruc", "Duplicado", "Ya existe un proveedor registrado con este RUC");
        }
        if (result.hasErrors()) {
            model.addAttribute("titulo", proveedor.getId() == null ? "Nuevo Proveedor" : "Editar Proveedor");
            return "proveedores/formulario";
        }
        try {
            proveedorService.guardar(proveedor);
            redirectAttributes.addFlashAttribute("mensaje", "Proveedor guardado exitosamente");
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/proveedores";
    }

    @GetMapping("/editar/{id}")
    public String mostrarFormularioEditar(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        try {
            model.addAttribute("proveedor", proveedorService.buscarPorId(id));
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/proveedores";
        }
        model.addAttribute("titulo", "Editar Proveedor");
        return "proveedores/formulario";
    }

    @PostMapping("/eliminar/{id}")
    public String eliminar(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            proveedorService.eliminar(id);
            redirectAttributes.addFlashAttribute("mensaje", "Proveedor eliminado exitosamente");
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/proveedores";
    }
}
