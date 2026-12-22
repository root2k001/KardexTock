package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import com.example.demo.repository.ConteoDetalleRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class ProductoService {

    private static final Logger log = LoggerFactory.getLogger(ProductoService.class);

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private MovimientoRepository movimientoRepository;

    @Autowired
    private ConteoDetalleRepository conteoDetalleRepository;

    @Autowired
    private BloqueoProducto bloqueo;

    @Autowired
    private CategoriaService categoriaService;

    @Autowired
    private MovimientoService movimientoService;

    /** Todos los productos ordenados por nombre (para listas desplegables). */
    public List<Producto> listarTodos() {
        return productoRepository.findAllByOrderByNombreAsc();
    }

    /**
     * Búsqueda paginada de productos. Cada filtro es opcional:
     * texto (contenido en el nombre o el código), categoría y "solo stock crítico".
     */
    public Page<Producto> buscar(String texto, Long categoriaId, boolean soloStockCritico, Pageable pageable) {
        return productoRepository.findAll(filtros(texto, categoriaId, soloStockCritico), pageable);
    }

    /** Todos los productos que cumplen los filtros, ordenados por nombre (para exportar). */
    public List<Producto> buscarTodos(String texto, Long categoriaId, boolean soloStockCritico) {
        return productoRepository.findAll(filtros(texto, categoriaId, soloStockCritico), Sort.by("nombre"));
    }

    private static Specification<Producto> filtros(String texto, Long categoriaId, boolean soloStockCritico) {
        return (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (texto != null && !texto.isBlank()) {
                String parte = "%" + texto.trim().toLowerCase() + "%";
                condiciones.add(cb.or(cb.like(cb.lower(root.get("nombre")), parte),
                        cb.like(cb.lower(root.get("codigo")), parte)));
            }
            if (categoriaId != null) {
                condiciones.add(cb.equal(root.get("categoria").get("id"), categoriaId));
            }
            if (soloStockCritico) {
                condiciones.add(cb.lessThanOrEqualTo(root.<Integer>get("stock"), root.<Integer>get("stockMinimo")));
            }
            return cb.and(condiciones.toArray(new Predicate[0]));
        };
    }

    public List<Producto> listarStockCritico() {
        return productoRepository.findEnStockCritico();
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
        validarCodigoLibre(producto.getCodigo(), null);
        Producto guardado = productoRepository.save(producto);
        if (guardado.getCodigo() == null) {
            guardado.setCodigo(generarCodigo(guardado.getId()));
        }
        log.info("Producto creado: \"{}\" (id {}), stock inicial {}", guardado.getNombre(), guardado.getId(), stockInicial);

        if (stockInicial > 0) {
            Movimiento inicial = new Movimiento(guardado, TipoMovimiento.ENTRADA, stockInicial, "Stock inicial");
            inicial.setOperacion(TipoOperacion.SALDO_INICIAL);
            inicial.setCostoUnitario(producto.getCostoInicial());
            movimientoService.registrarMovimiento(inicial);
        }
        return guardado;
    }

    /** P00001, P00002...; si alguien ya usó ese código a mano, le agrega un sufijo. */
    private String generarCodigo(Long id) {
        String base = String.format("P%05d", id);
        String codigo = base;
        for (int i = 2; productoRepository.existsByCodigo(codigo); i++) {
            codigo = base + "-" + i;
        }
        return codigo;
    }

    private void validarCodigoLibre(String codigo, Long idPropio) {
        if (codigo == null) {
            return;
        }
        productoRepository.findByCodigo(codigo).filter(p -> !p.getId().equals(idPropio)).ifPresent(p -> {
            throw new NegocioException("El código \"" + codigo + "\" ya lo usa el producto \"" + p.getNombre() + "\"");
        });
    }

    private Producto actualizar(Producto datos) {
        Producto existente = buscarPorId(datos.getId());
        validarCodigoLibre(datos.getCodigo(), existente.getId());
        if (datos.getCodigo() != null) {
            existente.setCodigo(datos.getCodigo());
        }
        // La API puede omitir estos dos datos: se conservan los que tenía
        if (datos.getUnidadMedida() != null) {
            existente.setUnidadMedida(datos.getUnidadMedida());
        }
        if (datos.getTipoExistencia() != null) {
            existente.setTipoExistencia(datos.getTipoExistencia());
        }
        existente.setNombre(datos.getNombre());
        existente.setDescripcion(datos.getDescripcion());
        existente.setPrecio(datos.getPrecio());
        existente.setStockMinimo(datos.getStockMinimo());
        existente.setCategoria(categoriaService.buscarPorId(datos.getCategoria().getId()));
        log.info("Producto actualizado: \"{}\" (id {})", existente.getNombre(), existente.getId());
        return existente;
    }

    public Producto buscarPorId(Long id) {
        return productoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El producto solicitado no existe"));
    }

    /** Productos con stock cuyo costo no se conoce. */
    public List<Producto> listarSinCosto() {
        return productoRepository.findSinCosto();
    }

    /**
     * Asigna el costo del stock actual a los productos que no lo tenían (id de producto -> costo unitario).
     * No cambia los movimientos anteriores: desde ahora el kardex queda valorizado.
     */
    @Transactional
    public void asignarCostosIniciales(Map<Long, BigDecimal> costos) {
        if (costos.isEmpty()) {
            throw new NegocioException("Ingrese el costo de al menos un producto");
        }
        // Siempre en el mismo orden, para que dos usuarios a la vez no se bloqueen mutuamente
        new TreeMap<>(costos).forEach((id, costo) -> {
            if (costo.signum() < 0) {
                throw new NegocioException("El costo no puede ser negativo");
            }
            Producto producto = bloqueo.bloquear(id)
                    .orElseThrow(() -> new RecursoNoEncontradoException("El producto solicitado no existe"));
            Costeo.asignarCostoInicial(producto, costo);
            log.info("Costo inicial de \"{}\" (id {}): {}", producto.getNombre(), id, producto.getCostoPromedio());
        });
    }

    @Transactional
    public void eliminar(Long id) {
        Producto producto = buscarPorId(id);
        if (movimientoRepository.existsByProductoId(id)) {
            log.warn("Se bloqueó la eliminación del producto \"{}\" (id {}): tiene movimientos", producto.getNombre(), id);
            throw new NegocioException("No se puede eliminar el producto \"" + producto.getNombre()
                    + "\" porque tiene movimientos registrados en su kardex");
        }
        if (conteoDetalleRepository.existsByProductoId(id)) {
            throw new NegocioException("No se puede eliminar el producto \"" + producto.getNombre()
                    + "\" porque forma parte de un conteo físico");
        }
        productoRepository.delete(producto);
        log.info("Producto eliminado: \"{}\" (id {})", producto.getNombre(), id);
    }
}
