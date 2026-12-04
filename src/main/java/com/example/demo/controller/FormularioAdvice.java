package com.example.demo.controller;

import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

/**
 * Configuración común a todos los formularios: recorta los espacios de los
 * textos y convierte los campos vacíos en null (así @NotBlank detecta "   "
 * y las descripciones vacías se guardan como "sin descripción").
 */
@ControllerAdvice
public class FormularioAdvice {

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }
}
