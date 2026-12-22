package com.example.demo.repository;

import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface MovimientoRepository extends JpaRepository<Movimiento, Long>, JpaSpecificationExecutor<Movimiento> {

    List<Movimiento> findByProducto(Producto producto);

    List<Movimiento> findAllByOrderByFechaDesc();

    /** Historial de un producto en orden cronológico (base del kardex). */
    @EntityGraph(attributePaths = "proveedor")
    List<Movimiento> findByProductoIdOrderByFechaAscIdAsc(Long productoId);

    /** Historial de todos los productos, en orden cronológico (para el kardex de todo el almacén). */
    @EntityGraph(attributePaths = "proveedor")
    List<Movimiento> findAllByOrderByFechaAscIdAsc();

    /** Para exportar: trae producto, categoría y proveedor en la misma consulta. */
    @Override
    @EntityGraph(attributePaths = {"producto.categoria", "proveedor"})
    List<Movimiento> findAll(Specification<Movimiento> filtros, Sort orden);

    List<Movimiento> findTop8ByOrderByFechaDescIdDesc();

    boolean existsByProductoId(Long productoId);

    boolean existsByProveedorId(Long proveedorId);

    /** Unidades movidas de un tipo desde una fecha (p. ej. salidas de hoy). */
    @Query("SELECT COALESCE(SUM(m.cantidad), 0) FROM Movimiento m WHERE m.tipo = :tipo AND m.fecha >= :desde")
    long sumarCantidadDesde(@Param("tipo") TipoMovimiento tipo, @Param("desde") LocalDateTime desde);

    /**
     * Unidades movidas por mes y tipo con fecha en [desde, hasta).
     * Cada fila: { año, mes (1-12), tipo, unidades }. Los meses sin movimientos no aparecen.
     */
    @Query("SELECT EXTRACT(YEAR FROM m.fecha), EXTRACT(MONTH FROM m.fecha), m.tipo, SUM(m.cantidad) "
            + "FROM Movimiento m WHERE m.fecha >= :desde AND m.fecha < :hasta "
            + "GROUP BY EXTRACT(YEAR FROM m.fecha), EXTRACT(MONTH FROM m.fecha), m.tipo")
    List<Object[]> sumarPorMes(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
