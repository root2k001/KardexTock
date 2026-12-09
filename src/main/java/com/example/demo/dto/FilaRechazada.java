package com.example.demo.dto;

import java.util.List;

/**
 * Fila del archivo que no se importó.
 *
 * @param fila    número de fila en el archivo (la fila 1 es el encabezado)
 * @param valores valores leídos, en el orden de las columnas de la plantilla
 * @param motivo  por qué se rechazó (si hay varios, separados por "; ")
 */
public record FilaRechazada(int fila, List<String> valores, String motivo) {
}
