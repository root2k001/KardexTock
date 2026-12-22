package com.example.demo.dto;

import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;

import java.math.BigDecimal;
import java.util.List;

/** Indicadores y alertas que se muestran en la pantalla de inicio. */
public class ResumenDashboard {

    private final long totalProductos;
    private final long totalCategorias;
    private final long totalProveedores;
    private final long unidadesEnStock;
    private final BigDecimal valorInventario;
    private final BigDecimal valorAlCosto;
    private final long productosSinCosto;
    private final long entradasHoy;
    private final long salidasHoy;
    private final List<Producto> productosStockCritico;
    private final List<Movimiento> ultimosMovimientos;

    public ResumenDashboard(long totalProductos, long totalCategorias, long totalProveedores,
                            long unidadesEnStock, BigDecimal valorInventario,
                            BigDecimal valorAlCosto, long productosSinCosto, long entradasHoy, long salidasHoy,
                            List<Producto> productosStockCritico, List<Movimiento> ultimosMovimientos) {
        this.totalProductos = totalProductos;
        this.totalCategorias = totalCategorias;
        this.totalProveedores = totalProveedores;
        this.unidadesEnStock = unidadesEnStock;
        this.valorInventario = valorInventario;
        this.valorAlCosto = valorAlCosto;
        this.productosSinCosto = productosSinCosto;
        this.entradasHoy = entradasHoy;
        this.salidasHoy = salidasHoy;
        this.productosStockCritico = productosStockCritico;
        this.ultimosMovimientos = ultimosMovimientos;
    }

    public long getTotalProductos() {
        return totalProductos;
    }

    public long getTotalCategorias() {
        return totalCategorias;
    }

    public long getTotalProveedores() {
        return totalProveedores;
    }

    public long getUnidadesEnStock() {
        return unidadesEnStock;
    }

    /** Valor del inventario a precio de venta (stock x precio). */
    public BigDecimal getValorInventario() {
        return valorInventario;
    }

    /** Valor del inventario al costo promedio; no incluye los productos sin costo. */
    public BigDecimal getValorAlCosto() {
        return valorAlCosto;
    }

    /** Productos con stock cuyo costo falta registrar. */
    public long getProductosSinCosto() {
        return productosSinCosto;
    }

    /** Unidades que ingresaron hoy. */
    public long getEntradasHoy() {
        return entradasHoy;
    }

    /** Unidades que salieron hoy. */
    public long getSalidasHoy() {
        return salidasHoy;
    }

    public List<Producto> getProductosStockCritico() {
        return productosStockCritico;
    }

    public long getTotalStockCritico() {
        return productosStockCritico.size();
    }

    public List<Movimiento> getUltimosMovimientos() {
        return ultimosMovimientos;
    }
}
