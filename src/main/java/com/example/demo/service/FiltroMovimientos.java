package com.example.demo.service;

import com.example.demo.model.Movimiento;
import com.example.demo.model.TipoMovimiento;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Filtros opcionales de la lista de movimientos: producto, tipo y rango de fechas
 * (ambas fechas inclusive). Un filtro en null no se aplica.
 */
public record FiltroMovimientos(Long productoId, TipoMovimiento tipo, LocalDate desde, LocalDate hasta) {

    public static FiltroMovimientos ninguno() {
        return new FiltroMovimientos(null, null, null, null);
    }

    public boolean fechasInvalidas() {
        return desde != null && hasta != null && desde.isAfter(hasta);
    }

    public Specification<Movimiento> comoSpecification() {
        return (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (productoId != null) {
                condiciones.add(cb.equal(root.get("producto").get("id"), productoId));
            }
            if (tipo != null) {
                condiciones.add(cb.equal(root.get("tipo"), tipo));
            }
            if (desde != null) {
                condiciones.add(cb.greaterThanOrEqualTo(root.<LocalDateTime>get("fecha"), desde.atStartOfDay()));
            }
            if (hasta != null) {
                condiciones.add(cb.lessThan(root.<LocalDateTime>get("fecha"), hasta.plusDays(1).atStartOfDay()));
            }
            return cb.and(condiciones.toArray(new Predicate[0]));
        };
    }
}
