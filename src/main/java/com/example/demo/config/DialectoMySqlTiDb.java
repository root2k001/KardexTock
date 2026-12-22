package com.example.demo.config;

import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.RowLockStrategy;
import org.hibernate.dialect.lock.internal.MySQLLockingSupport;
import org.hibernate.dialect.lock.spi.LockingSupport;

/**
 * Dialecto de MySQL que también funciona en TiDB (la base de datos de la nube).
 * <p>
 * Para bloquear filas, Hibernate escribe en MySQL 8 {@code FOR UPDATE OF p1_0}, con el alias de la tabla,
 * y TiDB responde "Table 'p1_0' doesn't exist". Aquí se usa {@code FOR UPDATE} a secas, que ambos
 * entienden y que bloquea lo mismo, porque los bloqueos de la aplicación leen una sola tabla.
 */
public class DialectoMySqlTiDb extends MySQLDialect {

    private static final LockingSupport BLOQUEO_SIN_ALIAS = new MySQLLockingSupport() {
        @Override
        public RowLockStrategy getWriteRowLockStrategy() {
            return RowLockStrategy.NONE;
        }
    };

    @Override
    public LockingSupport getLockingSupport() {
        return BLOQUEO_SIN_ALIAS;
    }
}
