package com.example.demo.api.dto;

import com.example.demo.dto.ResumenDashboard;
import com.example.demo.model.Categoria;
import com.example.demo.model.Proveedor;

import java.math.BigDecimal;
import java.util.List;

/** Respuestas sencillas de la API: categorías, proveedores y el resumen del dashboard. */
public final class CatalogoApi {

    private CatalogoApi() {
    }

    public record CategoriaApi(Long id, String nombre, String descripcion) {
        public static CategoriaApi de(Categoria c) {
            return new CategoriaApi(c.getId(), c.getNombre(), c.getDescripcion());
        }
    }

    public record ProveedorApi(Long id, String ruc, String razonSocial, String telefono, String email, String direccion) {
        public static ProveedorApi de(Proveedor p) {
            return new ProveedorApi(p.getId(), p.getRuc(), p.getRazonSocial(), p.getTelefono(), p.getEmail(),
                    p.getDireccion());
        }
    }

    public record ResumenApi(long totalProductos, long totalCategorias, long totalProveedores,
                             long unidadesEnStock, BigDecimal valorInventario,
                             BigDecimal valorAlCosto, long productosSinCosto, long entradasHoy, long salidasHoy,
                             List<ProductoApi> productosStockCritico) {
        public static ResumenApi de(ResumenDashboard r) {
            return new ResumenApi(r.getTotalProductos(), r.getTotalCategorias(), r.getTotalProveedores(),
                    r.getUnidadesEnStock(), r.getValorInventario(), r.getValorAlCosto(),
                    r.getProductosSinCosto(), r.getEntradasHoy(), r.getSalidasHoy(),
                    r.getProductosStockCritico().stream().map(ProductoApi::de).toList());
        }
    }
}
