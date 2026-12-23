package com.kardextock.mcp;

import com.kardextock.api.dto.CatalogoApi.CategoriaApi;
import com.kardextock.api.dto.CatalogoApi.ProveedorApi;
import com.kardextock.api.dto.CatalogoApi.ResumenApi;
import com.kardextock.api.dto.KardexApi;
import com.kardextock.api.dto.MovimientoApi;
import com.kardextock.api.dto.PaginaApi;
import com.kardextock.api.dto.ProductoApi;
import com.kardextock.dto.TendenciaMensual;
import com.kardextock.exception.NegocioException;
import com.kardextock.model.TipoMovimiento;
import com.kardextock.service.CategoriaService;
import com.kardextock.service.DashboardService;
import com.kardextock.service.FiltroMovimientos;
import com.kardextock.service.KardexService;
import com.kardextock.service.MovimientoService;
import com.kardextock.service.ProductoService;
import com.kardextock.service.ProveedorService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Herramientas que una IA puede usar por MCP. Todas son de consulta: reutilizan los servicios y los DTO
 * de la API REST, y corren en transacciones de solo lectura.
 */
@Component
@ConditionalOnProperty(name = "kardextock.mcp.habilitado", havingValue = "true")
@Transactional(readOnly = true)
public class InventarioMcp {

    /** Topes para no llenar el contexto de la IA. */
    static final int POR_PAGINA = 50;
    static final int MAXIMO_FILAS_KARDEX = 200;
    static final int MAXIMO_MESES = 24;

    private final ProductoService productos;
    private final MovimientoService movimientos;
    private final KardexService kardex;
    private final DashboardService dashboard;
    private final CategoriaService categorias;
    private final ProveedorService proveedores;

    public InventarioMcp(ProductoService productos, MovimientoService movimientos, KardexService kardex,
                         DashboardService dashboard, CategoriaService categorias, ProveedorService proveedores) {
        this.productos = productos;
        this.movimientos = movimientos;
        this.kardex = kardex;
        this.dashboard = dashboard;
        this.categorias = categorias;
        this.proveedores = proveedores;
    }

    /** @param filasOmitidas movimientos más antiguos del período que no se incluyen; los totales sí los cuentan */
    public record KardexMcp(KardexApi kardex, int filasOmitidas) {
    }

    // El SDK exige que la respuesta estructurada sea un objeto, no una lista suelta
    public record Categorias(List<CategoriaApi> categorias) {
    }

    public record Proveedores(List<ProveedorApi> proveedores) {
    }

    @McpTool(name = "resumen_inventario", title = "Resumen del inventario",
            description = "Situación general: cantidad de productos, unidades en stock, valor del inventario en soles "
                    + "(a precio de venta y al costo), entradas y salidas de hoy, y productos en stock crítico.",
            annotations = @McpAnnotations(title = "Resumen del inventario", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public ResumenApi resumen() {
        return ResumenApi.de(dashboard.obtenerResumen());
    }

    @McpTool(name = "buscar_productos", title = "Buscar productos",
            description = "Busca productos por nombre o código y devuelve id, precio, stock, stock mínimo, costo promedio "
                    + "y categoría. Úsala para obtener el id que piden las otras herramientas.",
            annotations = @McpAnnotations(title = "Buscar productos", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public PaginaApi<ProductoApi> buscarProductos(
            @McpToolParam(required = false, description = "Texto contenido en el nombre o el código") String texto,
            @McpToolParam(required = false, description = "Id de la categoría") Long categoriaId,
            @McpToolParam(required = false, description = "true: solo productos con stock menor o igual al mínimo") Boolean soloStockCritico,
            @McpToolParam(required = false, description = "Página de 50 resultados, desde 0") Integer pagina) {
        return PaginaApi.de(productos.buscar(texto, categoriaId, Boolean.TRUE.equals(soloStockCritico),
                pagina(pagina, Sort.by("nombre", "id"))), ProductoApi::de);
    }

    @McpTool(name = "kardex_producto", title = "Kardex de un producto",
            description = "Kardex de un producto: saldo inicial, cada entrada y salida con su saldo, totales y saldo final, "
                    + "en unidades y en soles. Incluye como máximo los 200 movimientos más recientes del período.",
            annotations = @McpAnnotations(title = "Kardex de un producto", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public KardexMcp kardex(
            @McpToolParam(description = "Id del producto (ver buscar_productos)") Long productoId,
            @McpToolParam(required = false, description = "Primer día del período, AAAA-MM-DD") LocalDate desde,
            @McpToolParam(required = false, description = "Último día del período, AAAA-MM-DD") LocalDate hasta) {
        KardexApi k = KardexApi.de(kardex.generar(productoId, desde, hasta));
        int omitidas = Math.max(k.filas().size() - MAXIMO_FILAS_KARDEX, 0);
        if (omitidas == 0) {
            return new KardexMcp(k, 0);
        }
        return new KardexMcp(new KardexApi(k.productoId(), k.producto(), k.categoria(), k.desde(), k.hasta(),
                k.saldoInicial(), k.filas().subList(omitidas, k.filas().size()), k.totalEntradas(), k.totalSalidas(),
                k.saldoFinal(), k.valorizado(), k.valorInicial(), k.costoEntradas(), k.costoSalidas(),
                k.valorFinal()), omitidas);
    }

    @McpTool(name = "listar_movimientos", title = "Movimientos de almacén",
            description = "Entradas y salidas de almacén, las más recientes primero, con producto, cantidad, documento, "
                    + "costo, proveedor y quién las registró.",
            annotations = @McpAnnotations(title = "Movimientos de almacén", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public PaginaApi<MovimientoApi> movimientos(
            @McpToolParam(required = false, description = "Id del producto") Long productoId,
            @McpToolParam(required = false, description = "ENTRADA o SALIDA") TipoMovimiento tipo,
            @McpToolParam(required = false, description = "Primer día, AAAA-MM-DD") LocalDate desde,
            @McpToolParam(required = false, description = "Último día, AAAA-MM-DD") LocalDate hasta,
            @McpToolParam(required = false, description = "Página de 50 resultados, desde 0") Integer pagina) {
        FiltroMovimientos filtro = new FiltroMovimientos(productoId, tipo, desde, hasta);
        if (filtro.fechasInvalidas()) {
            throw new NegocioException("La fecha \"desde\" no puede ser posterior a la fecha \"hasta\"");
        }
        return PaginaApi.de(movimientos.buscar(filtro, pagina(pagina, MovimientoService.RECIENTES_PRIMERO)),
                MovimientoApi::de);
    }

    @McpTool(name = "tendencia_mensual", title = "Tendencia mensual",
            description = "Unidades que entraron y salieron en cada uno de los últimos meses, incluido el actual.",
            annotations = @McpAnnotations(title = "Tendencia mensual", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public TendenciaMensual tendencia(
            @McpToolParam(required = false, description = "Cantidad de meses, de 1 a 24 (por defecto 6)") Integer meses) {
        int cantidad = meses == null ? 6 : Math.min(Math.max(meses, 1), MAXIMO_MESES);
        return dashboard.tendenciaMensual(YearMonth.now(), cantidad);
    }

    @McpTool(name = "listar_categorias", title = "Categorías", description = "Todas las categorías de productos, con su id.",
            annotations = @McpAnnotations(title = "Categorías", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public Categorias categorias() {
        return new Categorias(categorias.listarTodas().stream().map(CategoriaApi::de).toList());
    }

    @McpTool(name = "listar_proveedores", title = "Proveedores", description = "Todos los proveedores, con RUC y datos de contacto.",
            annotations = @McpAnnotations(title = "Proveedores", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
                    openWorldHint = false))
    public Proveedores proveedores() {
        return new Proveedores(proveedores.listarTodos().stream().map(ProveedorApi::de).toList());
    }

    private static Pageable pagina(Integer pagina, Sort orden) {
        return PageRequest.of(pagina == null ? 0 : Math.max(pagina, 0), POR_PAGINA, orden);
    }
}
