package com.example.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Inicio de sesión y permisos de la aplicación web.
 * <ul>
 *   <li>ADMIN: acceso total.</li>
 *   <li>OPERADOR: consulta todo (dashboard, listas, kardex, Excel) registra movimientos y anota conteos físicos.</li>
 * </ul>
 * Los usuarios se guardan en la tabla "usuarios" (ver UsuarioDetailsService).
 */
@Configuration
@EnableWebSecurity
public class SeguridadConfig {

    /** Acciones que modifican el catálogo, los costos o corrigen el stock: solo ADMIN. */
    private static final String[] SOLO_ADMIN = {
            "/categorias/nuevo", "/categorias/guardar", "/categorias/editar/**", "/categorias/eliminar/**",
            "/productos/nuevo", "/productos/guardar", "/productos/editar/**", "/productos/eliminar/**",
            "/proveedores/nuevo", "/proveedores/guardar", "/proveedores/editar/**", "/proveedores/eliminar/**",
            "/importar/**", "/productos/costos/**", "/movimientos/anular/**",
            "/conteos/abrir", "/conteos/*/aprobar", "/conteos/*/cancelar",
    };

    /** Rutas públicas: la pantalla de login, los estilos y la página de error. */
    private static final String[] PUBLICAS = {"/login", "/css/**", "/favicon.ico", "/error"};

    /**
     * API REST (/api/**): HTTP Basic con los mismos usuarios, sin sesión ni cookies
     * (por eso no necesita token CSRF). Sin credenciales responde 401 en vez de
     * redirigir al login.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain filtroApi(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/productos").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/productos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/movimientos/*/anulacion").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/movimientos").hasAnyRole("ADMIN", "OPERADOR")
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /** Pantallas web: inicio de sesión con formulario. La documentación de la API también va aquí. */
    @Bean
    @Order(2)
    public SecurityFilterChain filtroWeb(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLICAS).permitAll()
                        .requestMatchers(SOLO_ADMIN).hasRole("ADMIN")
                        .requestMatchers("/movimientos/nuevo", "/movimientos/guardar").hasAnyRole("ADMIN", "OPERADOR")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/", false)
                        .permitAll())
                .logout(logout -> logout
                        .logoutSuccessUrl("/login?logout")
                        .permitAll());
        return http.build();
    }

    /** Las contraseñas se guardan cifradas con BCrypt. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
