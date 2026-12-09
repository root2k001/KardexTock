package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MovimientoService {

    private static final Logger log = LoggerFactory.getLogger(MovimientoService.class);

    /** Orden de las listas de movimientos: los más recientes primero. */
    public static final Sort RECIENTES_PRIMERO = Sort.by(Sort.Order.desc("fecha"), Sort.Order.desc("id"));

    @Autowired
    private MovimientoRepository movimientoRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private ProveedorRepository proveedorRepository;

    @Autowired
    private ApplicationEventPublisher eventos;

    public List<Movimiento> listarTodos() {
        return movimientoRepository.findAllByOrderByFechaDesc();
    }

    public List<Movimiento> buscarPorProducto(Producto producto) {
        return movimientoRepository.findByProducto(producto);
    }

    /** Lista paginada con filtros (el orden lo indica el Pageable). */
    public Page<Movimiento> buscar(FiltroMovimientos filtro, Pageable pageable) {
        return movimientoRepository.findAll(filtro.comoSpecification(), pageable);
    }

    /** Todos los movimientos que cumplen el filtro, más recientes primero (para exportar). */
    @Transactional(readOnly = true)
    public List<Movimiento> buscarTodos(FiltroMovimientos filtro) {
        return movimientoRepository.findAll(filtro.comoSpecification(), RECIENTES_PRIMERO);
    }

    public Movimiento buscarPorId(Long id) {
        return movimientoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El movimiento solicitado no existe"));
    }

    public List<Movimiento> listarUltimos() {
        return movimientoRepository.findTop8ByOrderByFechaDescIdDesc();
    }

    /**
     * Registra un movimiento de inventario y actualiza el stock del producto.
     * - ENTRADA: suma la cantidad al stock actual (puede indicar el proveedor).
     * - SALIDA: resta la cantidad del stock actual; nunca deja el stock en negativo.
     */
    @Transactional
    public Movimiento registrarMovimiento(Movimiento movimiento) {
        // Reglas que se comprueban aquí aunque el formulario ya las valide,
        // porque el servicio también se llama desde otras partes (p. ej. stock inicial).
        if (movimiento.getProducto() == null || movimiento.getProducto().getId() == null) {
            throw new NegocioException("Seleccione un producto");
        }
        if (movimiento.getTipo() == null) {
            throw new NegocioException("Seleccione el tipo de movimiento");
        }
        if (movimiento.getCantidad() == null || movimiento.getCantidad() <= 0) {
            throw new NegocioException("La cantidad debe ser mayor que cero");
        }

        // Cargar el producto completo desde la base de datos usando el ID que viene del formulario
        Producto producto = productoRepository.findById(movimiento.getProducto().getId())
                .orElseThrow(() -> new NegocioException("El producto seleccionado no existe"));

        int stockAnterior = producto.getStock();
        if (movimiento.getTipo() == TipoMovimiento.ENTRADA) {
            producto.setStock(stockAnterior + movimiento.getCantidad());
        } else if (movimiento.getTipo() == TipoMovimiento.SALIDA) {
            int nuevoStock = stockAnterior - movimiento.getCantidad();
            if (nuevoStock < 0) {
                log.warn("Stock insuficiente: se rechazó una salida de {} u. de \"{}\" (id {}); stock actual {}",
                        movimiento.getCantidad(), producto.getNombre(), producto.getId(), stockAnterior);
                throw new NegocioException("Stock insuficiente para \"" + producto.getNombre()
                        + "\". Stock actual: " + stockAnterior
                        + ", cantidad solicitada: " + movimiento.getCantidad());
            }
            producto.setStock(nuevoStock);
        }

        movimiento.setProveedor(resolverProveedor(movimiento));
        movimiento.setProducto(producto);
        productoRepository.save(producto);
        Movimiento guardado = movimientoRepository.save(movimiento);
        log.info("Movimiento registrado: {} de {} u. de \"{}\" (id {}), stock {} -> {}",
                movimiento.getTipo(), movimiento.getCantidad(), producto.getNombre(), producto.getId(),
                stockAnterior, producto.getStock());

        // Aviso de stock crítico solo al cruzar el umbral (no en cada salida mientras siga bajo)
        if (stockAnterior > producto.getStockMinimo() && producto.isStockBajo()) {
            eventos.publishEvent(new StockCriticoEvento(producto.getId(), producto.getNombre(),
                    producto.getStock(), producto.getStockMinimo(), guardado.getRegistradoPor()));
        }
        return guardado;
    }

    /** El proveedor solo se guarda en las entradas; en el formulario es opcional. */
    private Proveedor resolverProveedor(Movimiento movimiento) {
        Proveedor proveedor = movimiento.getProveedor();
        if (movimiento.getTipo() != TipoMovimiento.ENTRADA || proveedor == null || proveedor.getId() == null) {
            return null;
        }
        return proveedorRepository.findById(proveedor.getId())
                .orElseThrow(() -> new NegocioException("El proveedor seleccionado no existe"));
    }
}
