package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProveedorRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class MovimientoService {

    private static final Logger log = LoggerFactory.getLogger(MovimientoService.class);

    /** Orden de las listas de movimientos: los más recientes primero. */
    public static final Sort RECIENTES_PRIMERO = Sort.by(Sort.Order.desc("fecha"), Sort.Order.desc("id"));

    /** El resto de la observación lo ocupa "Anula el movimiento #...". */
    private static final int MAX_MOTIVO = 400;

    @Autowired
    private MovimientoRepository movimientoRepository;

    @Autowired
    private BloqueoProducto bloqueo;

    @Autowired
    private EntityManager em;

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
     * Registra un movimiento de inventario y actualiza el stock y el costo promedio del producto.
     * - ENTRADA: suma la cantidad al stock actual (puede indicar el proveedor y el costo unitario).
     * - SALIDA: resta la cantidad del stock actual, al costo promedio; nunca deja el stock en negativo.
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
        if (movimiento.getOperacion() == null) {
            movimiento.setOperacion(TipoOperacion.OTROS);
        }
        if (!movimiento.getOperacion().admite(movimiento.getTipo())) {
            throw new NegocioException("La operación \"" + movimiento.getOperacion().getNombre()
                    + "\" no corresponde a una " + movimiento.getTipo());
        }
        if (movimiento.getOperacion() == TipoOperacion.COMPRA && movimiento.getCostoUnitario() == null) {
            throw new NegocioException("Ingrese el costo unitario de la compra");
        }
        validarDocumento(movimiento);

        // Desde aquí, otro movimiento del mismo producto espera a que este termine
        Producto producto = bloqueo.bloquear(movimiento.getProducto().getId())
                .orElseThrow(() -> new NegocioException("El producto seleccionado no existe"));
        movimiento.setProducto(producto);
        movimiento.setProveedor(resolverProveedor(movimiento));
        return aplicar(producto, movimiento, null);
    }

    /**
     * Anula un movimiento sin borrarlo: registra otro inverso, al mismo costo, que apunta al original.
     */
    @Transactional
    public Movimiento anular(Long movimientoId, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new NegocioException("Ingrese el motivo de la anulación");
        }
        if (motivo.trim().length() > MAX_MOTIVO) {
            throw new NegocioException("El motivo no puede superar los " + MAX_MOTIVO + " caracteres");
        }
        Movimiento original = buscarPorId(movimientoId);
        Producto producto = bloqueo.bloquear(original.getProducto().getId()).orElseThrow();
        em.refresh(original); // otro usuario pudo anularlo mientras se esperaba el bloqueo
        if (original.isAnulado()) {
            throw new NegocioException("El movimiento #" + movimientoId + " ya está anulado");
        }
        if (original.isAnulacion()) {
            throw new NegocioException("El movimiento #" + movimientoId + " es una anulación y no se puede anular");
        }

        TipoMovimiento inverso = original.getTipo() == TipoMovimiento.ENTRADA ? TipoMovimiento.SALIDA : TipoMovimiento.ENTRADA;
        Movimiento anulacion = new Movimiento(producto, inverso, original.getCantidad(),
                "Anula el movimiento #" + movimientoId + ": " + motivo.trim());
        anulacion.setOperacion(TipoOperacion.OTROS);
        anulacion.setAnulaA(original);
        original.setAnulado(true);
        // Un movimiento de cuando el producto no tenía costo se anula al promedio actual
        BigDecimal costoOriginal = original.getSaldoValor() == null ? null : original.getCostoTotal();
        return aplicar(producto, anulacion, costoOriginal);
    }

    /** Actualiza el producto (ya bloqueado) y guarda el movimiento. */
    private Movimiento aplicar(Producto producto, Movimiento movimiento, BigDecimal costoTotalFijo) {
        int stockAnterior = producto.getStock();
        if (movimiento.getTipo() == TipoMovimiento.SALIDA && movimiento.getCantidad() > stockAnterior) {
            log.warn("Stock insuficiente: se rechazó una salida de {} u. de \"{}\" (id {}); stock actual {}",
                    movimiento.getCantidad(), producto.getNombre(), producto.getId(), stockAnterior);
            throw new NegocioException("Stock insuficiente para \"" + producto.getNombre()
                    + "\". Stock actual: " + stockAnterior
                    + ", cantidad solicitada: " + movimiento.getCantidad());
        }
        Costeo.aplicar(producto, movimiento, costoTotalFijo);
        // La fecha se toma con el producto bloqueado: el orden del kardex es el orden en que cambió el stock
        movimiento.setFecha(LocalDateTime.now());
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

    /** El documento es opcional, pero si se indica debe quedar identificado. */
    private static void validarDocumento(Movimiento m) {
        if (m.getDocTipo() == null && (m.getDocSerie() != null || m.getDocNumero() != null || m.getDocFecha() != null)) {
            throw new NegocioException("Seleccione el tipo de documento");
        }
        if (m.getDocTipo() != null && m.getDocNumero() == null) {
            throw new NegocioException("Ingrese el número del documento");
        }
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
