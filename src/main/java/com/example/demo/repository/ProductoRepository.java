package com.example.demo.repository;

import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.history.RevisionRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductoRepository extends JpaRepository<Producto, Long>, JpaSpecificationExecutor<Producto>,
        RevisionRepository<Producto, Long, Long> {

    List<Producto> findByCategoria(Categoria categoria);

    List<Producto> findAllByOrderByNombreAsc();

    boolean existsByCategoriaId(Long categoriaId);

    /** Productos en stock crítico (stock <= stock mínimo), los más urgentes primero. */
    @Query("SELECT p FROM Producto p WHERE p.stock <= p.stockMinimo ORDER BY p.stock ASC, p.nombre ASC")
    List<Producto> findEnStockCritico();

    @Query("SELECT COALESCE(SUM(p.stock), 0) FROM Producto p")
    long sumarUnidades();

    /** Valor del inventario a precio de venta (stock x precio). */
    @Query("SELECT COALESCE(SUM(p.stock * p.precio), 0.0) FROM Producto p")
    double calcularValorInventario();
}
