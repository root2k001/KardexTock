package com.example.demo.controller;

import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoExistencia;
import com.example.demo.model.UnidadMedida;
import com.example.demo.service.AuditoriaService;
import com.example.demo.service.CategoriaService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ReporteExcelService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;

@Controller
@RequestMapping("/productos")
public class ProductoController {

    @Autowired
    private ProductoService productoService;

    @Autowired
    private CategoriaService categoriaService;

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private ReporteExcelService reporteExcelService;

    private static final int TAMANO_PAGINA = 10;

    /** Solo los campos del formulario: el costo promedio y el valor del stock no se aceptan del navegador. */
    @InitBinder("producto")
    public void camposPermitidos(WebDataBinder binder) {
        binder.setAllowedFields("id", "codigo", "nombre", "descripcion", "precio", "stock", "stockMinimo",
                "unidadMedida", "tipoExistencia", "costoInicial", "categoria.id");
    }

    /**
     * Lista paginada con búsqueda por nombre o código, filtro por categoría y
     * opción de ver solo los productos en stock crítico.
     */
    @GetMapping
    public String listar(@RequestParam(required = false) String texto,
                         @RequestParam(required = false) Long categoriaId,
                         @RequestParam(defaultValue = "false") boolean stockCritico,
                         @RequestParam(defaultValue = "0") int page,
                         Model model) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), TAMANO_PAGINA, Sort.by("nombre"));
        Page<Producto> pagina = productoService.buscar(texto, categoriaId, stockCritico, pageable);
        if (pagina.getTotalPages() > 0 && pagina.getNumber() >= pagina.getTotalPages()) {
            // Se pidió una página que ya no existe: mostrar la última
            pagina = productoService.buscar(texto, categoriaId, stockCritico,
                    pageable.withPage(pagina.getTotalPages() - 1));
        }
        model.addAttribute("pagina", pagina);
        model.addAttribute("categorias", categoriaService.listarTodas());
        model.addAttribute("texto", texto);
        model.addAttribute("categoriaId", categoriaId);
        model.addAttribute("stockCritico", stockCritico);
        model.addAttribute("hayFiltros", texto != null || categoriaId != null || stockCritico);
        model.addAttribute("filtros", UrlUtil.filtrosActuales());
        model.addAttribute("sinCosto", productoService.listarSinCosto().size());
        return "productos/lista";
    }

    /** Descarga en Excel el inventario de los productos que cumplen los mismos filtros de la lista. */
    @GetMapping("/excel")
    public ResponseEntity<byte[]> exportarExcel(@RequestParam(required = false) String texto,
                                                @RequestParam(required = false) Long categoriaId,
                                                @RequestParam(defaultValue = "false") boolean stockCritico) {
        byte[] excel = reporteExcelService.generarInventario(texto, categoriaId, stockCritico);
        String nombre = "inventario-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".xlsx";
        return DescargaExcel.respuesta(excel, nombre);
    }

    @GetMapping("/nuevo")
    public String mostrarFormularioNuevo(Model model) {
        model.addAttribute("producto", new Producto());
        return formulario(model, null);
    }

    @PostMapping("/guardar")
    public String guardar(@Valid @ModelAttribute Producto producto, BindingResult result,
                          Model model, RedirectAttributes redirectAttributes) {
        // El <select> envía "categoria.id"; si viene vacío, Spring crea una Categoria sin id.
        if ((producto.getCategoria() == null || producto.getCategoria().getId() == null)
                && !result.hasFieldErrors("categoria")) {
            result.rejectValue("categoria", "NotNull", "Seleccione una categoría");
        }

        if (result.hasErrors()) {
            return formulario(model, producto.getId());
        }

        try {
            productoService.guardar(producto);
            redirectAttributes.addFlashAttribute("mensaje", "Producto guardado exitosamente");
            return "redirect:/productos";
        } catch (RecursoNoEncontradoException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/productos";
        } catch (NegocioException e) {
            // P. ej. código repetido: se vuelve al formulario con lo que ya se había escrito
            model.addAttribute("error", e.getMessage());
            return formulario(model, producto.getId());
        }
    }

    @GetMapping("/editar/{id}")
    public String mostrarFormularioEditar(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        Producto producto;
        try {
            producto = productoService.buscarPorId(id);
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/productos";
        }
        model.addAttribute("producto", producto);
        return formulario(model, id);
    }

    /** Productos con stock pero sin costo, para ingresarlo y empezar a valorizar su kardex. */
    @GetMapping("/costos")
    public String costos(Model model) {
        model.addAttribute("productos", productoService.listarSinCosto());
        return "productos/costos";
    }

    @PostMapping("/costos")
    public String guardarCostos(@RequestParam Map<String, String> parametros, RedirectAttributes redirectAttributes) {
        try {
            Map<Long, BigDecimal> costos = CamposPorId.leer(parametros, "costo_", BigDecimal::new, "un costo válido");
            costos.values().removeIf(Objects::isNull);
            productoService.asignarCostosIniciales(costos);
            redirectAttributes.addFlashAttribute("mensaje", "Costos guardados: " + costos.size());
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/productos/costos";
    }

    /** Historial de auditoría: quién y cuándo creó o modificó el producto. */
    @GetMapping("/{id}/historial")
    public String historial(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        try {
            model.addAttribute("producto", productoService.buscarPorId(id));
            model.addAttribute("historial", auditoriaService.historialDeProducto(id));
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/productos";
        }
        return "productos/historial";
    }

    @PostMapping("/eliminar/{id}")
    public String eliminar(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            productoService.eliminar(id);
            redirectAttributes.addFlashAttribute("mensaje", "Producto eliminado exitosamente");
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/productos";
    }

    /** @param id producto que se edita, o null si es nuevo */
    private String formulario(Model model, Long id) {
        model.addAttribute("categorias", categoriaService.listarTodas());
        model.addAttribute("unidades", UnidadMedida.values());
        model.addAttribute("existencias", TipoExistencia.values());
        model.addAttribute("titulo", id == null ? "Nuevo Producto" : "Editar Producto");
        if (id != null) {
            model.addAttribute("stockActual", stockActualDe(id));
        }
        return "productos/formulario";
    }

    private Integer stockActualDe(Long id) {
        try {
            return productoService.buscarPorId(id).getStock();
        } catch (NegocioException e) {
            return null;
        }
    }
}
