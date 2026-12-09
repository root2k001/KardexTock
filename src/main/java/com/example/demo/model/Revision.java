package com.example.demo.model;

import jakarta.persistence.*;
import org.hibernate.envers.RevisionEntity;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;

/**
 * Una revisión de auditoría (Hibernate Envers): cada vez que se crea, modifica o elimina
 * un producto se guarda una revisión con la fecha y el usuario.
 * Las versiones del producto quedan en la tabla productos_aud.
 */
@Entity
@Table(name = "revisiones")
@RevisionEntity(RevisionListenerUsuario.class)
public class Revision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @RevisionNumber
    private Long id;

    /** Momento del cambio en milisegundos (época Unix). */
    @RevisionTimestamp
    @Column(nullable = false)
    private long timestamp;

    @Column(length = 50, nullable = false)
    private String usuario;

    public Long getId() {
        return id;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getUsuario() {
        return usuario;
    }

    public void setUsuario(String usuario) {
        this.usuario = usuario;
    }
}
