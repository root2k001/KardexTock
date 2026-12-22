package com.example.demo.controller;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Conteo;
import com.example.demo.model.ConteoDetalle;
import com.example.demo.service.CategoriaService;
import com.example.demo.service.ConteoService;
import com.example.demo.service.ReporteExcelService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Conteo físico del almacén. Cualquier usuario anota cantidades; abrir, aprobar y cancelar es de ADMIN
 * (ver SeguridadConfig). El stock del sistema solo se le muestra al ADMIN, para no influir en quien cuenta.
 */
@Controller
@RequestMapping("/conteos")
public class ConteoController {

    private final ConteoService conteoService;
    private final CategoriaService categoriaService;
    private final ReporteExcelService reporteExcelService;

    public ConteoController(ConteoService conteoService, CategoriaService categoriaService,
                            ReporteExcelService reporteExcelService) {
        this.conteoService = conteoService;
        this.categoriaService = categoriaService;
        this.reporteExcelService = reporteExcelService;
    }

    @GetMapping
    public String listar(Model model) {
        List<Conteo> conteos = conteoService.listar();
        model.addAttribute("conteos", conteos);
        model.addAttribute("hayAbierto", conteos.stream().anyMatch(Conteo::isAbierto));
        model.addAttribute("categorias", categoriaService.listarTodas());
        return "conteos/lista";
    }

    @PostMapping("/abrir")
    public String abrir(@RequestParam(required = false) Long categoriaId, RedirectAttributes redirectAttributes) {
        try {
            return "redirect:/conteos/" + conteoService.abrir(categoriaId).getId();
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/conteos";
        }
    }

    @GetMapping("/{id}")
    public String ver(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        try {
            model.addAttribute("conteo", conteoService.buscarPorId(id));
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/conteos";
        }
        List<ConteoDetalle> detalles = conteoService.detallesDe(id);
        model.addAttribute("detalles", detalles);
        model.addAttribute("contados", detalles.stream().filter(d -> d.getCantidadContada() != null).count());
        model.addAttribute("conDiferencia", detalles.stream()
                .filter(d -> d.getDiferencia() != null && d.getDiferencia() != 0).count());
        model.addAttribute("huboCambios", detalles.stream()
                .anyMatch(d -> d.getCantidadContada() != null && d.isStockCambio()));
        return "conteos/detalle";
    }

    @GetMapping("/{id}/excel")
    public Object hojaDeConteo(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            byte[] excel = reporteExcelService.generarHojaDeConteo(conteoService.buscarPorId(id), conteoService.detallesDe(id));
            return DescargaExcel.respuesta(excel, "hoja-de-conteo-" + id + ".xlsx");
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/conteos";
        }
    }

    @PostMapping("/{id}/cantidades")
    public String guardarCantidades(@PathVariable Long id, @RequestParam Map<String, String> parametros,
                                    RedirectAttributes redirectAttributes) {
        return ejecutar(id, redirectAttributes, () -> {
            conteoService.guardarCantidades(id,
                    CamposPorId.leer(parametros, "cantidad_", Integer::valueOf, "una cantidad entera válida"));
            return "Cantidades guardadas";
        });
    }

    @PostMapping("/{id}/aprobar")
    public String aprobar(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean aceptarCambios,
                          RedirectAttributes redirectAttributes) {
        return ejecutar(id, redirectAttributes, () -> {
            int ajustes = conteoService.aprobar(id, aceptarCambios);
            return "Conteo aprobado. Ajustes registrados en el kardex: " + ajustes;
        });
    }

    @PostMapping("/{id}/cancelar")
    public String cancelar(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        return ejecutar(id, redirectAttributes, () -> {
            conteoService.cancelar(id);
            return "Conteo cancelado. El stock no cambió";
        });
    }

    /** Ejecuta la acción y vuelve al conteo con su mensaje, o con el motivo del rechazo. */
    private static String ejecutar(Long id, RedirectAttributes redirectAttributes, Supplier<String> accion) {
        try {
            redirectAttributes.addFlashAttribute("mensaje", accion.get());
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/conteos/" + id;
    }
}
