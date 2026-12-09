package com.example.demo.service;

import com.example.demo.dto.FilaRechazada;
import com.example.demo.dto.ResultadoImportacion;
import com.example.demo.dto.TipoImportacion;
import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Producto;
import com.example.demo.model.Proveedor;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Importación masiva de productos y proveedores desde .xlsx o .csv.
 * <p>
 * Primero se valida cada fila (las mismas reglas que los formularios, más duplicados contra la
 * base y dentro del archivo). Las filas válidas se guardan juntas en una sola transacción; las
 * rechazadas se devuelven con su motivo para descargarlas, corregirlas y volver a subirlas.
 */
@Service
public class ImportacionService {

    private static final Logger log = LoggerFactory.getLogger(ImportacionService.class);

    /** Máximo de filas con datos por archivo. */
    public static final int MAX_FILAS = 2000;

    private static final int STOCK_MINIMO_POR_DEFECTO = 5;

    // Columna de la plantilla que corresponde a cada propiedad validada (para ordenar los motivos)
    private static final Map<String, Integer> COLUMNA_PRODUCTO =
            Map.of("nombre", 0, "descripcion", 1, "precio", 2, "stock", 3, "stockMinimo", 4);
    private static final Map<String, Integer> COLUMNA_PROVEEDOR =
            Map.of("ruc", 0, "razonSocial", 1, "direccion", 2, "telefono", 3, "email", 4);

    @Autowired
    private ProductoService productoService;

    @Autowired
    private ProveedorService proveedorService;

    @Autowired
    private CategoriaService categoriaService;

    @Autowired
    private CategoriaRepository categoriaRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private ProveedorRepository proveedorRepository;

    @Autowired
    private Validator validator;

    @Transactional
    public ResultadoImportacion importar(TipoImportacion tipo, String nombreArchivo, byte[] contenido) {
        List<LectorTabla.Fila> filas = LectorTabla.leer(nombreArchivo, contenido);
        if (filas.isEmpty()) {
            throw new NegocioException("El archivo no tiene filas para importar");
        }
        validarEncabezado(tipo, filas.get(0));
        List<LectorTabla.Fila> datos = filas.subList(1, filas.size()).stream()
                .filter(f -> !f.enBlanco()).toList();
        if (datos.isEmpty()) {
            throw new NegocioException("El archivo no tiene filas para importar (solo el encabezado)");
        }
        if (datos.size() > MAX_FILAS) {
            throw new NegocioException("El archivo tiene " + datos.size() + " filas y supera el máximo de "
                    + MAX_FILAS + " filas por importación. Divídalo en varios archivos");
        }

        ResultadoImportacion resultado = switch (tipo) {
            case PRODUCTOS -> importarProductos(nombreArchivo, datos);
            case PROVEEDORES -> importarProveedores(nombreArchivo, datos);
        };
        log.info("Importación de {} desde \"{}\": {} importadas, {} rechazadas", tipo.getRuta(), nombreArchivo,
                resultado.importadas(), resultado.rechazadas().size());
        return resultado;
    }

    private void validarEncabezado(TipoImportacion tipo, LectorTabla.Fila encabezado) {
        List<String> columnas = tipo.getColumnas();
        List<String> celdas = encabezado.celdas();
        boolean coincide = celdas.size() >= columnas.size();
        for (int i = 0; coincide && i < columnas.size(); i++) {
            coincide = clave(celdas.get(i)).equals(clave(columnas.get(i)));
        }
        if (!coincide) {
            throw new NegocioException("El archivo no tiene las columnas de la plantilla de "
                    + tipo.getTitulo().toLowerCase(Locale.ROOT) + ". La primera fila debe ser: "
                    + String.join(", ", columnas) + ". Descargue la plantilla y use esas columnas");
        }
    }

    // ---------- productos ----------

    private record ProductoAceptado(Producto producto, String categoria) {
    }

    private ResultadoImportacion importarProductos(String archivo, List<LectorTabla.Fila> datos) {
        Set<String> existentes = productoRepository.findAll().stream()
                .map(p -> clave(p.getNombre())).collect(Collectors.toCollection(HashSet::new));
        Map<String, Integer> enArchivo = new HashMap<>();
        List<ProductoAceptado> aceptados = new ArrayList<>();
        List<FilaRechazada> rechazadas = new ArrayList<>();

        for (LectorTabla.Fila fila : datos) {
            List<String> v = valores(fila, TipoImportacion.PRODUCTOS);
            TreeMap<Integer, List<String>> errores = new TreeMap<>();

            Producto producto = new Producto(v.get(0), vacioANulo(v.get(1)), null, 0, null);
            if (!v.get(2).isBlank()) {
                producto.setPrecio(decimal(v.get(2), "Precio", 2, errores));
            }
            if (!v.get(3).isBlank()) {
                producto.setStock(entero(v.get(3), "Stock inicial", 3, errores));
            }
            producto.setStockMinimo(v.get(4).isBlank() ? Integer.valueOf(STOCK_MINIMO_POR_DEFECTO)
                    : entero(v.get(4), "Stock mínimo", 4, errores));
            agregarViolaciones(validator.validate(producto), COLUMNA_PRODUCTO, errores);

            String categoria = v.get(5);
            if (categoria.isBlank()) {
                agregar(errores, 5, "La categoría es obligatoria");
            } else if (categoria.length() > 100) {
                agregar(errores, 5, "La categoría no puede superar los 100 caracteres");
            }

            List<String> motivos = aplanar(errores);
            String nombre = clave(producto.getNombre());
            if (!nombre.isEmpty() && existentes.contains(nombre)) {
                motivos.add("Ya existe un producto con este nombre");
            } else if (!nombre.isEmpty() && enArchivo.containsKey(nombre)) {
                motivos.add("El producto ya aparece en la fila " + enArchivo.get(nombre));
            }

            if (motivos.isEmpty()) {
                aceptados.add(new ProductoAceptado(producto, categoria));
                enArchivo.put(nombre, fila.numero());
            } else {
                rechazadas.add(new FilaRechazada(fila.numero(), v, String.join("; ", motivos)));
            }
        }

        // Guardar: las categorías se buscan por nombre (sin distinguir mayúsculas ni tildes) o se crean
        Map<String, Categoria> categorias = categoriaRepository.findAll().stream()
                .collect(Collectors.toMap(c -> clave(c.getNombre()), c -> c, (a, b) -> a));
        List<String> creadas = new ArrayList<>();
        for (ProductoAceptado aceptado : aceptados) {
            Categoria categoria = categorias.computeIfAbsent(clave(aceptado.categoria()), k -> {
                creadas.add(aceptado.categoria());
                return categoriaService.guardar(new Categoria(aceptado.categoria(), null));
            });
            aceptado.producto().setCategoria(categoria);
            productoService.guardar(aceptado.producto()); // el stock inicial se registra como ENTRADA
        }
        return new ResultadoImportacion(TipoImportacion.PRODUCTOS, archivo, aceptados.size(), rechazadas, creadas);
    }

    // ---------- proveedores ----------

    private ResultadoImportacion importarProveedores(String archivo, List<LectorTabla.Fila> datos) {
        Map<String, Integer> enArchivo = new HashMap<>();
        List<Proveedor> aceptados = new ArrayList<>();
        List<FilaRechazada> rechazadas = new ArrayList<>();

        for (LectorTabla.Fila fila : datos) {
            List<String> v = valores(fila, TipoImportacion.PROVEEDORES);
            Proveedor proveedor = new Proveedor(v.get(0), v.get(1));
            proveedor.setDireccion(vacioANulo(v.get(2)));
            proveedor.setTelefono(vacioANulo(v.get(3)));
            proveedor.setEmail(vacioANulo(v.get(4)));

            TreeMap<Integer, List<String>> errores = new TreeMap<>();
            agregarViolaciones(validator.validate(proveedor), COLUMNA_PROVEEDOR, errores);
            List<String> motivos = aplanar(errores);
            String ruc = proveedor.getRuc();
            if (!ruc.isBlank() && proveedorRepository.existsByRuc(ruc)) {
                motivos.add("Ya existe un proveedor con el RUC " + ruc);
            } else if (!ruc.isBlank() && enArchivo.containsKey(ruc)) {
                motivos.add("El RUC ya aparece en la fila " + enArchivo.get(ruc));
            }

            if (motivos.isEmpty()) {
                aceptados.add(proveedor);
                enArchivo.put(ruc, fila.numero());
            } else {
                rechazadas.add(new FilaRechazada(fila.numero(), v, String.join("; ", motivos)));
            }
        }
        aceptados.forEach(proveedorService::guardar);
        return new ResultadoImportacion(TipoImportacion.PROVEEDORES, archivo, aceptados.size(), rechazadas, List.of());
    }

    // ---------- lectura de valores ----------

    /** Valores de la fila en el orden de la plantilla: completa con "" y descarta columnas extra. */
    private static List<String> valores(LectorTabla.Fila fila, TipoImportacion tipo) {
        List<String> v = new ArrayList<>();
        for (int i = 0; i < tipo.getColumnas().size(); i++) {
            v.add(i < fila.celdas().size() ? fila.celdas().get(i).trim() : "");
        }
        return v;
    }

    /** Acepta "24.5", "24,50", "S/ 24.50" y "1,234.50" / "1.234,50" (el último separador es el decimal). */
    private static Double decimal(String texto, String columna, int indice, Map<Integer, List<String>> errores) {
        String t = texto.replaceAll("(?i)s/", "").replaceAll("[\\s\\u00A0]", "");
        if (t.contains(",") && t.contains(".")) {
            t = t.lastIndexOf(',') > t.lastIndexOf('.') ? t.replace(".", "").replace(',', '.') : t.replace(",", "");
        } else {
            t = t.replace(',', '.');
        }
        try {
            return new BigDecimal(t).doubleValue();
        } catch (NumberFormatException e) {
            agregar(errores, indice, columna + ": \"" + texto + "\" no es un número");
            return null;
        }
    }

    private static Integer entero(String texto, String columna, int indice, Map<Integer, List<String>> errores) {
        try {
            return new BigDecimal(texto.replaceAll("\\s", "")).stripTrailingZeros().intValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            agregar(errores, indice, columna + ": \"" + texto + "\" debe ser un número entero");
            return null;
        }
    }

    /**
     * Agrega los mensajes de Bean Validation (los mismos de los formularios), salvo los de columnas
     * que ya tienen un error de formato (p. ej. "Precio: \"abc\" no es un número").
     */
    private static <T> void agregarViolaciones(Set<ConstraintViolation<T>> violaciones,
                                               Map<String, Integer> columnas, Map<Integer, List<String>> errores) {
        Set<Integer> conErrorDeFormato = Set.copyOf(errores.keySet());
        for (ConstraintViolation<T> v : violaciones) {
            Integer indice = columnas.get(v.getPropertyPath().toString());
            if (indice != null && !conErrorDeFormato.contains(indice)) {
                agregar(errores, indice, v.getMessage());
            }
        }
        errores.values().forEach(lista -> lista.sort(null)); // orden estable dentro de una columna
    }

    private static void agregar(Map<Integer, List<String>> errores, int indice, String mensaje) {
        errores.computeIfAbsent(indice, k -> new ArrayList<>()).add(mensaje);
    }

    private static List<String> aplanar(TreeMap<Integer, List<String>> errores) {
        List<String> motivos = new ArrayList<>();
        errores.values().forEach(motivos::addAll);
        return motivos;
    }

    private static String vacioANulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto;
    }

    /** Para comparar nombres: sin tildes, sin mayúsculas y con espacios simples. */
    private static String clave(String texto) {
        if (texto == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    // ---------- archivos para descargar ----------

    /** Plantilla vacía: hoja de datos con el encabezado y una hoja con instrucciones. */
    public byte[] plantilla(TipoImportacion tipo) {
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Sheet hoja = libro.createSheet(tipo.getTitulo());
            encabezado(libro, hoja, tipo.getColumnas());

            Sheet ayuda = libro.createSheet("Instrucciones");
            List<String> lineas = instrucciones(tipo);
            for (int i = 0; i < lineas.size(); i++) {
                ayuda.createRow(i).createCell(0).setCellValue(lineas.get(i));
            }
            ayuda.setColumnWidth(0, 110 * 256);
            return escribir(libro);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Filas rechazadas con sus columnas originales más "Fila original" y "Motivo"; se puede corregir y volver a subir. */
    public byte[] reporteRechazadas(ResultadoImportacion resultado) {
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Sheet hoja = libro.createSheet("Rechazadas");
            List<String> columnas = new ArrayList<>(resultado.tipo().getColumnas());
            columnas.add("Fila original");
            columnas.add("Motivo");
            encabezado(libro, hoja, columnas);

            int n = resultado.tipo().getColumnas().size();
            int r = 1;
            for (FilaRechazada rechazada : resultado.rechazadas()) {
                Row fila = hoja.createRow(r++);
                for (int c = 0; c < n; c++) {
                    fila.createCell(c).setCellValue(rechazada.valores().get(c));
                }
                fila.createCell(n).setCellValue(rechazada.fila());
                fila.createCell(n + 1).setCellValue(rechazada.motivo());
            }
            hoja.setColumnWidth(n + 1, 80 * 256);
            return escribir(libro);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void encabezado(XSSFWorkbook libro, Sheet hoja, List<String> columnas) {
        Font negrita = libro.createFont();
        negrita.setBold(true);
        CellStyle estilo = libro.createCellStyle();
        estilo.setFont(negrita);
        estilo.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        estilo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        estilo.setBorderBottom(BorderStyle.THIN);

        Row fila = hoja.createRow(0);
        for (int c = 0; c < columnas.size(); c++) {
            Cell celda = fila.createCell(c);
            celda.setCellValue(columnas.get(c));
            celda.setCellStyle(estilo);
            hoja.setColumnWidth(c, Math.max(14, columnas.get(c).length() + 6) * 256);
        }
        hoja.createFreezePane(0, 1);
    }

    private static List<String> instrucciones(TipoImportacion tipo) {
        List<String> comun = List.of(
                "",
                "• No cambie ni reordene los títulos de la primera fila; escriba un registro por fila desde la fila 2.",
                "• Puede guardar como Excel (.xlsx) o CSV (separado por comas o por punto y coma).",
                "• Máximo " + MAX_FILAS + " filas por archivo. Las filas con errores no se importan: el sistema le",
                "  permite descargarlas con el motivo, corregirlas y volver a subir ese mismo archivo.");
        List<String> lineas = new ArrayList<>();
        if (tipo == TipoImportacion.PRODUCTOS) {
            lineas.add("IMPORTAR PRODUCTOS");
            lineas.add("• Nombre: obligatorio, máx. 150 caracteres. No puede repetirse ni existir ya en el sistema.");
            lineas.add("• Descripción: opcional, máx. 500 caracteres.");
            lineas.add("• Precio: obligatorio, mayor o igual a 0 (por ejemplo 24.50 o 24,50).");
            lineas.add("• Stock inicial: opcional (0 si se deja vacío). Se registra como una ENTRADA en el kardex.");
            lineas.add("• Stock mínimo: opcional (" + STOCK_MINIMO_POR_DEFECTO + " si se deja vacío).");
            lineas.add("• Categoría: obligatoria. Si no existe una con ese nombre, se crea.");
        } else {
            lineas.add("IMPORTAR PROVEEDORES");
            lineas.add("• RUC: obligatorio, 11 dígitos válidos. No puede repetirse ni existir ya en el sistema.");
            lineas.add("• Razón social: obligatoria, máx. 200 caracteres.");
            lineas.add("• Dirección (máx. 300), Teléfono (números, espacios y + ( ) -) y Correo: opcionales.");
        }
        lineas.addAll(comun);
        return lineas;
    }

    private static byte[] escribir(XSSFWorkbook libro) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        libro.write(salida);
        return salida.toByteArray();
    }
}
