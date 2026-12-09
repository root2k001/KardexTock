package com.example.demo.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class NotificadorStockCriticoTest {

    private final JavaMailSender correo = mock(JavaMailSender.class);
    private final StockCriticoEvento evento = new StockCriticoEvento(7L, "Aceite Primor 1L", 4, 5, "operador");

    private ObjectProvider<JavaMailSender> con(JavaMailSender sender) {
        Map<String, Object> beans = sender == null ? Map.of() : Map.of("correo", sender);
        return new StaticListableBeanFactory(beans).getBeanProvider(JavaMailSender.class);
    }

    @Test
    void desactivadoNoEnviaNada() {
        new NotificadorStockCritico(con(correo), false, "almacen@ejemplo.com", "").avisar(evento);
        verifyNoInteractions(correo);
    }

    @Test
    void sinServidorDeCorreoConfiguradoNoFalla() {
        NotificadorStockCritico n = new NotificadorStockCritico(con(null), true, "almacen@ejemplo.com", "");
        assertDoesNotThrow(() -> n.avisar(evento));
    }

    @Test
    void sinDestinatariosNoEnviaNada() {
        new NotificadorStockCritico(con(correo), true, " , ", "").avisar(evento);
        verifyNoInteractions(correo);
    }

    @Test
    void sinRemitenteUsaElDelServidorYLimpiaLosDestinatarios() {
        new NotificadorStockCritico(con(correo), true, " almacen@ejemplo.com ,, ", " ").avisar(evento);

        org.mockito.ArgumentCaptor<SimpleMailMessage> m = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correo).send(m.capture());
        assertArrayEquals(new String[]{"almacen@ejemplo.com"}, m.getValue().getTo());
        assertNull(m.getValue().getFrom());
    }

    @Test
    void elCorreoNombraAlUsuarioQueRegistroElMovimiento() {
        new NotificadorStockCritico(con(correo), true, "almacen@ejemplo.com", "").avisar(evento);
        verify(correo).send(org.mockito.ArgumentMatchers.<SimpleMailMessage>argThat(
                m -> m.getText().contains("Registró la salida: operador")));
    }

    @Test
    void ignoraUnaListaDeDestinatariosNula() {
        assertDoesNotThrow(() -> new NotificadorStockCritico(con(correo), true, null, null).avisar(evento));
        verify(correo, org.mockito.Mockito.never()).send(any(SimpleMailMessage.class));
    }
}
