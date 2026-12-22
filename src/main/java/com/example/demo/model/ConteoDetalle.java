package com.example.demo.model;

import jakarta.persistence.*;

/** Un producto dentro de un conteo físico. */
@Entity
@Table(name = "conteo_detalles",
        uniqueConstraints = @UniqueConstraint(name = "uk_conteo_detalles_producto", columnNames = {"conteo_id", "producto_id"}))
public class ConteoDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conteo_id", nullable = false)
    private Conteo conteo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    /** Stock del sistema cuando se abrió el conteo. */
    @Column(name = "stock_apertura", nullable = false)
    private int stockApertura;

    /** Unidades encontradas; null si todavía no se cuenta. */
    @Column(name = "cantidad_contada")
    private Integer cantidadContada;

    /** Stock del sistema justo antes del ajuste; null mientras el conteo está abierto. */
    @Column(name = "stock_cierre")
    private Integer stockCierre;

    protected ConteoDetalle() {
    }

    ConteoDetalle(Conteo conteo, Producto producto) {
        this.conteo = conteo;
        this.producto = producto;
        this.stockApertura = producto.getStock();
    }

    /** Contado menos stock del sistema, o null si no se contó. Positivo: sobra; negativo: falta. */
    public Integer getDiferencia() {
        return cantidadContada == null ? null : cantidadContada - stockDeComparacion();
    }

    private int stockDeComparacion() {
        return stockCierre != null ? stockCierre : producto.getStock();
    }

    /** Stock del sistema con el que se compara: el actual, o el del cierre si ya se aprobó. */
    public int getStockSistema() {
        return stockDeComparacion();
    }

    /** true si el producto se movió después de abrir el conteo (conviene volver a contarlo). */
    public boolean isStockCambio() {
        return stockDeComparacion() != stockApertura;
    }

    public Long getId() {
        return id;
    }

    public Conteo getConteo() {
        return conteo;
    }

    public Producto getProducto() {
        return producto;
    }

    public int getStockApertura() {
        return stockApertura;
    }

    public Integer getCantidadContada() {
        return cantidadContada;
    }

    public void setCantidadContada(Integer cantidadContada) {
        this.cantidadContada = cantidadContada;
    }

    public Integer getStockCierre() {
        return stockCierre;
    }

    public void setStockCierre(Integer stockCierre) {
        this.stockCierre = stockCierre;
    }
}
