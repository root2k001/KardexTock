package com.example.demo;

import com.example.demo.dto.FilaKardex;
import com.example.demo.dto.Kardex;
import com.example.demo.dto.ResumenDashboard;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Pruebas de punta a punta (controlador → servicio → base de datos H2) de las reglas
 * de negocio de KardexTock. Cada prueba parte de una base de datos vacía.
 */
@SpringBootTest
class KardexTockIntegracionTest {

    @Autowired WebApplicationContext ctx;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    @Autowired ProveedorRepository proveedores;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        // Todas las peticiones van como un ADMIN con sesión iniciada y token CSRF (como un navegador real)
        mvc = MockMvcBuilders.webAppContextSetup(ctx)
                .apply(springSecurity())
                .defaultRequest(get("/").with(user("admin").roles("ADMIN")).with(csrf()))
                .build();
        movimientos.deleteAll();
        productos.deleteAll();
        proveedores.deleteAll();
        categorias.deleteAll();
    }

    // ================================================================ helpers

    Long crearCategoria(String nombre) throws Exception {
        MvcResult r = mvc.perform(post("/categorias/guardar").param("nombre", nombre)).andReturn();
        assertEquals("/categorias", r.getResponse().getRedirectedUrl(), "crear categoría " + nombre);
        return categorias.findAll().stream().filter(c -> c.getNombre().equals(nombre)).findFirst().orElseThrow().getId();
    }

    Long crearProducto(String nombre, Long categoriaId, int stockInicial, int stockMinimo) throws Exception {
        MvcResult r = mvc.perform(post("/productos/guardar").param("nombre", nombre).param("precio", "10")
                .param("categoria.id", categoriaId.toString()).param("stock", String.valueOf(stockInicial))
                .param("stockMinimo", String.valueOf(stockMinimo))).andReturn();
        assertEquals("/productos", r.getResponse().getRedirectedUrl(), "crear producto " + nombre);
        return productos.findAll().stream().filter(p -> p.getNombre().equals(nombre)).findFirst().orElseThrow().getId();
    }

    Long crearProveedor(String ruc, String razonSocial) throws Exception {
        MvcResult r = mvc.perform(post("/proveedores/guardar").param("ruc", ruc).param("razonSocial", razonSocial)).andReturn();
        assertEquals("/proveedores", r.getResponse().getRedirectedUrl(), "crear proveedor " + razonSocial);
        return proveedores.findAll().stream().filter(p -> p.getRuc().equals(ruc)).findFirst().orElseThrow().getId();
    }

    MvcResult movimiento(Long productoId, String tipo, int cantidad) throws Exception {
        return mvc.perform(post("/movimientos/guardar").param("producto.id", productoId.toString())
                .param("tipo", tipo).param("cantidad", String.valueOf(cantidad))).andReturn();
    }

    List<Movimiento> movimientosDe(Long productoId) {
        return movimientos.findByProductoIdOrderByFechaAscIdAsc(productoId);
    }

    int stock(Long productoId) {
        return productos.findById(productoId).orElseThrow().getStock();
    }

    BindingResult errores(MvcResult r, String objeto) {
        return (BindingResult) r.getModelAndView().getModel().get(BindingResult.MODEL_KEY_PREFIX + objeto);
    }

    String html(String url) throws Exception {
        MvcResult r = mvc.perform(get(url)).andReturn();
        assertEquals(200, r.getResponse().getStatus(), "GET " + url);
        return r.getResponse().getContentAsString();
    }

    /** Cambia la fecha de un movimiento ya registrado (para probar filtros por fecha). */
    void moverFecha(Long productoId, int indice, LocalDateTime fecha) {
        Movimiento m = movimientosDe(productoId).get(indice);
        m.setFecha(fecha);
        movimientos.save(m);
    }

    // ===================================================== integridad de datos

    @Test
    void editarProductoConservaMovimientosYNoCambiaStock() throws Exception {
        Long c = crearCategoria("Abarrotes");
        Long p = crearProducto("Arroz", c, 10, 5);
        movimiento(p, "ENTRADA", 5);

        mvc.perform(post("/productos/guardar").param("id", p.toString()).param("nombre", "Arroz Costeño")
                .param("precio", "4.5").param("categoria.id", c.toString()).param("stockMinimo", "8")
                .param("stock", "999"));

        Producto editado = productos.findById(p).orElseThrow();
        assertEquals("Arroz Costeño", editado.getNombre());
        assertEquals(8, editado.getStockMinimo());
        assertEquals(15, editado.getStock(), "el stock no cambia al editar");
        assertEquals(2, movimientosDe(p).size(), "los movimientos se conservan");
    }

    @Test
    void editarCategoriaConservaSusProductos() throws Exception {
        Long c = crearCategoria("Bebidas");
        Long p = crearProducto("Agua", c, 3, 1);
        mvc.perform(post("/categorias/guardar").param("id", c.toString()).param("nombre", "Bebidas y jugos"));
        assertTrue(productos.existsById(p));
        assertEquals(1, movimientosDe(p).size());
        assertEquals("Bebidas y jugos", categorias.findById(c).orElseThrow().getNombre());
    }

    @Test
    void noSeBorraLoQueTieneHistorial() throws Exception {
        Long c = crearCategoria("Limpieza");
        Long p = crearProducto("Detergente", c, 7, 2);
        Long prov = crearProveedor("20123456786", "Distribuidora Andina SAC");
        mvc.perform(post("/movimientos/guardar").param("producto.id", p.toString()).param("tipo", "ENTRADA")
                .param("cantidad", "3").param("proveedor.id", prov.toString()));

        assertNotNull(mvc.perform(post("/productos/eliminar/" + p)).andReturn().getFlashMap().get("error"));
        assertNotNull(mvc.perform(post("/categorias/eliminar/" + c)).andReturn().getFlashMap().get("error"));
        assertNotNull(mvc.perform(post("/proveedores/eliminar/" + prov)).andReturn().getFlashMap().get("error"));
        assertTrue(productos.existsById(p));
        assertTrue(categorias.existsById(c));
        assertTrue(proveedores.existsById(prov));
        assertEquals(2, movimientosDe(p).size());
    }

    @Test
    void seBorraLoQueNoTieneHistorial() throws Exception {
        Long c = crearCategoria("Temporal");
        Long p = crearProducto("Sin movimientos", c, 0, 0);
        Long prov = crearProveedor("20131312955", "Proveedor sin uso");
        mvc.perform(post("/productos/eliminar/" + p));
        mvc.perform(post("/categorias/eliminar/" + c));
        mvc.perform(post("/proveedores/eliminar/" + prov));
        assertFalse(productos.existsById(p));
        assertFalse(categorias.existsById(c));
        assertFalse(proveedores.existsById(prov));
    }

    // ============================================================= movimientos

    @Test
    void stockInicialSeRegistraComoEntrada() throws Exception {
        Long p = crearProducto("Azúcar", crearCategoria("Abarrotes"), 50, 10);
        assertEquals(50, stock(p));
        List<Movimiento> movs = movimientosDe(p);
        assertEquals(1, movs.size());
        assertEquals(TipoMovimiento.ENTRADA, movs.get(0).getTipo());
        assertEquals("Stock inicial", movs.get(0).getObservacion());
    }

    @Test
    void salidaNoPuedeDejarStockNegativo() throws Exception {
        Long p = crearProducto("Aceite", crearCategoria("Abarrotes"), 4, 1);
        MvcResult r = movimiento(p, "SALIDA", 10);
        assertEquals(200, r.getResponse().getStatus(), "vuelve al formulario");
        assertTrue(r.getResponse().getContentAsString().contains("Stock insuficiente"));
        assertEquals(4, stock(p));

        assertEquals("/movimientos", movimiento(p, "SALIDA", 4).getResponse().getRedirectedUrl());
        assertEquals(0, stock(p));
    }

    @Test
    void cantidadDebeSerPositiva() throws Exception {
        Long p = crearProducto("Fideos", crearCategoria("Abarrotes"), 5, 1);
        MvcResult r = movimiento(p, "SALIDA", -20);
        assertTrue(errores(r, "movimiento").hasFieldErrors("cantidad"));
        assertEquals(5, stock(p));
    }

    @Test
    void proveedorSoloSeGuardaEnEntradas() throws Exception {
        Long p = crearProducto("Leche", crearCategoria("Lácteos"), 10, 2);
        Long prov = crearProveedor("20123456786", "Lácteos del Sur SAC");
        mvc.perform(post("/movimientos/guardar").param("producto.id", p.toString()).param("tipo", "ENTRADA")
                .param("cantidad", "6").param("proveedor.id", prov.toString()));
        mvc.perform(post("/movimientos/guardar").param("producto.id", p.toString()).param("tipo", "SALIDA")
                .param("cantidad", "2").param("proveedor.id", prov.toString()));
        mvc.perform(post("/movimientos/guardar").param("producto.id", p.toString()).param("tipo", "ENTRADA")
                .param("cantidad", "1").param("proveedor.id", ""));

        List<Movimiento> movs = movimientos.findAll(Sort.by("id")); // en orden de registro
        assertEquals(prov, movs.get(1).getProveedor() == null ? null : movs.get(1).getProveedor().getId());
        assertNull(movs.get(2).getProveedor(), "la salida no guarda proveedor");
        assertNull(movs.get(3).getProveedor(), "proveedor vacío = sin proveedor");
        assertEquals(15, stock(p));
    }

    @Test
    void filtrosDeMovimientos() throws Exception {
        Long c = crearCategoria("Abarrotes");
        Long arroz = crearProducto("Arroz", c, 10, 1);   // ENTRADA (hoy)
        crearProducto("Azúcar", c, 20, 1);               // ENTRADA (hoy)
        movimiento(arroz, "SALIDA", 3);                   // SALIDA (hoy)
        moverFecha(arroz, 0, LocalDateTime.of(2026, 1, 15, 10, 0)); // stock inicial del arroz: enero

        String soloSalidas = html("/movimientos?tipo=SALIDA");
        assertTrue(soloSalidas.contains("Mostrando 1–1 de 1"), soloSalidas);

        String soloArroz = html("/movimientos?productoId=" + arroz);
        assertTrue(soloArroz.contains("Mostrando 1–2 de 2"));

        String enero = html("/movimientos?desde=2026-01-01&hasta=2026-01-31");
        assertTrue(enero.contains("Mostrando 1–1 de 1"));

        String fechasAlReves = html("/movimientos?desde=2026-02-01&hasta=2026-01-01");
        assertTrue(fechasAlReves.contains("no puede ser posterior"));
        assertTrue(fechasAlReves.contains("Mostrando 1–3 de 3"));
    }

    // ================================================================ productos

    @Test
    void busquedaFiltrosYPaginacionDeProductos() throws Exception {
        Long abarrotes = crearCategoria("Abarrotes");
        Long bebidas = crearCategoria("Bebidas");
        for (int i = 1; i <= 12; i++) {
            crearProducto(String.format("Producto %02d", i), abarrotes, 10, 5);
        }
        crearProducto("Gaseosa", bebidas, 2, 5);   // en stock crítico
        crearProducto("Agua mineral", bebidas, 30, 5);

        String pagina1 = html("/productos");
        assertTrue(pagina1.contains("Mostrando 1–10 de 14"), pagina1);
        String pagina2 = html("/productos?page=1");
        assertTrue(pagina2.contains("Mostrando 11–14 de 14"));
        String paginaInexistente = html("/productos?page=50");
        assertTrue(paginaInexistente.contains("Mostrando 11–14 de 14"), "muestra la última página");

        String busqueda = html("/productos?texto=GASEO");
        assertTrue(busqueda.contains("Gaseosa") && busqueda.contains("Mostrando 1–1 de 1"));

        String porCategoria = html("/productos?categoriaId=" + bebidas);
        assertTrue(porCategoria.contains("Mostrando 1–2 de 2"));

        String critico = html("/productos?stockCritico=true");
        assertTrue(critico.contains("Gaseosa") && critico.contains("Mostrando 1–1 de 1"));

        // los enlaces de paginación conservan los filtros
        String filtrado = html("/productos?categoriaId=" + abarrotes);
        assertTrue(filtrado.contains("categoriaId=" + abarrotes + "&amp;page=1"), filtrado);
    }

    @Test
    void validacionesDeProducto() throws Exception {
        Long c = crearCategoria("Abarrotes");
        MvcResult r = mvc.perform(post("/productos/guardar").param("nombre", "Pan").param("precio", "abc")
                .param("categoria.id", "").param("stockMinimo", "")).andReturn();
        String body = r.getResponse().getContentAsString();
        assertTrue(body.contains("Seleccione una categoría"));
        assertTrue(body.contains("Ingrese un número válido"));
        assertTrue(body.contains("El stock mínimo es obligatorio"));

        MvcResult r2 = mvc.perform(post("/productos/guardar").param("nombre", "Pan").param("precio", "1")
                .param("categoria.id", c.toString()).param("stockMinimo", "-1").param("stock", "-3")).andReturn();
        String body2 = r2.getResponse().getContentAsString();
        assertTrue(body2.contains("El stock mínimo no puede ser negativo"));
        assertTrue(body2.contains("El stock no puede ser negativo"));
    }

    // ============================================================== proveedores

    @Test
    void validacionesDeProveedor() throws Exception {
        MvcResult invalido = mvc.perform(post("/proveedores/guardar").param("ruc", "20123456789")
                .param("razonSocial", "RUC mal")).andReturn();
        assertTrue(errores(invalido, "proveedor").hasFieldErrors("ruc"));

        crearProveedor("20123456786", "Primero SAC");
        MvcResult duplicado = mvc.perform(post("/proveedores/guardar").param("ruc", "20123456786")
                .param("razonSocial", "Segundo SAC")).andReturn();
        assertTrue(duplicado.getResponse().getContentAsString().contains("Ya existe un proveedor registrado con este RUC"));

        MvcResult datosMalos = mvc.perform(post("/proveedores/guardar").param("ruc", "20131312955")
                .param("razonSocial", "Otro SAC").param("email", "no-es-correo").param("telefono", "abc")).andReturn();
        assertTrue(errores(datosMalos, "proveedor").hasFieldErrors("email"));
        assertTrue(errores(datosMalos, "proveedor").hasFieldErrors("telefono"));
        assertEquals(1, proveedores.count());
    }

    @Test
    void editarProveedorConservaSuRuc() throws Exception {
        Long id = crearProveedor("20123456786", "Original SAC");
        MvcResult r = mvc.perform(post("/proveedores/guardar").param("id", id.toString()).param("ruc", "20123456786")
                .param("razonSocial", "Renombrado SAC").param("telefono", "987 654 321")).andReturn();
        assertEquals("/proveedores", r.getResponse().getRedirectedUrl(), "editar sin cambiar el RUC no es duplicado");
        assertEquals("Renombrado SAC", proveedores.findById(id).orElseThrow().getRazonSocial());
    }

    // ================================================================== kardex

    @Test
    void kardexCalculaSaldosYTotales() throws Exception {
        Long p = crearProducto("Arroz", crearCategoria("Abarrotes"), 10, 3);
        movimiento(p, "ENTRADA", 5);
        movimiento(p, "SALIDA", 8);
        movimiento(p, "SALIDA", 2);

        MvcResult r = mvc.perform(get("/kardex").param("productoId", p.toString())).andReturn();
        Kardex kardex = (Kardex) r.getModelAndView().getModel().get("kardex");
        assertEquals(0, kardex.getSaldoInicial());
        assertEquals(List.of(10, 15, 7, 5), kardex.getFilas().stream().map(FilaKardex::getSaldo).toList());
        assertEquals(15, kardex.getTotalEntradas());
        assertEquals(10, kardex.getTotalSalidas());
        assertEquals(5, kardex.getSaldoFinal());
        assertEquals(stock(p), kardex.getSaldoFinal(), "el kardex cuadra con el stock");

        String body = r.getResponse().getContentAsString();
        assertTrue(body.contains("SALDO INICIAL"));
        assertTrue(body.contains("TOTALES"));
    }

    @Test
    void kardexPorPeriodoUsaSaldoInicialAnterior() throws Exception {
        Long p = crearProducto("Azúcar", crearCategoria("Abarrotes"), 10, 3); // ENTRADA 10
        movimiento(p, "SALIDA", 4);                                            // saldo 6
        movimiento(p, "ENTRADA", 9);                                           // saldo 15
        moverFecha(p, 0, LocalDateTime.of(2026, 3, 1, 9, 0));
        moverFecha(p, 1, LocalDateTime.of(2026, 3, 20, 9, 0));
        moverFecha(p, 2, LocalDateTime.of(2026, 4, 5, 9, 0));

        MvcResult r = mvc.perform(get("/kardex").param("productoId", p.toString())
                .param("desde", "2026-03-15").param("hasta", "2026-03-31")).andReturn();
        Kardex kardex = (Kardex) r.getModelAndView().getModel().get("kardex");
        assertEquals(10, kardex.getSaldoInicial());
        assertEquals(1, kardex.getFilas().size());
        assertEquals(0, kardex.getTotalEntradas());
        assertEquals(4, kardex.getTotalSalidas());
        assertEquals(6, kardex.getSaldoFinal());
        assertEquals(LocalDate.of(2026, 3, 15), kardex.getDesde());
    }

    @Test
    void kardexDeProductoAntiguoIncluyeSaldoDeApertura() throws Exception {
        // Producto guardado como lo hacía la versión anterior: con stock y sin movimiento que lo respalde
        Categoria c = categorias.save(new Categoria("Antiguos", null));
        Producto antiguo = productos.save(new Producto("Producto antiguo", null, new BigDecimal("5.0"), 12, c));
        movimiento(antiguo.getId(), "SALIDA", 2);

        MvcResult r = mvc.perform(get("/kardex").param("productoId", antiguo.getId().toString())).andReturn();
        Kardex kardex = (Kardex) r.getModelAndView().getModel().get("kardex");
        assertEquals(12, kardex.getSaldoApertura());
        assertEquals(12, kardex.getSaldoInicial());
        assertEquals(10, kardex.getSaldoFinal());
        assertEquals(stock(antiguo.getId()), kardex.getSaldoFinal(), "el kardex cuadra con el stock");
        assertTrue(r.getResponse().getContentAsString().contains("antes de registrarse sus"));
    }

    @Test
    void kardexConErroresMuestraMensaje() throws Exception {
        assertTrue(html("/kardex?productoId=99999").contains("El producto solicitado no existe"));
        Long p = crearProducto("Sal", crearCategoria("Abarrotes"), 1, 0);
        assertTrue(html("/kardex?productoId=" + p + "&desde=2026-05-01&hasta=2026-04-01").contains("no puede ser posterior"));
        MvcResult excel = mvc.perform(get("/kardex/excel").param("productoId", "99999")).andReturn();
        assertEquals("/kardex", excel.getResponse().getRedirectedUrl());
    }

    // =================================================================== excel

    @Test
    void exportaKardexAExcel() throws Exception {
        Long p = crearProducto("Café Altomayo", crearCategoria("Bebidas"), 20, 5);
        movimiento(p, "SALIDA", 6);

        MvcResult r = mvc.perform(get("/kardex/excel").param("productoId", p.toString())).andReturn();
        assertEquals(200, r.getResponse().getStatus());
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", r.getResponse().getContentType());
        assertTrue(r.getResponse().getHeader("Content-Disposition").contains("kardex-cafe-altomayo-"));

        try (XSSFWorkbook libro = libro(r)) {
            Sheet hoja = libro.getSheet("Kardex");
            assertEquals("KardexTock", hoja.getRow(0).getCell(0).getStringCellValue(), "sin empresa configurada");
            assertTrue(filaCon(hoja, "Producto:").getCell(2).getStringCellValue().endsWith(" · Café Altomayo"));
            Row salida = hoja.getRow(filaCon(hoja, "SALDO INICIAL").getRowNum() + 2);
            assertEquals("SALIDA", salida.getCell(2).getStringCellValue());
            assertEquals("admin", salida.getCell(5).getStringCellValue());
            assertEquals(CellType.FORMULA, salida.getCell(8).getCellType(), "el saldo se puede revisar en Excel");
            assertEquals(14, (int) salida.getCell(8).getNumericCellValue());
            Row totales = filaCon(hoja, "TOTALES Y SALDO FINAL");
            assertEquals(20, (int) totales.getCell(6).getNumericCellValue());
            assertEquals(6, (int) totales.getCell(7).getNumericCellValue());
            assertEquals(14, (int) totales.getCell(8).getNumericCellValue());
            assertTrue(hoja.getFooter().getRight().contains("&P"), "páginas numeradas");
        }
    }

    @Test
    void elExcelDelKardexSinMovimientosConservaElSaldo() throws Exception {
        Long p = crearProducto("Fideos", crearCategoria("Abarrotes"), 9, 1);
        MvcResult r = mvc.perform(get("/kardex/excel").param("productoId", p.toString())
                .param("desde", LocalDate.now().plusDays(1).toString())).andReturn();
        try (XSSFWorkbook libro = libro(r)) {
            Sheet hoja = libro.getSheet("Kardex");
            assertNotNull(filaCon(hoja, "Sin movimientos en el período"));
            Row totales = filaCon(hoja, "TOTALES Y SALDO FINAL");
            assertEquals(0, (int) totales.getCell(6).getNumericCellValue());
            assertEquals(9, (int) totales.getCell(8).getNumericCellValue());
        }
    }

    @Test
    void exportaMovimientosFiltradosAExcel() throws Exception {
        Long c = crearCategoria("Abarrotes");
        Long p1 = crearProducto("Arroz", c, 10, 1);
        crearProducto("Azúcar", c, 5, 1);
        movimiento(p1, "SALIDA", 2);

        MvcResult r = mvc.perform(get("/movimientos/excel").param("tipo", "ENTRADA")).andReturn();
        assertEquals(200, r.getResponse().getStatus());
        try (XSSFWorkbook libro = libro(r)) {
            Sheet hoja = libro.getSheet("Movimientos");
            assertTrue(filaCon(hoja, "Filtros:").getCell(2).getStringCellValue().contains("Tipo: ENTRADA"));
            assertEquals("2", filaCon(hoja, "Registros:").getCell(2).getStringCellValue());
            Row totales = filaCon(hoja, "TOTALES");
            assertEquals(2, totales.getRowNum() - filaCon(hoja, "N°").getRowNum() - 1, "filas de datos");
            assertEquals(15, (int) totales.getCell(7).getNumericCellValue());
            assertEquals(0, (int) totales.getCell(8).getNumericCellValue());
        }
    }

    @Test
    void exportaInventarioConLosFiltrosDeLaLista() throws Exception {
        Long c = crearCategoria("Abarrotes");
        crearProducto("Arroz", c, 10, 1);
        crearProducto("Avena", c, 2, 5);
        crearProducto("Atún", c, 0, 5);
        crearProducto("Gaseosa", crearCategoria("Bebidas"), 50, 5);

        MvcResult r = mvc.perform(get("/productos/excel").param("categoriaId", c.toString())).andReturn();
        assertEquals(200, r.getResponse().getStatus());
        assertTrue(r.getResponse().getHeader("Content-Disposition").contains("inventario-"));
        try (XSSFWorkbook libro = libro(r)) {
            Sheet hoja = libro.getSheet("Inventario");
            assertEquals("Categoría: Abarrotes", filaCon(hoja, "Filtros:").getCell(2).getStringCellValue());
            int primera = filaCon(hoja, "N°").getRowNum() + 1;
            assertEquals("Arroz:Normal, Atún:Agotado, Avena:Crítico", java.util.stream.IntStream.range(primera, primera + 3)
                    .mapToObj(hoja::getRow)
                    .map(f -> f.getCell(2).getStringCellValue() + ":" + f.getCell(7).getStringCellValue())
                    .sorted().collect(java.util.stream.Collectors.joining(", ")));
            Row totales = filaCon(hoja, "TOTALES");
            assertEquals(primera + 3, totales.getRowNum(), "no incluye la categoría Bebidas");
            assertEquals(120.0, totales.getCell(11).getNumericCellValue(), 0.001);
        }

        MvcResult vacio = mvc.perform(get("/productos/excel").param("texto", "no existe")).andReturn();
        try (XSSFWorkbook libro = libro(vacio)) {
            assertNotNull(filaCon(libro.getSheet("Inventario"), "No hay productos con estos filtros"));
        }
    }

    private static XSSFWorkbook libro(MvcResult r) throws Exception {
        return new XSSFWorkbook(new ByteArrayInputStream(r.getResponse().getContentAsByteArray()));
    }

    /** Primera fila cuya primera celda es ese texto. */
    private static Row filaCon(Sheet hoja, String texto) {
        for (Row fila : hoja) {
            if (fila.getCell(0) != null && fila.getCell(0).getCellType() == CellType.STRING
                    && fila.getCell(0).getStringCellValue().equals(texto)) {
                return fila;
            }
        }
        throw new AssertionError("No hay una fila que empiece con \"" + texto + "\"");
    }

    // =========================================================== dashboard/UI

    @Test
    void dashboardMuestraIndicadoresYAlertas() throws Exception {
        Long c = crearCategoria("Abarrotes");
        crearProducto("Producto con stock", c, 50, 5);
        Long critico = crearProducto("Producto por agotarse", c, 3, 5);
        crearProducto("Producto agotado", c, 0, 5);

        MvcResult r = mvc.perform(get("/")).andReturn();
        ResumenDashboard resumen = (ResumenDashboard) r.getModelAndView().getModel().get("resumen");
        assertEquals(3, resumen.getTotalProductos());
        assertEquals(53, resumen.getUnidadesEnStock());
        assertEquals(0, new BigDecimal("530").compareTo(resumen.getValorInventario()));
        assertEquals(2, resumen.getTotalStockCritico());
        assertEquals(53, resumen.getEntradasHoy());
        assertEquals("Producto agotado", resumen.getProductosStockCritico().get(0).getNombre(), "el más urgente primero");

        String body = r.getResponse().getContentAsString();
        assertTrue(body.contains("Agotado"));
        assertTrue(body.contains("/movimientos/nuevo?productoId=" + critico + "&amp;tipo=ENTRADA"));
    }

    @Test
    void todasLasPantallasCarganSinErrores() throws Exception {
        // vacías
        for (String url : List.of("/", "/categorias", "/productos", "/proveedores", "/movimientos", "/kardex", "/conteos", "/productos/costos",
                "/categorias/nuevo", "/productos/nuevo", "/proveedores/nuevo", "/movimientos/nuevo")) {
            html(url);
        }
        // con datos
        Long c = crearCategoria("Abarrotes");
        Long p = crearProducto("Arroz", c, 5, 1);
        Long prov = crearProveedor("20123456786", "Proveedor SAC");
        html("/");
        html("/categorias/editar/" + c);
        html("/productos/editar/" + p);
        html("/proveedores/editar/" + prov);
        html("/proveedores");
        html("/movimientos");
        html("/kardex?productoId=" + p);
        html("/kardex?productoId=" + p + "&vista=valorizado");
        html("/productos/costos");
        String reponer = html("/movimientos/nuevo?productoId=" + p + "&tipo=ENTRADA");
        assertTrue(reponer.contains("value=\"" + p + "\" selected"), reponer);
        assertTrue(reponer.contains("value=\"ENTRADA\" selected"));
    }

    @Test
    void registrosInexistentesRedirigenConMensaje() throws Exception {
        for (String url : List.of("/productos/editar/99999", "/categorias/editar/99999", "/proveedores/editar/99999")) {
            MvcResult r = mvc.perform(get(url)).andReturn();
            assertEquals(302, r.getResponse().getStatus(), url);
            assertNotNull(r.getFlashMap().get("error"), url);
        }
        for (String url : List.of("/productos/eliminar/99999", "/categorias/eliminar/99999", "/proveedores/eliminar/99999")) {
            MvcResult r = mvc.perform(post(url)).andReturn();
            assertEquals(302, r.getResponse().getStatus(), url);
            assertNotNull(r.getFlashMap().get("error"), url);
        }
    }
}
