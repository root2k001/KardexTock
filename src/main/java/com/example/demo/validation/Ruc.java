package com.example.demo.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida un RUC peruano: 11 dígitos, prefijo válido (10, 15, 16, 17 o 20)
 * y dígito verificador correcto (algoritmo módulo 11 de SUNAT).
 * Un valor null se considera válido: para exigirlo se combina con @NotBlank.
 */
@Documented
@Constraint(validatedBy = RucValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface Ruc {

    String message() default "RUC inválido: debe tener 11 dígitos, empezar en 10, 15, 16, 17 o 20 y tener un dígito verificador correcto";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
