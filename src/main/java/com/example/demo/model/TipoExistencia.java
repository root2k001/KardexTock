package com.example.demo.model;

import jakarta.persistence.Converter;

/** Clase de existencia de un producto, con su código de la Tabla 5 de la SUNAT. */
public enum TipoExistencia implements ConCodigo {

    MERCADERIAS("01", "Mercaderías"),
    PRODUCTOS_TERMINADOS("02", "Productos terminados"),
    MATERIAS_PRIMAS("03", "Materias primas"),
    ENVASES("04", "Envases"),
    MATERIALES_AUXILIARES("05", "Materiales auxiliares"),
    SUMINISTROS("06", "Suministros"),
    REPUESTOS("07", "Repuestos"),
    EMBALAJES("08", "Embalajes"),
    SUBPRODUCTOS("09", "Subproductos"),
    DESECHOS("10", "Desechos y desperdicios"),
    OTROS("99", "Otros");

    private final String codigo;
    private final String nombre;

    TipoExistencia(String codigo, String nombre) {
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
    public static class EnBase extends Conversor<TipoExistencia> {
        public EnBase() {
            super(TipoExistencia.class);
        }
    }
}
