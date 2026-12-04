package com.example.demo.repository;

import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MovimientoRepository extends JpaRepository<Movimiento, Long> {
    List<Movimiento> findByProducto(Producto producto);
    List<Movimiento> findAllByOrderByFechaDesc();

    boolean existsByProductoId(Long productoId);
}
