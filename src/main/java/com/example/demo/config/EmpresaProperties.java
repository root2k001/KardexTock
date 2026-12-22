package com.example.demo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Datos de la empresa que encabezan los reportes. Son opcionales: lo que falte no se muestra. */
@Component
public class EmpresaProperties {

    private final String razonSocial;
    private final String ruc;
    private final String direccion;

    public EmpresaProperties(@Value("${kardextock.empresa.razon-social:}") String razonSocial,
                             @Value("${kardextock.empresa.ruc:}") String ruc,
                             @Value("${kardextock.empresa.direccion:}") String direccion) {
        this.razonSocial = razonSocial.trim();
        this.ruc = ruc.trim();
        this.direccion = direccion.trim();
    }

    /** Razón social, o "KardexTock" si no se configuró. */
    public String getNombre() {
        return razonSocial.isEmpty() ? "KardexTock" : razonSocial;
    }

    public String getRuc() {
        return ruc;
    }

    public String getDireccion() {
        return direccion;
    }

    /** true si están los datos que exigen los formatos de la SUNAT. */
    public boolean isCompleta() {
        return !razonSocial.isEmpty() && !ruc.isEmpty();
    }

    /** "RUC 20... · Dirección" con los datos que haya, o cadena vacía. */
    public String getDetalle() {
        List<String> partes = new ArrayList<>();
        if (!ruc.isEmpty()) {
            partes.add("RUC " + ruc);
        }
        if (!direccion.isEmpty()) {
            partes.add(direccion);
        }
        return String.join(" · ", partes);
    }
}
