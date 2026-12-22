-- =====================================================================
-- KardexTock - V4: anulación de movimientos y conteo físico
-- =====================================================================

-- Un movimiento no se borra ni se edita: se anula con otro inverso que apunta a él.
ALTER TABLE movimientos ADD COLUMN anulado BIT DEFAULT 0 NOT NULL;
ALTER TABLE movimientos ADD COLUMN anula_a_id BIGINT;
ALTER TABLE movimientos ADD CONSTRAINT uk_movimientos_anula UNIQUE (anula_a_id);
ALTER TABLE movimientos ADD CONSTRAINT fk_movimientos_anula FOREIGN KEY (anula_a_id) REFERENCES movimientos (id);

CREATE TABLE conteos (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    alcance        VARCHAR(120) NOT NULL,
    estado         VARCHAR(10)  NOT NULL,
    fecha_apertura DATETIME(6)  NOT NULL,
    abierto_por    VARCHAR(50)  NOT NULL,
    fecha_cierre   DATETIME(6),
    cerrado_por    VARCHAR(50),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE conteo_detalles (
    id               BIGINT  NOT NULL AUTO_INCREMENT,
    conteo_id        BIGINT  NOT NULL,
    producto_id      BIGINT  NOT NULL,
    stock_apertura   INTEGER NOT NULL,
    cantidad_contada INTEGER,
    stock_cierre     INTEGER,
    PRIMARY KEY (id),
    CONSTRAINT uk_conteo_detalles_producto UNIQUE (conteo_id, producto_id),
    CONSTRAINT fk_conteo_detalles_conteo FOREIGN KEY (conteo_id) REFERENCES conteos (id),
    CONSTRAINT fk_conteo_detalles_producto FOREIGN KEY (producto_id) REFERENCES productos (id)
) ENGINE=InnoDB;
