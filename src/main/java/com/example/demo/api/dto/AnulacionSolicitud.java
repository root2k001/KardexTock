package com.example.demo.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motivo por el que se anula un movimiento. */
public record AnulacionSolicitud(
        @NotBlank(message = "El motivo es obligatorio")
        @Size(max = 400, message = "El motivo no puede superar los 400 caracteres")
        String motivo) {
}
