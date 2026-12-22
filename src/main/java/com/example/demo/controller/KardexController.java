package com.example.demo.controller;

import com.example.demo.config.EmpresaProperties;
import com.example.demo.dto.Kardex;
import com.example.demo.exception.NegocioException;
import com.example.demo.service.KardexService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ReporteExcelService;
import com.example.demo.service.ReporteSunatService;
import com.example.demo.service.excel.LibroSunat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.YearMonth;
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

    @Autowired
    private ReporteSunatService reporteSunatService;

    @Autowired
    private EmpresaProperties empresa;

    /** Valor del parámetro "vista" que muestra también los costos. */
    private static final String VALORIZADO = "valorizado";

    @GetMapping
    public String ver(@RequestParam(required = false) Long productoId,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                      @RequestParam(required = false) String vista,
                      Model model) {
        model.addAttribute("productos", productoService.listarTodos());
        model.addAttribute("productoId", productoId);
        model.addAttribute("desde", desde);
        model.addAttribute("hasta", hasta);
        model.addAttribute("valorizado", VALORIZADO.equals(vista));
        model.addAttribute("mesActual", YearMonth.now());
        model.addAttribute("empresaCompleta", empresa.isCompleta());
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
                                @RequestParam(required = false) String vista,
                                RedirectAttributes redirectAttributes) {
        boolean valorizado = VALORIZADO.equals(vista);
        Kardex kardex;
        byte[] excel;
        try {
            kardex = kardexService.generar(productoId, desde, hasta);
            excel = valorizado ? reporteExcelService.generarKardexValorizado(kardex) : reporteExcelService.generarKardex(kardex);
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/kardex";
        }
        String nombre = (valorizado ? "kardex-valorizado-" : "kardex-") + DescargaExcel.paraNombreArchivo(kardex.getProducto().getNombre())
                + "-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        return DescargaExcel.respuesta(excel, nombre);
    }

    /**
     * Registro de inventario permanente de un mes con la estructura del formato 12.1 (unidades) o 13.1
     * (valorizado) de la SUNAT, de un producto o de todos.
     */
    @GetMapping("/sunat")
    public Object exportarSunat(@RequestParam LibroSunat.Formato formato, @RequestParam YearMonth mes,
                                @RequestParam(required = false) Long productoId, RedirectAttributes redirectAttributes) {
        try {
            byte[] excel = reporteSunatService.generar(formato, mes, productoId);
            return DescargaExcel.respuesta(excel, "formato-" + formato.getNumero() + "-" + mes + ".xlsx");
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/kardex";
        }
    }
}
