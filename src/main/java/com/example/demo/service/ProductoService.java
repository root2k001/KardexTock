package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProductoService {

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private MovimientoRepository movimientoRepository;

    @Autowired
    private CategoriaService categoriaService;

    @Autowired
    private MovimientoService movimientoService;

    public List<Producto> listarTodos() {
        return productoRepository.findAll();
    }

    /**
     * Crea o actualiza un producto.
     * - Al crear: el stock indicado se registra como un movimiento de ENTRADA
     *   ("Stock inicial"), para que el kardex cuadre desde el primer día.
     * - Al editar: el stock NO se modifica; solo cambia mediante movimientos.
     */
    @Transactional
    public Producto guardar(Producto datos) {
        return datos.getId() == null ? crear(datos) : actualizar(datos);
    }

    private Producto crear(Producto producto) {
        int stockInicial = producto.getStock() == null ? 0 : producto.getStock();
        producto.setCategoria(categoriaService.buscarPorId(producto.getCategoria().getId()));
        producto.setStock(0);
        Producto guardado = productoRepository.save(producto);

        if (stockInicial > 0) {
            movimientoService.registrarMovimiento(
                    new Movimiento(guardado, TipoMovimiento.ENTRADA, stockInicial, "Stock inicial"));
        }
        return guardado;
    }

    private Producto actualizar(Producto datos) {
        Producto existente = buscarPorId(datos.getId());
        existente.setNombre(datos.getNombre());
        existente.setDescripcion(datos.getDescripcion());
        existente.setPrecio(datos.getPrecio());
        existente.setCategoria(categoriaService.buscarPorId(datos.getCategoria().getId()));
        return existente;
    }

    public Producto buscarPorId(Long id) {
        return productoRepository.findById(id)
                .orElseThrow(() -> new NegocioException("El producto solicitado no existe"));
    }

    @Transactional
    public void eliminar(Long id) {
        Producto producto = buscarPorId(id);
        if (movimientoRepository.existsByProductoId(id)) {
            throw new NegocioException("No se puede eliminar el producto \"" + producto.getNombre()
                    + "\" porque tiene movimientos registrados en su kardex");
        }
        productoRepository.delete(producto);
    }
}
