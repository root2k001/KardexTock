package com.example.demo.dto;

import java.util.List;

/**
 * Unidades que entraron y salieron cada mes (para el gráfico del dashboard).
 * Las tres listas van en paralelo y en orden cronológico.
 *
 * @param meses    etiqueta de cada mes, p. ej. "ene 2026"
 * @param entradas unidades que ingresaron en ese mes
 * @param salidas  unidades que salieron en ese mes
 */
public record TendenciaMensual(List<String> meses, List<Long> entradas, List<Long> salidas) {
}
