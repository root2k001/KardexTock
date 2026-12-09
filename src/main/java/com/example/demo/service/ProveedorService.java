package com.example.demo.service;

import com.example.demo.exception.NegocioException;
import com.example.demo.exception.RecursoNoEncontradoException;
import com.example.demo.model.Proveedor;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProveedorService {

    private static final Logger log = LoggerFactory.getLogger(ProveedorService.class);

    @Autowired
    private ProveedorRepository proveedorRepository;

    @Autowired
    private MovimientoRepository movimientoRepository;

    public List<Proveedor> listarTodos() {
        return proveedorRepository.findAllByOrderByRazonSocialAsc();
    }

    public Proveedor buscarPorId(Long id) {
        return proveedorRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El proveedor solicitado no existe"));
    }

    /** true si otro proveedor ya usa el RUC de este. */
    public boolean rucDuplicado(Proveedor proveedor) {
        if (proveedor.getRuc() == null) {
            return false;
        }
        return proveedor.getId() == null
                ? proveedorRepository.existsByRuc(proveedor.getRuc())
                : proveedorRepository.existsByRucAndIdNot(proveedor.getRuc(), proveedor.getId());
    }

    @Transactional
    public Proveedor guardar(Proveedor datos) {
        if (rucDuplicado(datos)) {
            throw new NegocioException("Ya existe un proveedor con el RUC " + datos.getRuc());
        }
        if (datos.getId() == null) {
            Proveedor creado = proveedorRepository.save(datos);
            log.info("Proveedor creado: \"{}\" RUC {} (id {})", creado.getRazonSocial(), creado.getRuc(), creado.getId());
            return creado;
        }
        Proveedor existente = buscarPorId(datos.getId());
        existente.setRuc(datos.getRuc());
        existente.setRazonSocial(datos.getRazonSocial());
        existente.setTelefono(datos.getTelefono());
        existente.setEmail(datos.getEmail());
        existente.setDireccion(datos.getDireccion());
        log.info("Proveedor actualizado: \"{}\" RUC {} (id {})", existente.getRazonSocial(), existente.getRuc(), existente.getId());
        return existente;
    }

    @Transactional
    public void eliminar(Long id) {
        Proveedor proveedor = buscarPorId(id);
        if (movimientoRepository.existsByProveedorId(id)) {
            log.warn("Se bloqueó la eliminación del proveedor \"{}\" (id {}): tiene movimientos", proveedor.getRazonSocial(), id);
            throw new NegocioException("No se puede eliminar el proveedor \"" + proveedor.getRazonSocial()
                    + "\" porque tiene movimientos registrados");
        }
        proveedorRepository.delete(proveedor);
        log.info("Proveedor eliminado: \"{}\" (id {})", proveedor.getRazonSocial(), id);
    }
}
