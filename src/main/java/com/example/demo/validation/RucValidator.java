package com.example.demo.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Set;

public class RucValidator implements ConstraintValidator<Ruc, String> {

    private static final Set<String> PREFIJOS_VALIDOS = Set.of("10", "15", "16", "17", "20");
    private static final int[] PESOS = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};

    @Override
    public boolean isValid(String ruc, ConstraintValidatorContext context) {
        return ruc == null || esRucValido(ruc);
    }

    /**
     * Algoritmo de SUNAT: se multiplican los 10 primeros dígitos por los pesos
     * 5,4,3,2,7,6,5,4,3,2; al resto de dividir la suma entre 11 se le resta de 11.
     * Si el resultado es 10 el dígito es 0 y si es 11 es 1.
     */
    public static boolean esRucValido(String ruc) {
        if (ruc == null || !ruc.matches("\\d{11}") || !PREFIJOS_VALIDOS.contains(ruc.substring(0, 2))) {
            return false;
        }
        int suma = 0;
        for (int i = 0; i < 10; i++) {
            suma += Character.getNumericValue(ruc.charAt(i)) * PESOS[i];
        }
        int digito = 11 - (suma % 11);
        if (digito == 10) {
            digito = 0;
        } else if (digito == 11) {
            digito = 1;
        }
        return digito == Character.getNumericValue(ruc.charAt(10));
    }
}
