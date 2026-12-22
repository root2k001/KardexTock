package com.example.demo.repository;

import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.history.RevisionRepository;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductoRepository extends JpaRepository<Producto, Long>, JpaSpecificationExecutor<Producto>,
        RevisionRepository<Producto, Long, Long> {

    List<Producto> findByCategoria(Categoria categoria);

    List<Producto> findAllByOrderByNombreAsc();

    /** Para exportar: trae la categoría en la misma consulta. */
    @Override
    @EntityGraph(attributePaths = "categoria")
    List<Producto> findAll(Specification<Producto> filtros, Sort orden);

    boolean existsByCodigo(String codigo);

    Optional<Producto> findByCodigo(String codigo);

    /** Productos con unidades en stock cuyo costo no se conoce. */
    @EntityGraph(attributePaths = "categoria")
    @Query("SELECT p FROM Producto p WHERE p.stock > 0 AND p.valorStock IS NULL ORDER BY p.nombre")
    List<Producto> findSinCosto();

    @Query("SELECT COUNT(p) FROM Producto p WHERE p.stock > 0 AND p.valorStock IS NULL")
    long contarSinCosto();

    boolean existsByCategoriaId(Long categoriaId);

    /** Productos en stock crítico (stock <= stock mínimo), los más urgentes primero. */
    @Query("SELECT p FROM Producto p WHERE p.stock <= p.stockMinimo ORDER BY p.stock ASC, p.nombre ASC")
    List<Producto> findEnStockCritico();

    @Query("SELECT COALESCE(SUM(p.stock), 0) FROM Producto p")
    long sumarUnidades();

    /** Valor del inventario a precio de venta (stock x precio). */
    @Query("SELECT COALESCE(SUM(p.stock * p.precio), 0) FROM Producto p")
    BigDecimal calcularValorInventario();

    /** Valor del inventario al costo (los productos sin costo no suman). */
    @Query("SELECT COALESCE(SUM(p.valorStock), 0) FROM Producto p")
    BigDecimal calcularValorAlCosto();
}
