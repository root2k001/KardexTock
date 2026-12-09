package com.example.demo.config;

import com.example.demo.model.Rol;
import com.example.demo.model.Usuario;
import com.example.demo.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * La primera vez que arranca la aplicación (tabla "usuarios" vacía) crea dos usuarios:
 * "admin" (ADMIN) y "operador" (OPERADOR).
 * <p>
 * Sus contraseñas se toman de ADMIN_PASSWORD y OPERADOR_PASSWORD (archivo .env o variables
 * de entorno). Si no están definidas se genera una contraseña aleatoria y se muestra una
 * sola vez en el log de arranque.
 */
@Component
public class UsuariosIniciales implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UsuariosIniciales.class);
    private static final String CARACTERES = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final String claveAdmin;
    private final String claveOperador;
    private final SecureRandom aleatorio = new SecureRandom();

    public UsuariosIniciales(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
                             @Value("${kardextock.admin.password:}") String claveAdmin,
                             @Value("${kardextock.operador.password:}") String claveOperador) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.claveAdmin = claveAdmin;
        this.claveOperador = claveOperador;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarioRepository.count() > 0) {
            return;
        }
        crear("admin", "Administrador", Rol.ADMIN, claveAdmin, "ADMIN_PASSWORD");
        crear("operador", "Operador de almacén", Rol.OPERADOR, claveOperador, "OPERADOR_PASSWORD");
    }

    private void crear(String username, String nombre, Rol rol, String claveConfigurada, String variable) {
        String clave = claveConfigurada;
        if (clave == null || clave.isBlank()) {
            clave = generarClave();
            log.warn("No se definió {}: se creó el usuario \"{}\" con la contraseña generada {} "
                    + "(guárdala; no se volverá a mostrar)", variable, username, clave);
        } else {
            log.info("Se creó el usuario inicial \"{}\" ({})", username, rol);
        }
        usuarioRepository.save(new Usuario(username, passwordEncoder.encode(clave), nombre, rol));
    }

    private String generarClave() {
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 14; i++) {
            sb.append(CARACTERES.charAt(aleatorio.nextInt(CARACTERES.length())));
        }
        return sb.toString();
    }
}
