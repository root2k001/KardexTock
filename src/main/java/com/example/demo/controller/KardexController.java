package com.example.demo.controller;

import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.service.KardexService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ReporteExcelService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Kardex por producto: consulta en pantalla y descarga en Excel. */
@Controller
@RequestMapping("/kardex")
public class KardexController {

    @Autowired
    private KardexService kardexService;

    @Autowired
    private ProductoService productoService;

    @Autowired
    private ReporteExcelService reporteExcelService;

    @GetMapping
    public String ver(@RequestParam(required = false) Long productoId,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                      Model model) {
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("productoId", productoId);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        if (productoId != null) {
            try {
                model.addAttribute("kardex", kardexService.generar(productoId, desde, hasta));
                model.addAttribute("filtros", UrlUtil.filtrosActuales());
            } catch (NegocioException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return "kardex/kardex";
    }

    /**
     * Devuelve el archivo .xlsx; si el producto no existe o las fechas son inválidas,
     * redirige al kardex con el mensaje de error (por eso el tipo de retorno es Object).
     */
    @GetMapping("/excel")
    public Object exportarExcel(@RequestParam Long productoId,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                RedirectAttributes redirectAttributes) {
        Kardex kardex;
        try {
            kardex = kardexService.generar(productoId, desde, hasta);
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/kardex";
        }
        byte[] excel = reporteExcelService.generarKardex(kardex);
        String nombre = "kardex-" + DescargaExcel.paraNombreArchivo(kardex.getProducto().getNombre())
                + "-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        return DescargaExcel.respuesta(excel, nombre);
    }
}
