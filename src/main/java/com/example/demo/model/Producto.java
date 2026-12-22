package com.example.demo.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.math.BigDecimal;
import java.util.Locale;

@Audited
@Entity
@Table(name = "productos")
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Código interno (SKU). Si se deja vacío al crear, el sistema genera uno: P00001. */
    @Size(max = 30, message = "El código no puede superar los 30 caracteres")
    @Column(unique = true, length = 30)
    private String codigo;

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 150, message = "El nombre no puede superar los 150 caracteres")
    @Column(nullable = false, length = 150)
    private String nombre;

    @Size(max = 500, message = "La descripción no puede superar los 500 caracteres")
    @Column(length = 500)
    private String descripcion;

    @NotNull(message = "El precio es obligatorio")
    @PositiveOrZero(message = "El precio no puede ser negativo")
    @Digits(integer = 10, fraction = 2, message = "El precio admite como máximo 10 enteros y 2 decimales")
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precio;

    /**
     * Stock actual. Solo debe cambiar mediante movimientos (ver MovimientoService).
     * En el formulario de creación se usa como "stock inicial", que se registra
     * como un movimiento de ENTRADA.
     */
    @NotAudited // el stock cambia con cada movimiento; su historial es el kardex
    @PositiveOrZero(message = "El stock no puede ser negativo")
    @Column(nullable = false)
    private Integer stock = 0;

    /** Límite de alerta: si el stock es menor o igual, el producto está en stock crítico. */
    @NotNull(message = "El stock mínimo es obligatorio")
    @PositiveOrZero(message = "El stock mínimo no puede ser negativo")
    @ColumnDefault("5")
    @Column(name = "stock_minimo", nullable = false)
    private Integer stockMinimo = 5;

    @NotNull(message = "Seleccione la unidad de medida")
    @ColumnDefault("'NIU'")
    @Column(name = "unidad_medida", nullable = false, length = 5)
    private UnidadMedida unidadMedida = UnidadMedida.UNIDAD;

    @NotNull(message = "Seleccione el tipo de existencia")
    @ColumnDefault("'01'")
    @Column(name = "tipo_existencia", nullable = false, length = 2)
    private TipoExistencia tipoExistencia = TipoExistencia.MERCADERIAS;

    /** Costo promedio ponderado; null si todavía no se registró ningún costo. Lo calcula Costeo. */
    @NotAudited // igual que el stock, su historia está en el kardex
    @Column(name = "costo_promedio", precision = 18, scale = 6)
    private BigDecimal costoPromedio;

    /** Valor del stock al costo; null si el stock actual no tiene costo. Lo calcula Costeo. */
    @NotAudited
    @Column(name = "valor_stock", precision = 18, scale = 2)
    private BigDecimal valorStock;

    /** Solo al crear: costo de cada unidad del stock inicial (opcional). No se guarda en esta tabla. */
    @Transient
    @PositiveOrZero(message = "El costo no puede ser negativo")
    @Digits(integer = 10, fraction = 6, message = "El costo admite como máximo 6 decimales")
    private BigDecimal costoInicial;

    @NotNull(message = "Seleccione una categoría")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id", nullable = false)
    // El historial guarda el id de la categoría; el nombre se lee de la tabla actual
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    private Categoria categoria;

    // Nota: no se mapea la lista de movimientos aquí a propósito. Con
    // cascade = ALL + orphanRemoval, al editar el producto desde el formulario
    // Hibernate borraba todo su historial de movimientos. Para consultar los
    // movimientos de un producto se usa MovimientoRepository.

    // Constructores
    public Producto() {
    }

    public Producto(String nombre, String descripcion, BigDecimal precio, Integer stock, Categoria categoria) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.precio = precio;
        this.stock = stock;
        this.categoria = categoria;
    }

    // Getters y Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public BigDecimal getPrecio() {
        return precio;
    }

    public void setPrecio(BigDecimal precio) {
        this.precio = precio;
    }

    public String getCodigo() {
        return codigo;
    }

    /** Sin espacios alrededor y en mayúsculas; vacío equivale a no tener código. */
    public void setCodigo(String codigo) {
        this.codigo = codigo == null || codigo.isBlank() ? null : codigo.trim().toUpperCase(Locale.ROOT);
    }

    public UnidadMedida getUnidadMedida() {
        return unidadMedida;
    }

    public void setUnidadMedida(UnidadMedida unidadMedida) {
        this.unidadMedida = unidadMedida;
    }

    public TipoExistencia getTipoExistencia() {
        return tipoExistencia;
    }

    public void setTipoExistencia(TipoExistencia tipoExistencia) {
        this.tipoExistencia = tipoExistencia;
    }

    public BigDecimal getCostoPromedio() {
        return costoPromedio;
    }

    public void setCostoPromedio(BigDecimal costoPromedio) {
        this.costoPromedio = costoPromedio;
    }

    public BigDecimal getValorStock() {
        return valorStock;
    }

    public void setValorStock(BigDecimal valorStock) {
        this.valorStock = valorStock;
    }

    public BigDecimal getCostoInicial() {
        return costoInicial;
    }

    public void setCostoInicial(BigDecimal costoInicial) {
        this.costoInicial = costoInicial;
    }

    /** true si hay unidades en stock cuyo costo no se conoce. */
    public boolean isSinCosto() {
        return stock != null && stock > 0 && valorStock == null;
    }

    public Integer getStock() {
        return stock;
    }

    public void setStock(Integer stock) {
        this.stock = stock;
    }

    public Integer getStockMinimo() {
        return stockMinimo;
    }

    public void setStockMinimo(Integer stockMinimo) {
        this.stockMinimo = stockMinimo;
    }

    /** true si el stock está en el nivel de alerta (stock <= stock mínimo). */
    public boolean isStockBajo() {
        return stock != null && stockMinimo != null && stock <= stockMinimo;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public void setCategoria(Categoria categoria) {
        this.categoria = categoria;
    }

    @Override
    public String toString() {
        return nombre;
    }
}
