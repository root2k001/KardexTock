package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.ProductoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoriaService {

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
            return categoriaRepository.save(datos);
        }
        Categoria existente = buscarPorId(datos.getId());
        existente.setNombre(datos.getNombre());
        existente.setDescripcion(datos.getDescripcion());
        return existente;
    }

    public Categoria buscarPorId(Long id) {
        return categoriaRepository.findById(id)
                .orElseThrow(() -> new NegocioException("La categoría solicitada no existe"));
    }

    @Transactional
    public void eliminar(Long id) {
        Categoria categoria = buscarPorId(id);
        if (productoRepository.existsByCategoriaId(id)) {
            throw new NegocioException("No se puede eliminar la categoría \"" + categoria.getNombre()
                    + "\" porque tiene productos asociados");
        }
        categoriaRepository.delete(categoria);
    }
}
