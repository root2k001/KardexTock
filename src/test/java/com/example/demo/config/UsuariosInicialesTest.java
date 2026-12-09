package com.example.demo.config;

import com.example.demo.model.Rol;
import com.example.demo.model.Usuario;
import com.example.demo.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UsuariosInicialesTest {

    final UsuarioRepository repositorio = mock(UsuarioRepository.class);
    final PasswordEncoder encoder = new BCryptPasswordEncoder(4); // costo bajo: solo para que la prueba sea rápida

    private List<Usuario> guardados() {
        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorio, atLeast(0)).save(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void noCreaNadaSiYaHayUsuarios() {
        when(repositorio.count()).thenReturn(3L);

        new UsuariosIniciales(repositorio, encoder, "clave-admin", "clave-op").run(null);

        verify(repositorio, never()).save(any());
    }

    @Test
    void creaAdminYOperadorConLasClavesConfiguradas() {
        when(repositorio.count()).thenReturn(0L);

        new UsuariosIniciales(repositorio, encoder, "clave-admin", "clave-op").run(null);

        List<Usuario> usuarios = guardados();
        assertEquals(2, usuarios.size());
        Usuario admin = usuarios.get(0);
        Usuario operador = usuarios.get(1);
        assertEquals("admin", admin.getUsername());
        assertEquals(Rol.ADMIN, admin.getRol());
        assertTrue(encoder.matches("clave-admin", admin.getPassword()), "guardada cifrada");
        assertEquals("operador", operador.getUsername());
        assertEquals(Rol.OPERADOR, operador.getRol());
        assertTrue(encoder.matches("clave-op", operador.getPassword()));
        assertTrue(admin.isActivo() && operador.isActivo());
    }

    @Test
    void sinClaveConfiguradaNoUsaUnaClaveVaciaNiPredecible() {
        when(repositorio.count()).thenReturn(0L);

        new UsuariosIniciales(repositorio, encoder, "", "   ").run(null);

        List<Usuario> usuarios = guardados();
        assertEquals(2, usuarios.size());
        for (Usuario u : usuarios) {
            for (String predecible : List.of("", "   ", "admin", "operador", "password", "123456")) {
                assertFalse(encoder.matches(predecible, u.getPassword()), u.getUsername() + " con clave " + predecible);
            }
        }
        assertNotEquals(usuarios.get(0).getPassword(), usuarios.get(1).getPassword());
    }
}
