package com.example.demo.service;

import com.example.demo.config.UsuarioActual;
import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Conteo;
import com.example.demo.model.ConteoDetalle;
import com.example.demo.model.EstadoConteo;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import com.example.demo.repository.ConteoDetalleRepository;
import com.example.demo.repository.ConteoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Conteo físico: se abre, se anotan las cantidades encontradas y, al aprobarlo, cada diferencia
 * con el stock del sistema se registra como un movimiento de ajuste.
 */
@Service
public class ConteoService {

    private static final Logger log = LoggerFactory.getLogger(ConteoService.class);

    private final ConteoRepository conteos;
    private final ConteoDetalleRepository detalles;
    private final ProductoService productoService;
    private final CategoriaService categoriaService;
    private final MovimientoService movimientoService;
    private final BloqueoProducto bloqueo;

    public ConteoService(ConteoRepository conteos, ConteoDetalleRepository detalles, ProductoService productoService,
                         CategoriaService categoriaService, MovimientoService movimientoService, BloqueoProducto bloqueo) {
        this.conteos = conteos;
        this.detalles = detalles;
        this.productoService = productoService;
        this.categoriaService = categoriaService;
        this.movimientoService = movimientoService;
        this.bloqueo = bloqueo;
    }

    public List<Conteo> listar() {
        return conteos.findAllByOrderByIdDesc();
    }

    public Conteo buscarPorId(Long id) {
        return conteos.findById(id).orElseThrow(ConteoService::noExiste);
    }

    /** Productos del conteo, por nombre. */
    public List<ConteoDetalle> detallesDe(Long conteoId) {
        return detalles.findByConteoIdOrderByProductoNombreAsc(conteoId);
    }

    /** @param categoriaId categoría a contar, o null para todos los productos */
    @Transactional
    public Conteo abrir(Long categoriaId) {
        if (conteos.existsByEstado(EstadoConteo.ABIERTO)) {
            throw new NegocioException("Ya hay un conteo abierto. Apruébelo o cancélelo antes de abrir otro");
        }
        List<Producto> productos = productoService.buscarTodos(null, categoriaId, false);
        if (productos.isEmpty()) {
            throw new NegocioException("No hay productos para contar");
        }
        String alcance = categoriaId == null ? "Todos los productos"
                : "Categoría: " + categoriaService.buscarPorId(categoriaId).getNombre();
        Conteo conteo = new Conteo(alcance, UsuarioActual.nombre());
        productos.forEach(conteo::agregar);
        conteos.save(conteo);
        log.info("Conteo físico #{} abierto ({}, {} productos)", conteo.getId(), alcance, productos.size());
        return conteo;
    }

    /** Guarda las cantidades contadas (id de detalle -> cantidad; null deja el producto sin contar). */
    @Transactional
    public void guardarCantidades(Long conteoId, Map<Long, Integer> cantidades) {
        abierto(conteoId);
        for (ConteoDetalle detalle : detallesDe(conteoId)) {
            if (cantidades.containsKey(detalle.getId())) {
                Integer cantidad = cantidades.get(detalle.getId());
                if (cantidad != null && cantidad < 0) {
                    throw new NegocioException("La cantidad de \"" + detalle.getProducto().getNombre()
                            + "\" no puede ser negativa");
                }
                detalle.setCantidadContada(cantidad);
            }
        }
    }

    /**
     * Cierra el conteo y registra un ajuste por cada diferencia. Los productos sin contar no cambian.
     *
     * @param aceptarCambios true si el usuario confirmó que los productos que se movieron durante el
     *                       conteo ya se volvieron a contar
     * @return número de ajustes registrados
     */
    @Transactional
    public int aprobar(Long conteoId, boolean aceptarCambios) {
        Conteo conteo = abierto(conteoId);
        List<ConteoDetalle> contados = new ArrayList<>(detallesDe(conteoId).stream()
                .filter(d -> d.getCantidadContada() != null).toList());
        if (contados.isEmpty()) {
            throw new NegocioException("Ingrese al menos una cantidad contada antes de aprobar");
        }
        // Siempre en el mismo orden, para no bloquearse mutuamente con otra operación sobre varios productos
        contados.sort(Comparator.comparing(d -> d.getProducto().getId()));
        contados.forEach(d -> bloqueo.bloquear(d.getProducto().getId()));

        List<String> cambiados = contados.stream().filter(ConteoDetalle::isStockCambio)
                .map(d -> d.getProducto().getNombre()).toList();
        if (!cambiados.isEmpty() && !aceptarCambios) {
            throw new NegocioException("Hubo movimientos durante el conteo en: " + String.join(", ", cambiados)
                    + ". Vuelva a contarlos y marque la confirmación para aprobar");
        }

        int ajustes = 0;
        for (ConteoDetalle detalle : contados) {
            int diferencia = detalle.getDiferencia();
            detalle.setStockCierre(detalle.getProducto().getStock());
            if (diferencia != 0) {
                Movimiento ajuste = new Movimiento(detalle.getProducto(),
                        diferencia > 0 ? TipoMovimiento.ENTRADA : TipoMovimiento.SALIDA,
                        Math.abs(diferencia), "Conteo físico #" + conteoId);
                ajuste.setOperacion(TipoOperacion.AJUSTE);
                movimientoService.registrarMovimiento(ajuste);
                ajustes++;
            }
        }
        conteo.cerrar(EstadoConteo.APROBADO, UsuarioActual.nombre());
        log.info("Conteo físico #{} aprobado: {} contados, {} ajustes", conteoId, contados.size(), ajustes);
        return ajustes;
    }

    @Transactional
    public void cancelar(Long conteoId) {
        abierto(conteoId).cerrar(EstadoConteo.CANCELADO, UsuarioActual.nombre());
        log.info("Conteo físico #{} cancelado", conteoId);
    }

    private Conteo abierto(Long id) {
        Conteo conteo = conteos.bloquear(id).orElseThrow(ConteoService::noExiste);
        if (!conteo.isAbierto()) {
            throw new NegocioException("El conteo #" + id + " ya está cerrado");
        }
        return conteo;
    }

    private static RecursoNoEncontradoException noExiste() {
        return new RecursoNoEncontradoException("El conteo solicitado no existe");
    }
}
