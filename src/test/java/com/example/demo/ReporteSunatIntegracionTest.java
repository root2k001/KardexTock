package com.example.demo;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoDocumento;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.TipoOperacion;
import com.example.demo.model.UnidadMedida;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.service.KardexService;
import com.example.demo.service.MovimientoService;
import com.example.demo.service.ProductoService;
import com.example.demo.service.ReporteExcelService;
import com.example.demo.service.ReporteSunatService;
import com.example.demo.service.excel.LibroSunat.Formato;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static com.example.demo.model.TipoMovimiento.ENTRADA;
import static com.example.demo.model.TipoMovimiento.SALIDA;
import static org.junit.jupiter.api.Assertions.*;

/** Contenido de los formatos 12.1 y 13.1 y del kardex valorizado en Excel (todo se lee de las fórmulas ya calculadas). */
@SpringBootTest(properties = {
        "kardextock.empresa.razon-social=Comercial Demo S.A.C.",
        "kardextock.empresa.ruc=20000000001"})
class ReporteSunatIntegracionTest {

    private static final YearMonth ENERO = YearMonth.of(2026, 1);
    private static final YearMonth FEBRERO = YearMonth.of(2026, 2);

    @Autowired JdbcTemplate jdbc;
    @Autowired CategoriaRepository categorias;
    @Autowired MovimientoRepository movimientos;
    @Autowired ProductoService productoService;
    @Autowired MovimientoService movimientoService;
    @Autowired KardexService kardexService;
    @Autowired ReporteSunatService sunat;
    @Autowired ReporteExcelService excel;
    Categoria abarrotes;

    @BeforeEach
    void setup() {
        BaseDeDatosDePrueba.vaciar(jdbc);
        abarrotes = categorias.save(new Categoria("Abarrotes", null));
    }

    @AfterEach
    void limpiar() {
        BaseDeDatosDePrueba.vaciar(jdbc);
    }

    private Long crear(String codigo, String nombre) {
        Producto p = new Producto(nombre, null, new BigDecimal("20"), 0, abarrotes);
        p.setCodigo(codigo);
        p.setUnidadMedida(UnidadMedida.KILOGRAMO);
        return productoService.guardar(p).getId();
    }

    private void mover(Long productoId, TipoMovimiento tipo, TipoOperacion operacion, int cantidad, String costo, String fecha) {
        Producto p = new Producto();
        p.setId(productoId);
        Movimiento m = new Movimiento(p, tipo, cantidad, null);
        m.setOperacion(operacion);
        m.setCostoUnitario(costo == null ? null : new BigDecimal(costo));
        m.setDocTipo(TipoDocumento.FACTURA);
        m.setDocSerie("F001");
        m.setDocNumero(String.valueOf(cantidad));
        Movimiento guardado = movimientoService.registrarMovimiento(m);
        guardado.setFecha(LocalDateTime.parse(fecha + "T10:00:00"));
        movimientos.save(guardado);
    }

    /** Compra 100 a 10 y 50 a 13, y vende 60 en enero; vende 30 en febrero. */
    private Long arrozConDosMeses() {
        Long id = crear("ARR-01", "Arroz extra");
        mover(id, ENTRADA, TipoOperacion.COMPRA, 100, "10", "2026-01-05");
        mover(id, ENTRADA, TipoOperacion.COMPRA, 50, "13", "2026-01-10");
        mover(id, SALIDA, TipoOperacion.VENTA, 60, null, "2026-01-20");
        mover(id, SALIDA, TipoOperacion.VENTA, 30, null, "2026-02-03");
        return id;
    }

    private static XSSFWorkbook abrir(byte[] archivo) throws Exception {
        return new XSSFWorkbook(new ByteArrayInputStream(archivo));
    }

    private static Row fila(Sheet hoja, String texto) {
        return filas(hoja, texto).get(0);
    }

    private static List<Row> filas(Sheet hoja, String texto) {
        List<Row> encontradas = new ArrayList<>();
        for (Row f : hoja) {
            if (f.getCell(0) != null && f.getCell(0).getCellType() == CellType.STRING && f.getCell(0).getStringCellValue().equals(texto)) {
                encontradas.add(f);
            }
        }
        assertFalse(encontradas.isEmpty(), "No hay una fila que empiece con " + texto);
        return encontradas;
    }

    private static double n(Row fila, int columna) {
        return fila.getCell(columna).getNumericCellValue();
    }

    @Test
    void elFormatoValorizadoTraeLaCabeceraLosCodigosYLosTotales() throws Exception {
        Long id = arrozConDosMeses();
        try (XSSFWorkbook libro = abrir(sunat.generar(Formato.VALORIZADO, ENERO, id))) {
            Sheet hoja = libro.getSheet("Formato 13.1");
            assertEquals("20000000001", fila(hoja, "RUC:").getCell(3).getStringCellValue());
            assertEquals("COMERCIAL DEMO S.A.C.", fila(hoja, "RAZÓN SOCIAL:").getCell(3).getStringCellValue().toUpperCase());
            assertEquals("ENERO DE 2026", fila(hoja, "PERÍODO:").getCell(3).getStringCellValue());
            assertEquals("ARR-01", fila(hoja, "CÓDIGO DE LA EXISTENCIA:").getCell(3).getStringCellValue());
            assertTrue(fila(hoja, "UNIDAD DE MEDIDA (TABLA 6):").getCell(3).getStringCellValue().startsWith("KGM"));
            assertEquals("PROMEDIO PONDERADO", fila(hoja, "MÉTODO DE VALUACIÓN:").getCell(3).getStringCellValue());

            Row venta = fila(hoja, "20/01/2026");
            assertEquals("01", venta.getCell(1).getStringCellValue(), "tabla 10: factura");
            assertEquals("F001", venta.getCell(2).getStringCellValue());
            assertEquals("01", venta.getCell(4).getStringCellValue(), "tabla 12: venta");
            assertEquals(60, n(venta, 8));
            assertEquals(660, n(venta, 10), 0.001);
            assertEquals(90, n(venta, 11));
            assertEquals(11, n(venta, 12), 0.0001);
            assertEquals(CellType.FORMULA, venta.getCell(13).getCellType());
            assertEquals(990, n(venta, 13), 0.001);

            Row totales = fila(hoja, "TOTALES");
            assertEquals(150, n(totales, 5));
            assertEquals(1650, n(totales, 7), 0.001);
            assertEquals(60, n(totales, 8));
            assertEquals(990, n(totales, 13), 0.001);
        }
    }

    @Test
    void elSaldoFinalDeUnMesEsElInicialDelSiguiente() throws Exception {
        Long id = arrozConDosMeses();
        try (XSSFWorkbook libro = abrir(sunat.generar(Formato.VALORIZADO, FEBRERO, id))) {
            Sheet hoja = libro.getSheetAt(0);
            Row inicial = fila(hoja, "01/02/2026");
            assertEquals("16", inicial.getCell(4).getStringCellValue(), "tabla 12: saldo inicial");
            assertEquals(90, n(inicial, 5));
            assertEquals(990, n(inicial, 7), 0.001);
            Row totales = fila(hoja, "TOTALES");
            assertEquals(60, n(totales, 11));
            assertEquals(660, n(totales, 13), 0.001);
        }
        try (XSSFWorkbook libro = abrir(sunat.generar(Formato.UNIDADES, YearMonth.of(2026, 3), id))) {
            Sheet hoja = libro.getSheet("Formato 12.1");
            assertNotNull(fila(hoja, "SIN OPERACIONES"));
            assertEquals(60, n(fila(hoja, "TOTALES"), 7));
        }
    }

    @Test
    void todosLosProductosVanEnBloquesConUnResumenQueCuadra() throws Exception {
        arrozConDosMeses();
        Long azucar = crear("AZU-01", "Azúcar");
        mover(azucar, ENTRADA, TipoOperacion.COMPRA, 10, "4", "2026-01-08");
        crear("SAL-01", "Sal sin movimientos");

        try (XSSFWorkbook libro = abrir(sunat.generar(Formato.VALORIZADO, ENERO, null))) {
            Sheet hoja = libro.getSheet("Formato 13.1");
            assertEquals(2, filas(hoja, "TOTALES").size(), "sin los productos que no tuvieron saldo ni movimientos");
            assertEquals(1, hoja.getRowBreaks().length, "cada producto en su página");
            Sheet resumen = libro.getSheet("Resumen");
            assertEquals(990, n(fila(resumen, "ARR-01"), 6), 0.001);
            assertEquals(40, n(fila(resumen, "AZU-01"), 6), 0.001);
            assertEquals(1030, n(fila(resumen, "VALOR TOTAL DEL INVENTARIO"), 6), 0.001);
        }
    }

    @Test
    void elValorizadoNoSeGeneraConCostosDesconocidosPeroElDeUnidadesSi() throws Exception {
        Long id = crear("SAL-01", "Sal");
        mover(id, ENTRADA, TipoOperacion.OTROS, 10, null, "2026-01-08");
        NegocioException e = assertThrows(NegocioException.class, () -> sunat.generar(Formato.VALORIZADO, ENERO, null));
        assertTrue(e.getMessage().endsWith("en Sal"), e.getMessage());
        try (XSSFWorkbook libro = abrir(sunat.generar(Formato.UNIDADES, ENERO, null))) {
            assertEquals(10, n(fila(libro.getSheetAt(0), "TOTALES"), 7));
        }
    }

    @Test
    void rechazaMesesFuturosOSinDatos() {
        assertThrows(NegocioException.class, () -> sunat.generar(Formato.UNIDADES, YearMonth.now().plusMonths(1), null));
        assertThrows(NegocioException.class, () -> sunat.generar(Formato.UNIDADES, ENERO, null));
    }

    @Test
    void elKardexValorizadoEnExcelCuadraConElProducto() throws Exception {
        Long id = arrozConDosMeses();
        try (XSSFWorkbook libro = abrir(excel.generarKardexValorizado(kardexService.generar(id, null, null)))) {
            Sheet hoja = libro.getSheet("Kardex valorizado");
            Row totales = fila(hoja, "TOTALES Y SALDO FINAL");
            assertEquals(1650, n(totales, 7), 0.001);
            assertEquals(990, n(totales, 10), 0.001);
            assertEquals(60, n(totales, 11));
            assertEquals(11, n(totales, 12), 0.0001);
            assertEquals(productoService.buscarPorId(id).getValorStock().doubleValue(), n(totales, 13), 0.001);
        }
    }
}
