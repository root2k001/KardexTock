package com.example.demo.service;

import com.example.demo.dto.CambioProducto;
import com.example.demo.model.Categoria;
import com.example.demo.model.ConCodigo;
import com.example.demo.model.Producto;
import com.example.demo.repository.ProductoRepository;
import org.springframework.data.history.Revision;
import org.springframework.data.history.RevisionMetadata;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Consulta el historial de auditoría (quién y cuándo cambió cada producto). */
@Service
public class AuditoriaService {

    private final ProductoRepository productoRepository;
    private final ProductoService productoService;

    public AuditoriaService(ProductoRepository productoRepository, ProductoService productoService) {
        this.productoRepository = productoRepository;
        this.productoService = productoService;
    }

    /**
     * Versiones del producto, la más reciente primero, con lo que cambió en cada una.
     * El stock no forma parte del historial: sus cambios se ven en el kardex.
     */
    @Transactional(readOnly = true)
    public List<CambioProducto> historialDeProducto(Long productoId) {
        productoService.buscarPorId(productoId); // error claro si no existe

        List<CambioProducto> historial = new ArrayList<>();
        Producto anterior = null;
        for (Revision<Long, Producto> revision : productoRepository.findRevisions(productoId)) {
            RevisionMetadata<Long> meta = revision.getMetadata();
            Producto version = revision.getEntity();
            com.example.demo.model.Revision datos = meta.getDelegate();
            historial.add(new CambioProducto(
                    LocalDateTime.ofInstant(meta.getRequiredRevisionInstant(), ZoneId.systemDefault()),
                    datos.getUsuario(),
                    accion(meta.getRevisionType()),
                    version.getNombre(),
                    nombreCategoria(version.getCategoria()),
                    version.getPrecio(),
                    version.getStockMinimo(),
                    anterior == null ? List.of() : diferencias(anterior, version)));
            anterior = version;
        }
        Collections.reverse(historial);
        return historial;
    }

    private static String accion(RevisionMetadata.RevisionType tipo) {
        return switch (tipo) {
            case INSERT -> "Creado";
            case UPDATE -> "Modificado";
            case DELETE -> "Eliminado";
            default -> "Cambio";
        };
    }

    private static List<String> diferencias(Producto antes, Producto despues) {
        List<String> cambios = new ArrayList<>();
        comparar(cambios, "Código", texto(antes.getCodigo()), texto(despues.getCodigo()));
        comparar(cambios, "Nombre", antes.getNombre(), despues.getNombre());
        comparar(cambios, "Descripción", texto(antes.getDescripcion()), texto(despues.getDescripcion()));
        comparar(cambios, "Precio", soles(antes.getPrecio()), soles(despues.getPrecio()));
        comparar(cambios, "Stock mínimo", String.valueOf(antes.getStockMinimo()), String.valueOf(despues.getStockMinimo()));
        comparar(cambios, "Unidad", nombre(antes.getUnidadMedida()), nombre(despues.getUnidadMedida()));
        comparar(cambios, "Tipo de existencia", nombre(antes.getTipoExistencia()), nombre(despues.getTipoExistencia()));
        if (!Objects.equals(idCategoria(antes), idCategoria(despues))) {
            cambios.add("Categoría: " + nombreCategoria(antes.getCategoria())
                    + " → " + nombreCategoria(despues.getCategoria()));
        }
        return cambios;
    }

    private static void comparar(List<String> cambios, String campo, String antes, String despues) {
        if (!Objects.equals(antes, despues)) {
            cambios.add(campo + ": " + antes + " → " + despues);
        }
    }

    private static String texto(String valor) {
        return valor == null ? "(vacío)" : valor;
    }

    private static String nombre(ConCodigo valor) {
        return valor == null ? "(vacío)" : valor.getNombre();
    }

    private static String soles(BigDecimal monto) {
        return monto == null ? "(vacío)" : String.format(Locale.ROOT, "S/ %.2f", monto);
    }

    private static Long idCategoria(Producto p) {
        return p.getCategoria() == null ? null : p.getCategoria().getId();
    }

    private static String nombreCategoria(Categoria categoria) {
        return categoria == null ? "(sin categoría)" : categoria.getNombre();
    }
}
