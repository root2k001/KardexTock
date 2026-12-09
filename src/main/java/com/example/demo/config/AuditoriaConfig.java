package com.example.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.Optional;

/**
 * Auditoría con Spring Data JPA: llena los campos @CreatedBy (p. ej. quién registró
 * un movimiento) con el usuario que inició sesión.
 * <p>
 * El historial de versiones de los productos lo lleva Hibernate
 * Envers (ver la entidad Revision).
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditor")
public class AuditoriaConfig {

    @Bean
    public AuditorAware<String> auditor() {
        return () -> Optional.of(UsuarioActual.nombre());
    }
}
