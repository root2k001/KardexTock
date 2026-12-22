package com.example.demo.service;

import com.example.demo.dto.ResumenDashboard;
import com.example.demo.dto.TendenciaMensual;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.repository.ProveedorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private CategoriaRepository categoriaRepository;

    @Autowired
    private ProveedorRepository proveedorRepository;

    @Autowired
    private MovimientoRepository movimientoRepository;

    @Transactional(readOnly = true)
    public ResumenDashboard obtenerResumen() {
        LocalDateTime inicioDeHoy = LocalDate.now().atStartOfDay();
        return new ResumenDashboard(
                productoRepository.count(),
                categoriaRepository.count(),
                proveedorRepository.count(),
                productoRepository.sumarUnidades(),
                productoRepository.calcularValorInventario(),
                productoRepository.calcularValorAlCosto(),
                productoRepository.contarSinCosto(),
                movimientoRepository.sumarCantidadDesde(TipoMovimiento.ENTRADA, inicioDeHoy),
                movimientoRepository.sumarCantidadDesde(TipoMovimiento.SALIDA, inicioDeHoy),
                productoRepository.findEnStockCritico(),
                movimientoRepository.findTop8ByOrderByFechaDescIdDesc());
    }

    /**
     * Unidades que entraron y salieron en cada uno de los últimos {@code meses} meses,
     * terminando en {@code ultimoMes} (inclusive). Los meses sin movimientos van en 0.
     */
    @Transactional(readOnly = true)
    public TendenciaMensual tendenciaMensual(YearMonth ultimoMes, int meses) {
        YearMonth primerMes = ultimoMes.minusMonths(meses - 1L);
        Map<YearMonth, long[]> totales = new LinkedHashMap<>(); // [entradas, salidas] por mes
        for (int i = 0; i < meses; i++) {
            totales.put(primerMes.plusMonths(i), new long[2]);
        }

        List<Object[]> filas = movimientoRepository.sumarPorMes(
                primerMes.atDay(1).atStartOfDay(), ultimoMes.plusMonths(1).atDay(1).atStartOfDay());
        for (Object[] fila : filas) {
            YearMonth mes = YearMonth.of(((Number) fila[0]).intValue(), ((Number) fila[1]).intValue());
            long[] delMes = totales.get(mes);
            if (delMes != null) {
                delMes[fila[2] == TipoMovimiento.ENTRADA ? 0 : 1] += ((Number) fila[3]).longValue();
            }
        }

        List<String> etiquetas = new ArrayList<>();
        List<Long> entradas = new ArrayList<>();
        List<Long> salidas = new ArrayList<>();
        totales.forEach((mes, valores) -> {
            etiquetas.add(MESES[mes.getMonthValue() - 1] + " " + mes.getYear());
            entradas.add(valores[0]);
            salidas.add(valores[1]);
        });
        return new TendenciaMensual(etiquetas, entradas, salidas);
    }

    private static final String[] MESES = {"ene", "feb", "mar", "abr", "may", "jun",
            "jul", "ago", "sep", "oct", "nov", "dic"};
}
