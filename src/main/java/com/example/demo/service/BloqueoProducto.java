package com.example.demo.service;

import com.example.demo.model.Producto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Bloquea la fila de un producto (SELECT ... FOR UPDATE) hasta que termina la transacción. Así dos
 * movimientos simultáneos del mismo producto se atienden uno después del otro y el stock no se pisa.
 */
@Component
public class BloqueoProducto {

    private final EntityManager em;

    public BloqueoProducto(EntityManager em) {
        this.em = em;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Producto> bloquear(Long productoId) {
        Producto producto = em.find(Producto.class, productoId);
        if (producto == null) {
            return Optional.empty();
        }
        em.flush(); // refresh descartaría los cambios pendientes
        // El producto podía estar ya en memoria con un stock viejo: se vuelve a leer con el bloqueo tomado
        em.refresh(producto, LockModeType.PESSIMISTIC_WRITE);
        return Optional.of(producto);
    }
}
