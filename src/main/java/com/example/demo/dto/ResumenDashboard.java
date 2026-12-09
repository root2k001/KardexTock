package com.example.demo.dto;

import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;

import java.util.List;

/** Indicadores y alertas que se muestran en la pantalla de inicio. */
public class ResumenDashboard {

    private final long totalProductos;
    private final long totalCategorias;
    private final long totalProveedores;
    private final long unidadesEnStock;
    private final double valorInventario;
    private final long entradasHoy;
    private final long salidasHoy;
    private final List<Producto> productosStockCritico;
    private final List<Movimiento> ultimosMovimientos;

    public ResumenDashboard(long totalProductos, long totalCategorias, long totalProveedores,
                            long unidadesEnStock, double valorInventario, long entradasHoy, long salidasHoy,
                            List<Producto> productosStockCritico, List<Movimiento> ultimosMovimientos) {
        this.totalProductos = totalProductos;
        this.totalCategorias = totalCategorias;
        this.totalProveedores = totalProveedores;
        this.unidadesEnStock = unidadesEnStock;
        this.valorInventario = valorInventario;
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
    public double getValorInventario() {
        return valorInventario;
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
