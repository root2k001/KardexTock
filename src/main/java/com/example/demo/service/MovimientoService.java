package com.example.demo.service;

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
public class MovimientoService {

    @Autowired
    private MovimientoRepository movimientoRepository;

    @Autowired
    private ProductoRepository productoRepository;

    public List<Movimiento> listarTodos() {
        return movimientoRepository.findAllByOrderByFechaDesc();
    }

    public List<Movimiento> buscarPorProducto(Producto producto) {
        return movimientoRepository.findByProducto(producto);
    }

    /**
     * Registra un movimiento de inventario y actualiza el stock del producto.
     * - ENTRADA: suma la cantidad al stock actual.
     * - SALIDA: resta la cantidad del stock actual.
     */
    @Transactional
    public Movimiento registrarMovimiento(Movimiento movimiento) {
        // Cargar el producto completo desde la base de datos usando el ID que viene del formulario
        Producto producto = productoRepository.findById(movimiento.getProducto().getId())
                .orElseThrow(() -> new RuntimeException("Producto no encontrado"));

        if (movimiento.getTipo() == TipoMovimiento.ENTRADA) {
            producto.setStock(producto.getStock() + movimiento.getCantidad());
        } else if (movimiento.getTipo() == TipoMovimiento.SALIDA) {
            int nuevoStock = producto.getStock() - movimiento.getCantidad();
            if (nuevoStock < 0) {
                throw new RuntimeException("Stock insuficiente. Stock actual: "
                        + producto.getStock() + ", cantidad solicitada: " + movimiento.getCantidad());
            }
            producto.setStock(nuevoStock);
        }

        // Se vuelve a setear el producto completo al movimiento
        movimiento.setProducto(producto);
        productoRepository.save(producto);
        return movimientoRepository.save(movimiento);
    }
}
