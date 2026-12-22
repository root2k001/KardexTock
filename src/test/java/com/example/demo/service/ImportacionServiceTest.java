package com.example.demo.service;

import com.example.demo.dto.FilaRechazada;
import com.example.demo.dto.ResultadoImportacion;
import com.example.demo.dto.TipoImportacion;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.model.UnidadMedida;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Importación masiva de productos y proveedores desde .xlsx y .csv. */
@SpringBootTest
class ImportacionServiceTest {

    private static final Object[] ENCABEZADO_PRODUCTOS =
            {"Nombre", "Descripción", "Precio", "Stock inicial", "Stock mínimo", "Categoría"};
    private static final Object[] ENCABEZADO_PROVEEDORES =
            {"RUC", "Razón social", "Dirección", "Teléfono", "Correo"};

    @Autowired ImportacionService importacion;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired ProveedorRepository proveedores;
    @Autowired MovimientoRepository movimientos;
    Categoria abarrotes;

    @BeforeEach
    void setup() {
        movimientos.deleteAll();
        productos.deleteAll();
        proveedores.deleteAll();
        categorias.deleteAll();
        abarrotes = categorias.save(new Categoria("Abarrotes", null));
    }

    // ---------- utilidades ----------

    /** Arma un .xlsx: cada arreglo es una fila; String -> texto, Number -> número, null -> celda vacía. */
    static byte[] xlsx(Object[]... filas) throws IOException {
        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Datos");
            for (int r = 0; r < filas.length; r++) {
                Row fila = hoja.createRow(r);
                for (int c = 0; c < filas[r].length; c++) {
                    Object v = filas[r][c];
                    if (v instanceof Number n) {
                        fila.createCell(c).setCellValue(n.doubleValue());
                    } else if (v != null) {
                        fila.createCell(c).setCellValue(v.toString());
                    }
                }
            }
            libro.write(salida);
            return salida.toByteArray();
        }
    }

    static List<List<String>> leerXlsx(byte[] contenido) throws IOException {
        List<List<String>> filas = new ArrayList<>();
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(contenido))) {
            for (Row fila : libro.getSheetAt(0)) {
                List<String> celdas = new ArrayList<>();
                for (int c = 0; c < fila.getLastCellNum(); c++) {
                    celdas.add(fila.getCell(c) == null ? "" : new org.apache.poi.ss.usermodel.DataFormatter().formatCellValue(fila.getCell(c)));
                }
                filas.add(celdas);
            }
        }
        return filas;
    }

    private Producto producto(String nombre) {
        return productos.findAll().stream().filter(p -> p.getNombre().equals(nombre)).findFirst().orElseThrow();
    }

    private static String motivo(ResultadoImportacion r, int fila) {
        return r.rechazadas().stream().filter(f -> f.fila() == fila).map(FilaRechazada::motivo)
                .findFirst().orElse("(la fila " + fila + " no fue rechazada)");
    }

    // ---------- productos ----------

    @Test
    void importaProductosYRegistraElStockInicialComoEntrada() throws IOException {
        byte[] archivo = xlsx(ENCABEZADO_PRODUCTOS,
                new Object[]{"Arroz Costeño 5kg", "Bolsa", 24.5, 10, 3, "abarrotes"},  // categoría existente
                new Object[]{"Lejía Clorox 1L", null, "6,90", null, null, "Limpieza"}); // categoría nueva

        ResultadoImportacion r = importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", archivo);

        assertEquals(2, r.importadas());
        assertTrue(r.rechazadas().isEmpty(), () -> r.rechazadas().toString());
        assertEquals(List.of("Limpieza"), r.categoriasCreadas());
        assertEquals(2, categorias.count());

        Producto arroz = producto("Arroz Costeño 5kg");
        assertEquals(10, arroz.getStock());
        assertEquals(3, arroz.getStockMinimo());
        assertEquals(0, new BigDecimal("24.5").compareTo(arroz.getPrecio()));
        assertEquals(abarrotes.getId(), arroz.getCategoria().getId());
        List<Movimiento> deArroz = movimientos.findByProducto(arroz);
        assertEquals(1, deArroz.size());
        assertEquals(TipoMovimiento.ENTRADA, deArroz.get(0).getTipo());
        assertEquals(10, deArroz.get(0).getCantidad());

        Producto lejia = producto("Lejía Clorox 1L");
        assertEquals(0, lejia.getStock());
        assertEquals(5, lejia.getStockMinimo()); // valor por defecto
        assertEquals(0, new BigDecimal("6.9").compareTo(lejia.getPrecio()));
    }

    @Test
    void rechazaLasFilasInvalidasConSuMotivoEImportaLasDemas() throws IOException {
        productos.save(new Producto("Azúcar Rubia 1kg", null, new BigDecimal("4.2"), 0, abarrotes));
        byte[] archivo = xlsx(ENCABEZADO_PRODUCTOS,
                new Object[]{"Aceite Primor 1L", null, 9.9, 0, 5, "Abarrotes"},     // fila 2: válida
                new Object[]{"", null, 3, 0, 5, "Abarrotes"},                       // fila 3
                new Object[]{"Fideos Don Vittorio", null, "abc", 0, 5, "Abarrotes"}, // fila 4
                new Object[]{"Sal de mesa", null, 1.5, -2, "2.5", "Abarrotes"},     // fila 5
                new Object[]{"Leche Gloria", null, 4, 0, 5, null},                  // fila 6
                new Object[]{"ACEITE PRIMOR 1L", null, 9.9, 0, 5, "Abarrotes"},     // fila 7
                new Object[]{"azúcar rubia 1kg", null, 4.2, 0, 5, "Abarrotes"});    // fila 8

        ResultadoImportacion r = importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", archivo);

        assertEquals(1, r.importadas());
        assertEquals(6, r.rechazadas().size());
        assertTrue(motivo(r, 3).contains("El nombre es obligatorio"), motivo(r, 3));
        assertTrue(motivo(r, 4).contains("Precio: \"abc\" no es un número"), motivo(r, 4));
        assertTrue(motivo(r, 5).contains("El stock no puede ser negativo"), motivo(r, 5));
        assertTrue(motivo(r, 5).contains("Stock mínimo: \"2.5\" debe ser un número entero"), motivo(r, 5));
        assertTrue(motivo(r, 6).contains("La categoría es obligatoria"), motivo(r, 6));
        assertTrue(motivo(r, 7).contains("El producto ya aparece en la fila 2"), motivo(r, 7));
        assertTrue(motivo(r, 8).contains("Ya existe un producto con este nombre"), motivo(r, 8));
        assertEquals(List.of("", "", "3", "0", "5", "Abarrotes", "", "", ""), r.rechazadas().get(0).valores());
        assertEquals(2, productos.count()); // Azúcar + Aceite
    }

    @Test
    void siNingunaFilaEsValidaNoSeGuardaNadaNiSeCreanCategorias() throws IOException {
        byte[] archivo = xlsx(ENCABEZADO_PRODUCTOS, new Object[]{"Detergente Ace", null, "gratis", 0, 5, "Limpieza"});

        ResultadoImportacion r = importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", archivo);

        assertEquals(0, r.importadas());
        assertEquals(1, r.rechazadas().size());
        assertTrue(r.categoriasCreadas().isEmpty());
        assertEquals(0, productos.count());
        assertEquals(1, categorias.count());
    }

    @Test
    void omiteLasFilasEnBlanco() throws IOException {
        byte[] archivo = xlsx(ENCABEZADO_PRODUCTOS,
                new Object[]{null, null, null, null, null, null},
                new Object[]{"Atún Florida", null, 5.5, 0, 5, "Abarrotes"},
                new Object[]{"  ", "", null, null, null, " "});

        ResultadoImportacion r = importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", archivo);

        assertEquals(1, r.importadas());
        assertTrue(r.rechazadas().isEmpty(), () -> r.rechazadas().toString());
    }

    @Test
    void leeCsvDeExcelConPuntoYComaYTildesEnWindows1252() {
        String csv = "Nombre;Descripción;Precio;Stock inicial;Stock mínimo;Categoría\r\n"
                + "Café Altomayo;\"Molido; 250 g\";12,50;4;2;Bebidas\r\n";

        ResultadoImportacion r = importacion.importar(TipoImportacion.PRODUCTOS, "productos.csv",
                csv.getBytes(Charset.forName("windows-1252")));

        assertEquals(1, r.importadas(), () -> r.rechazadas().toString());
        Producto cafe = producto("Café Altomayo");
        assertEquals("Molido; 250 g", cafe.getDescripcion());
        assertEquals(0, new BigDecimal("12.5").compareTo(cafe.getPrecio()));
        Categoria bebidas = categorias.findAll().stream().filter(c -> c.getNombre().equals("Bebidas")).findFirst().orElseThrow();
        assertEquals(bebidas.getId(), cafe.getCategoria().getId());
    }

    @Test
    void leeCsvUtf8ConBomComasYComillasEscapadas() {
        String csv = "﻿Nombre,Descripción,Precio,Stock inicial,Stock mínimo,Categoría\n"
                + "\"Galleta \"\"Soda\"\" Field\",,1.20,,,Abarrotes\n";

        ResultadoImportacion r = importacion.importar(TipoImportacion.PRODUCTOS, "productos.CSV",
                csv.getBytes(StandardCharsets.UTF_8));

        assertEquals(1, r.importadas(), () -> r.rechazadas().toString());
        assertEquals(0, new BigDecimal("1.2").compareTo(producto("Galleta \"Soda\" Field").getPrecio()));
    }

    // ---------- proveedores ----------

    @Test
    void importaProveedoresYRechazaRucInvalidoDuplicadoOCorreoMalo() throws IOException {
        proveedores.save(new Proveedor("20600112393", "Distribuidora Norte SAC"));
        byte[] archivo = xlsx(ENCABEZADO_PROVEEDORES,
                new Object[]{20100070970L, "Gloria S.A.", "Av. República de Panamá 2461", "01 470-7170", "ventas@gloria.com.pe"},
                new Object[]{"20100070971", "RUC con dígito malo", null, null, null},
                new Object[]{"20600112393", "Ya registrado", null, null, null},
                new Object[]{"20100070970", "Repetido en el archivo", null, null, null},
                new Object[]{"20512345671", "Correo malo SAC", null, null, "no-es-correo"},
                new Object[]{"20487654320", "Alicorp S.A.A.", null, "(01) 315-0800", null});

        ResultadoImportacion r = importacion.importar(TipoImportacion.PROVEEDORES, "proveedores.xlsx", archivo);

        assertEquals(2, r.importadas(), () -> r.rechazadas().toString());
        assertTrue(motivo(r, 3).contains("RUC"), motivo(r, 3));
        assertTrue(motivo(r, 4).contains("Ya existe un proveedor con el RUC 20600112393"), motivo(r, 4));
        assertTrue(motivo(r, 5).contains("El RUC ya aparece en la fila 2"), motivo(r, 5));
        assertTrue(motivo(r, 6).contains("Ingrese un correo electrónico válido"), motivo(r, 6));
        assertTrue(proveedores.existsByRuc("20100070970")); // leído de una celda numérica
        assertEquals(3, proveedores.count());
    }

    // ---------- errores del archivo completo ----------

    @Test
    void rechazaArchivosQueNoSePuedenImportar() throws IOException {
        assertMensaje("Formato no soportado", () -> importacion.importar(TipoImportacion.PRODUCTOS, "productos.pdf", new byte[]{1, 2}));
        assertMensaje("El archivo está vacío", () -> importacion.importar(TipoImportacion.PRODUCTOS, "productos.csv", new byte[0]));
        assertMensaje("No se pudo leer el archivo Excel", () -> importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", "no es excel".getBytes()));
        byte[] soloEncabezado = xlsx(ENCABEZADO_PRODUCTOS);
        assertMensaje("no tiene filas para importar", () -> importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", soloEncabezado));
        byte[] deProveedores = xlsx(ENCABEZADO_PROVEEDORES, new Object[]{"20100070970", "Gloria S.A.", null, null, null});
        assertMensaje("no tiene las columnas de la plantilla de productos",
                () -> importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", deProveedores));
    }

    @Test
    void rechazaArchivosConDemasiadasFilas() {
        StringBuilder csv = new StringBuilder("Nombre,Descripción,Precio,Stock inicial,Stock mínimo,Categoría\n");
        for (int i = 0; i <= ImportacionService.MAX_FILAS; i++) {
            csv.append("Producto ").append(i).append(",,1,0,5,Abarrotes\n");
        }
        assertMensaje("supera el máximo de " + ImportacionService.MAX_FILAS + " filas",
                () -> importacion.importar(TipoImportacion.PRODUCTOS, "productos.csv", csv.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(0, productos.count());
    }

    private static void assertMensaje(String esperado, org.junit.jupiter.api.function.Executable accion) {
        NegocioException e = assertThrows(NegocioException.class, accion);
        assertTrue(e.getMessage().contains(esperado), e.getMessage());
    }

    // ---------- columnas opcionales ----------

    @Test
    void importaCodigoUnidadYCostoSiElArchivoTraeEsasColumnas() throws IOException {
        byte[] archivo = xlsx(TipoImportacion.PRODUCTOS.getTodas().toArray(),
                new Object[]{"Arroz a granel", null, 5, 20, 3, "Abarrotes", "arr-01", "kilogramo", "3.5"},
                new Object[]{"Leche Gloria", null, 4, 0, 5, "Abarrotes", null, null, null},
                new Object[]{"Código repetido", null, 4, 0, 5, "Abarrotes", "ARR-01", null, null},
                new Object[]{"Unidad rara", null, 4, 0, 5, "Abarrotes", null, "puñado", "gratis"});

        ResultadoImportacion r = importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", archivo);

        assertEquals(2, r.importadas(), () -> r.rechazadas().toString());
        Producto arroz = producto("Arroz a granel");
        assertEquals("ARR-01", arroz.getCodigo());
        assertEquals(UnidadMedida.KILOGRAMO, arroz.getUnidadMedida());
        assertEquals(0, new BigDecimal("70").compareTo(arroz.getValorStock()));
        assertNotNull(producto("Leche Gloria").getCodigo());
        assertTrue(motivo(r, 4).contains("El código ya aparece en la fila 2"), motivo(r, 4));
        assertTrue(motivo(r, 5).contains("\"puñado\" no es una unidad conocida"), motivo(r, 5));
        assertTrue(motivo(r, 5).contains("Costo unitario: \"gratis\" no es un número"), motivo(r, 5));
    }

    @Test
    void unaColumnaOpcionalFueraDeLugarSeAvisaEnVezDeIgnorarse() throws IOException {
        byte[] archivo = xlsx(new Object[]{"Nombre", "Descripción", "Precio", "Stock inicial", "Stock mínimo", "Categoría", "Costo unitario"},
                new Object[]{"Arroz", null, 5, 20, 3, "Abarrotes", 3.5});
        assertMensaje("La columna \"Costo unitario\" no está en su lugar",
                () -> importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx", archivo));
    }

    // ---------- plantilla y reporte de rechazadas ----------

    @Test
    void laPlantillaTraeLasColumnasDeCadaTipo() throws IOException {
        assertEquals(TipoImportacion.PRODUCTOS.getTodas(),
                leerXlsx(importacion.plantilla(TipoImportacion.PRODUCTOS)).get(0));
        assertEquals(List.of(ENCABEZADO_PROVEEDORES).stream().map(Object::toString).toList(),
                leerXlsx(importacion.plantilla(TipoImportacion.PROVEEDORES)).get(0));
    }

    @Test
    void elReporteDeRechazadasSeCorrigeYSeVuelveAImportar() throws IOException {
        ResultadoImportacion primera = importacion.importar(TipoImportacion.PRODUCTOS, "productos.xlsx",
                xlsx(ENCABEZADO_PRODUCTOS, new Object[]{"Vinagre Venturo", null, "S/ uno", 0, 5, "Abarrotes"}));
        assertEquals(1, primera.rechazadas().size());

        List<List<String>> reporte = leerXlsx(importacion.reporteRechazadas(primera));
        assertEquals(List.of("Nombre", "Descripción", "Precio", "Stock inicial", "Stock mínimo", "Categoría",
                "Código", "Unidad", "Costo unitario", "Fila original", "Motivo"), reporte.get(0));
        assertEquals("Vinagre Venturo", reporte.get(1).get(0));
        assertEquals("2", reporte.get(1).get(9));
        assertTrue(reporte.get(1).get(10).contains("Precio"), reporte.get(1).get(10));

        // El usuario corrige el precio en el mismo archivo y lo vuelve a subir (las columnas extra se ignoran)
        Object[] corregida = reporte.get(1).toArray();
        corregida[2] = "S/ 3.80";
        ResultadoImportacion segunda = importacion.importar(TipoImportacion.PRODUCTOS, "rechazadas.xlsx",
                xlsx(reporte.get(0).toArray(), corregida));

        assertEquals(1, segunda.importadas(), () -> segunda.rechazadas().toString());
        assertEquals(0, new BigDecimal("3.8").compareTo(producto("Vinagre Venturo").getPrecio()));
    }
}
