package com.example.demo.model;

import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.List;

/** Motivo de un movimiento, con su código de la Tabla 12 de la SUNAT (tipo de operación). */
public enum TipoOperacion implements ConCodigo {

    COMPRA("02", "Compra nacional", true, false),
    VENTA("01", "Venta nacional", false, true),
    DEVOLUCION_CLIENTE("24", "Devolución del cliente", true, false),
    DEVOLUCION_PROVEEDOR("25", "Devolución al proveedor", false, true),
    MERMA("13", "Merma", false, true),
    DESMEDRO("14", "Desmedro", false, true),
    SALDO_INICIAL("16", "Saldo inicial", true, false),
    AJUSTE("28", "Ajuste por diferencia de inventario", true, true),
    OTROS("99", "Otros", true, true);

    private final String codigo;
    private final String nombre;
    private final boolean entrada;
    private final boolean salida;

    TipoOperacion(String codigo, String nombre, boolean entrada, boolean salida) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.entrada = entrada;
        this.salida = salida;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }

    @Override
    public String getNombre() {
        return nombre;
    }

    public boolean admite(TipoMovimiento tipo) {
        return tipo == TipoMovimiento.ENTRADA ? entrada : salida;
    }

    /** Tipos de movimiento que admite, separados por espacio (lo usa el formulario para filtrar la lista). */
    public String getTiposAdmitidos() {
        return String.join(" ", Arrays.stream(TipoMovimiento.values()).filter(this::admite).map(Enum::name).toList());
    }

    /** Operaciones que se eligen a mano; el saldo inicial lo registra el sistema al crear el producto. */
    public static List<TipoOperacion> paraFormulario() {
        return Arrays.stream(values()).filter(o -> o != SALDO_INICIAL).toList();
    }

    @Converter(autoApply = true)
    public static class EnBase extends Conversor<TipoOperacion> {
        public EnBase() {
            super(TipoOperacion.class);
        }
    }
}
