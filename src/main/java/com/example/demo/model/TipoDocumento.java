package com.example.demo.model;

import jakarta.persistence.Converter;

/** Documento que sustenta un movimiento, con su código de la Tabla 10 de la SUNAT. */
public enum TipoDocumento implements ConCodigo {

    FACTURA("01", "Factura"),
    BOLETA("03", "Boleta de venta"),
    NOTA_CREDITO("07", "Nota de crédito"),
    NOTA_DEBITO("08", "Nota de débito"),
    GUIA_REMITENTE("09", "Guía de remisión - remitente"),
    GUIA_TRANSPORTISTA("31", "Guía de remisión - transportista"),
    OTRO("00", "Otro documento");

    private final String codigo;
    private final String nombre;

    TipoDocumento(String codigo, String nombre) {
        this.codigo = codigo;
        this.nombre = nombre;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }

    @Override
    public String getNombre() {
        return nombre;
    }

    @Converter(autoApply = true)
    public static class EnBase extends Conversor<TipoDocumento> {
        public EnBase() {
            super(TipoDocumento.class);
        }
    }
}
