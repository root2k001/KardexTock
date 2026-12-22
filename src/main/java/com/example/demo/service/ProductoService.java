package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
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

import java.util.ArrayList;
import java.util.List;

@Service
public class ProductoService {

    private static final Logger log = LoggerFactory.getLogger(ProductoService.class);

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private MovimientoRepository movimientoRepository;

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
     * texto (contenido en el nombre), categoría y "solo stock crítico".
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
                condiciones.add(cb.like(cb.lower(root.get("nombre")), "%" + texto.trim().toLowerCase() + "%"));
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
        Producto guardado = productoRepository.save(producto);
        log.info("Producto creado: \"{}\" (id {}), stock inicial {}", guardado.getNombre(), guardado.getId(), stockInicial);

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
        existente.setStockMinimo(datos.getStockMinimo());
        existente.setCategoria(categoriaService.buscarPorId(datos.getCategoria().getId()));
        log.info("Producto actualizado: \"{}\" (id {})", existente.getNombre(), existente.getId());
        return existente;
    }

    public Producto buscarPorId(Long id) {
        return productoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El producto solicitado no existe"));
    }

    @Transactional
    public void eliminar(Long id) {
        Producto producto = buscarPorId(id);
        if (movimientoRepository.existsByProductoId(id)) {
            log.warn("Se bloqueó la eliminación del producto \"{}\" (id {}): tiene movimientos", producto.getNombre(), id);
            throw new NegocioException("No se puede eliminar el producto \"" + producto.getNombre()
                    + "\" porque tiene movimientos registrados en su kardex");
        }
        productoRepository.delete(producto);
        log.info("Producto eliminado: \"{}\" (id {})", producto.getNombre(), id);
    }
}
