package com.example.demo.repository;

import com.example.demo.model.ConteoDetalle;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConteoDetalleRepository extends JpaRepository<ConteoDetalle, Long> {

    @EntityGraph(attributePaths = "producto.categoria")
    List<ConteoDetalle> findByConteoIdOrderByProductoNombreAsc(Long conteoId);

    boolean existsByProductoId(Long productoId);
}
