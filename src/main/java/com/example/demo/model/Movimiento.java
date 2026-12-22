package com.example.demo.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.ColumnDefault;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "movimientos")
public class Movimiento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "Seleccione un producto")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    /** Proveedor de la mercadería. Opcional y solo aplica a las ENTRADAS. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proveedor_id")
    private Proveedor proveedor;

    @NotNull(message = "Seleccione el tipo de movimiento")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoMovimiento tipo;

    @NotNull(message = "La cantidad es obligatoria")
    @Positive(message = "La cantidad debe ser mayor que cero")
    @Column(nullable = false)
    private Integer cantidad;

    @Column(nullable = false)
    private LocalDateTime fecha;

    @Size(max = 500, message = "La observación no puede superar los 500 caracteres")
    @Column(length = 500)
    private String observacion;

    /** Usuario que registró el movimiento ("sistema" si no había sesión iniciada). */
    @CreatedBy
    @Column(name = "registrado_por", length = 50, updatable = false)
    private String registradoPor;

    /** Motivo del movimiento. Si no se indica, el servicio usa OTROS. */
    @ColumnDefault("'99'")
    @Column(name = "tipo_operacion", nullable = false, length = 2)
    private TipoOperacion operacion = TipoOperacion.OTROS;

    // Documento que sustenta el movimiento (opcional)

    @Column(name = "doc_tipo", length = 2)
    private TipoDocumento docTipo;

    @Size(max = 10, message = "La serie no puede superar los 10 caracteres")
    @Column(name = "doc_serie", length = 10)
    private String docSerie;

    @Size(max = 20, message = "El número no puede superar los 20 caracteres")
    @Column(name = "doc_numero", length = 20)
    private String docNumero;

    @PastOrPresent(message = "La fecha del documento no puede ser futura")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Column(name = "doc_fecha")
    private LocalDate docFecha;

    // Costos: null si no se conocen (ver Costeo)

    @PositiveOrZero(message = "El costo no puede ser negativo")
    @Digits(integer = 10, fraction = 6, message = "El costo admite como máximo 6 decimales")
    @Column(name = "costo_unitario", precision = 18, scale = 6)
    private BigDecimal costoUnitario;

    @Column(name = "costo_total", precision = 18, scale = 2)
    private BigDecimal costoTotal;

    /** Valor del stock del producto después de este movimiento. */
    @Column(name = "saldo_valor", precision = 18, scale = 2)
    private BigDecimal saldoValor;

    /** true si otro movimiento anuló este. */
    @ColumnDefault("0")
    @Column(nullable = false)
    private boolean anulado;

    /** Movimiento que este anula; null en los movimientos normales. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anula_a_id")
    private Movimiento anulaA;

    // Constructores
    public Movimiento() {
    }

    public Movimiento(Producto producto, TipoMovimiento tipo, Integer cantidad, String observacion) {
        this.producto = producto;
        this.tipo = tipo;
        this.cantidad = cantidad;
        this.fecha = LocalDateTime.now();
        this.observacion = observacion;
    }

    // Callback para asignar fecha automáticamente antes de persistir
    @PrePersist
    public void prePersist() {
        if (this.fecha == null) {
            this.fecha = LocalDateTime.now();
        }
    }

    // Getters y Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Producto getProducto() {
        return producto;
    }

    public void setProducto(Producto producto) {
        this.producto = producto;
    }

    public Proveedor getProveedor() {
        return proveedor;
    }

    public void setProveedor(Proveedor proveedor) {
        this.proveedor = proveedor;
    }

    public TipoMovimiento getTipo() {
        return tipo;
    }

    public void setTipo(TipoMovimiento tipo) {
        this.tipo = tipo;
    }

    public Integer getCantidad() {
        return cantidad;
    }

    public void setCantidad(Integer cantidad) {
        this.cantidad = cantidad;
    }

    public LocalDateTime getFecha() {
        return fecha;
    }

    public void setFecha(LocalDateTime fecha) {
        this.fecha = fecha;
    }

    public String getObservacion() {
        return observacion;
    }

    public TipoOperacion getOperacion() {
        return operacion;
    }

    public void setOperacion(TipoOperacion operacion) {
        this.operacion = operacion;
    }

    public TipoDocumento getDocTipo() {
        return docTipo;
    }

    public void setDocTipo(TipoDocumento docTipo) {
        this.docTipo = docTipo;
    }

    public String getDocSerie() {
        return docSerie;
    }

    public void setDocSerie(String docSerie) {
        this.docSerie = limpio(docSerie);
    }

    public String getDocNumero() {
        return docNumero;
    }

    public void setDocNumero(String docNumero) {
        this.docNumero = limpio(docNumero);
    }

    public LocalDate getDocFecha() {
        return docFecha;
    }

    public void setDocFecha(LocalDate docFecha) {
        this.docFecha = docFecha;
    }

    /** "Factura F001-123", o null si no se registró ningún documento. */
    public String getDocumento() {
        String numero = Stream.of(docSerie, docNumero).filter(Objects::nonNull).collect(Collectors.joining("-"));
        String documento = Stream.of(docTipo == null ? "" : docTipo.getNombre(), numero)
                .filter(s -> !s.isEmpty()).collect(Collectors.joining(" "));
        return documento.isEmpty() ? null : documento;
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim().toUpperCase();
    }

    public BigDecimal getCostoUnitario() {
        return costoUnitario;
    }

    public void setCostoUnitario(BigDecimal costoUnitario) {
        this.costoUnitario = costoUnitario;
    }

    public BigDecimal getCostoTotal() {
        return costoTotal;
    }

    public void setCostoTotal(BigDecimal costoTotal) {
        this.costoTotal = costoTotal;
    }

    public BigDecimal getSaldoValor() {
        return saldoValor;
    }

    public void setSaldoValor(BigDecimal saldoValor) {
        this.saldoValor = saldoValor;
    }

    public boolean isAnulado() {
        return anulado;
    }

    public void setAnulado(boolean anulado) {
        this.anulado = anulado;
    }

    public Movimiento getAnulaA() {
        return anulaA;
    }

    public void setAnulaA(Movimiento anulaA) {
        this.anulaA = anulaA;
    }

    /** true si este movimiento existe solo para anular otro. */
    public boolean isAnulacion() {
        return anulaA != null;
    }

    public String getRegistradoPor() {
        return registradoPor;
    }

    public void setRegistradoPor(String registradoPor) {
        this.registradoPor = registradoPor;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }
}
