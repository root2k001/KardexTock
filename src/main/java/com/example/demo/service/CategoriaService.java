package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Categoria;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.ProductoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoriaService {

    private static final Logger log = LoggerFactory.getLogger(CategoriaService.class);

    @Autowired
    private CategoriaRepository categoriaRepository;

    @Autowired
    private ProductoRepository productoRepository;

    public List<Categoria> listarTodas() {
        return categoriaRepository.findAll();
    }

    /**
     * Crea una categoría nueva o actualiza una existente. Al editar se copian
     * solo los campos del formulario sobre la categoría cargada de la base de datos.
     */
    @Transactional
    public Categoria guardar(Categoria datos) {
        if (datos.getId() == null) {
            Categoria creada = categoriaRepository.save(datos);
            log.info("Categoría creada: \"{}\" (id {})", creada.getNombre(), creada.getId());
            return creada;
        }
        Categoria existente = buscarPorId(datos.getId());
        existente.setNombre(datos.getNombre());
        existente.setDescripcion(datos.getDescripcion());
        log.info("Categoría actualizada: \"{}\" (id {})", existente.getNombre(), existente.getId());
        return existente;
    }

    public Categoria buscarPorId(Long id) {
        return categoriaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("La categoría solicitada no existe"));
    }

    @Transactional
    public void eliminar(Long id) {
        Categoria categoria = buscarPorId(id);
        if (productoRepository.existsByCategoriaId(id)) {
            log.warn("Se bloqueó la eliminación de la categoría \"{}\" (id {}): tiene productos", categoria.getNombre(), id);
            throw new NegocioException("No se puede eliminar la categoría \"" + categoria.getNombre()
                    + "\" porque tiene productos asociados");
        }
        categoriaRepository.delete(categoria);
        log.info("Categoría eliminada: \"{}\" (id {})", categoria.getNombre(), id);
    }
}
