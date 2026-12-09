package com.example.demo.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RucValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "20131312955", // RUC de SUNAT
            "20123456786", // dígito verificador 6
            "10467793549", // persona natural (prefijo 10)
    })
    void aceptaRucsValidos(String ruc) {
        assertTrue(RucValidator.esRucValido(ruc), ruc);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "20123456789", // dígito verificador incorrecto
            "30123456786", // prefijo inexistente
            "2012345678",  // 10 dígitos
            "201234567860", // 12 dígitos
            "2012345678A", // contiene letras
            "",
    })
    void rechazaRucsInvalidos(String ruc) {
        assertFalse(RucValidator.esRucValido(ruc), ruc);
    }

    @Test
    void nullEsValidoParaQueLoControleNotBlank() {
        assertTrue(new RucValidator().isValid(null, null));
    }
}
