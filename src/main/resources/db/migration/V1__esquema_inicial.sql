-- =====================================================================
-- KardexTock - V1: esquema inicial (MySQL 8)
-- Tablas del catálogo, movimientos, usuarios y auditoría (Envers).
-- Si la base ya existía (creada por Hibernate con ddl-auto=update), Flyway la marca como
-- versión 1 sin ejecutar este script (spring.flyway.baseline-on-migrate=true).
-- =====================================================================

CREATE TABLE categorias (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    nombre      VARCHAR(100) NOT NULL,
    descripcion VARCHAR(255),
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE proveedores (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    ruc          VARCHAR(11)  NOT NULL,
    razon_social VARCHAR(200) NOT NULL,
    direccion    VARCHAR(300),
    telefono     VARCHAR(20),
    email        VARCHAR(150),
    PRIMARY KEY (id),
    CONSTRAINT uk_proveedores_ruc UNIQUE (ruc)
) ENGINE=InnoDB;

CREATE TABLE productos (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    nombre       VARCHAR(150) NOT NULL,
    descripcion  VARCHAR(500),
    precio       FLOAT(53)    NOT NULL,
    stock        INTEGER      NOT NULL,
    stock_minimo INTEGER      DEFAULT 5 NOT NULL,
    categoria_id BIGINT       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_productos_categoria FOREIGN KEY (categoria_id) REFERENCES categorias (id)
) ENGINE=InnoDB;

CREATE TABLE movimientos (
    id             BIGINT                    NOT NULL AUTO_INCREMENT,
    tipo           ENUM ('ENTRADA','SALIDA') NOT NULL,
    cantidad       INTEGER                   NOT NULL,
    fecha          DATETIME(6)               NOT NULL,
    observacion    VARCHAR(500),
    producto_id    BIGINT                    NOT NULL,
    proveedor_id   BIGINT,
    registrado_por VARCHAR(50),
    PRIMARY KEY (id),
    CONSTRAINT fk_movimientos_producto FOREIGN KEY (producto_id) REFERENCES productos (id),
    CONSTRAINT fk_movimientos_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedores (id)
) ENGINE=InnoDB;

CREATE TABLE usuarios (
    id              BIGINT                     NOT NULL AUTO_INCREMENT,
    username        VARCHAR(50)                NOT NULL,
    password        VARCHAR(100)               NOT NULL,
    nombre_completo VARCHAR(100)               NOT NULL,
    rol             ENUM ('ADMIN','OPERADOR')  NOT NULL,
    activo          BIT                        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_usuarios_username UNIQUE (username)
) ENGINE=InnoDB;

-- Auditoría: una fila por cada cambio confirmado, con el usuario que lo hizo
CREATE TABLE revisiones (
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    timestamp BIGINT      NOT NULL,
    usuario   VARCHAR(50) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;

-- Historial de productos (el stock no se audita: su historia completa está en el kárdex)
CREATE TABLE productos_aud (
    id           BIGINT  NOT NULL,
    rev          BIGINT  NOT NULL,
    revtype      TINYINT,
    nombre       VARCHAR(150),
    descripcion  VARCHAR(500),
    precio       FLOAT(53),
    stock_minimo INTEGER,
    categoria_id BIGINT,
    PRIMARY KEY (id, rev),
    CONSTRAINT fk_productos_aud_revision FOREIGN KEY (rev) REFERENCES revisiones (id)
) ENGINE=InnoDB;
