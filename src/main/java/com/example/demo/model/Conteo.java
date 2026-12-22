package com.example.demo.model;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Conteo físico: compara lo que hay en el almacén con el stock del sistema. */
@Entity
@Table(name = "conteos")
public class Conteo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Qué se cuenta: "Todos los productos" o "Categoría: Bebidas". */
    @Column(nullable = false, length = 120)
    private String alcance;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private EstadoConteo estado = EstadoConteo.ABIERTO;

    @Column(name = "fecha_apertura", nullable = false)
    private LocalDateTime fechaApertura;

    @Column(name = "abierto_por", nullable = false, length = 50)
    private String abiertoPor;

    @Column(name = "fecha_cierre")
    private LocalDateTime fechaCierre;

    @Column(name = "cerrado_por", length = 50)
    private String cerradoPor;

    @OneToMany(mappedBy = "conteo", cascade = CascadeType.ALL)
    private List<ConteoDetalle> detalles = new ArrayList<>();

    protected Conteo() {
    }

    public Conteo(String alcance, String abiertoPor) {
        this.alcance = alcance;
        this.abiertoPor = abiertoPor;
        this.fechaApertura = LocalDateTime.now();
    }

    public void agregar(Producto producto) {
        detalles.add(new ConteoDetalle(this, producto));
    }

    public void cerrar(EstadoConteo estadoFinal, String usuario) {
        this.estado = estadoFinal;
        this.cerradoPor = usuario;
        this.fechaCierre = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getAlcance() {
        return alcance;
    }

    public EstadoConteo getEstado() {
        return estado;
    }

    public boolean isAbierto() {
        return estado == EstadoConteo.ABIERTO;
    }

    public LocalDateTime getFechaApertura() {
        return fechaApertura;
    }

    public String getAbiertoPor() {
        return abiertoPor;
    }

    public LocalDateTime getFechaCierre() {
        return fechaCierre;
    }

    public String getCerradoPor() {
        return cerradoPor;
    }

    public List<ConteoDetalle> getDetalles() {
        return detalles;
    }
}
