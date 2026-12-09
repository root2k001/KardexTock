package com.example.demo.controller;

import com.example.demo.dto.ResultadoImportacion;
import com.example.demo.dto.TipoImportacion;
import com.example.demo.exception.NegocioException;
import com.example.demo.service.ImportacionService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;

/**
 * Importación masiva de productos y proveedores (solo ADMIN, ver SeguridadConfig).
 * /importar/{productos|proveedores}: formulario, plantilla, subida y filas rechazadas.
 */
@Controller
@RequestMapping("/importar")
public class ImportacionController {

    /** Tamaño máximo del archivo subido. */
    static final long MAX_BYTES = 5L * 1024 * 1024;

    /** Última importación con filas rechazadas, para descargarlas desde la pantalla de resultado. */
    static final String ULTIMO_RESULTADO = "importacion.ultimoResultado";

    @Autowired
    private ImportacionService importacionService;

    @GetMapping("/{ruta}")
    public String formulario(@PathVariable String ruta, Model model) {
        model.addAttribute("tipo", tipo(ruta));
        model.addAttribute("maxFilas", ImportacionService.MAX_FILAS);
        return "importacion/importar";
    }

    @GetMapping("/{ruta}/plantilla")
    public ResponseEntity<byte[]> plantilla(@PathVariable String ruta) {
        TipoImportacion tipo = tipo(ruta);
        return DescargaExcel.respuesta(importacionService.plantilla(tipo), "plantilla-" + tipo.getRuta() + ".xlsx");
    }

    @PostMapping("/{ruta}")
    public String importar(@PathVariable String ruta,
                           @RequestParam(value = "archivo", required = false) MultipartFile archivo,
                           HttpSession sesion, RedirectAttributes redirectAttributes) {
        TipoImportacion tipo = tipo(ruta);
        String destino = "redirect:/importar/" + tipo.getRuta();
        if (archivo == null || archivo.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Seleccione un archivo .xlsx o .csv para importar");
            return destino;
        }
        if (archivo.getSize() > MAX_BYTES) {
            redirectAttributes.addFlashAttribute("error", String.format(Locale.ROOT,
                    "El archivo pesa %.1f MB y el máximo es 5 MB. Divídalo en varios archivos",
                    archivo.getSize() / (1024.0 * 1024.0)));
            return destino;
        }
        try {
            ResultadoImportacion resultado =
                    importacionService.importar(tipo, archivo.getOriginalFilename(), archivo.getBytes());
            redirectAttributes.addFlashAttribute("resultado", resultado);
            if (resultado.hayRechazadas()) {
                sesion.setAttribute(ULTIMO_RESULTADO, resultado);
            } else {
                sesion.removeAttribute(ULTIMO_RESULTADO);
            }
        } catch (NegocioException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        } catch (IOException e) {
            redirectAttributes.addFlashAttribute("error", "No se pudo leer el archivo subido. Intente de nuevo");
        }
        return destino;
    }

    /** Excel con las filas rechazadas de la última importación (con el motivo), para corregirlas y volver a subirlas. */
    @GetMapping("/{ruta}/rechazadas")
    public ResponseEntity<byte[]> rechazadas(@PathVariable String ruta, HttpSession sesion) {
        TipoImportacion tipo = tipo(ruta);
        if (!(sesion.getAttribute(ULTIMO_RESULTADO) instanceof ResultadoImportacion resultado)
                || resultado.tipo() != tipo) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create("/importar/" + tipo.getRuta() + "?expirado")).build();
        }
        return DescargaExcel.respuesta(importacionService.reporteRechazadas(resultado),
                "rechazadas-" + tipo.getRuta() + ".xlsx");
    }

    private static TipoImportacion tipo(String ruta) {
        return TipoImportacion.deRuta(ruta).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
