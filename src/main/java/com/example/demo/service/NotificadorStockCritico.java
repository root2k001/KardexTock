package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Arrays;

/**
 * Envía un correo cuando un producto llega a su stock mínimo.
 * <p>
 * Está desactivado por defecto ({@code kardextock.alertas.correo.habilitado=false}) y necesita un
 * servidor de correo configurado con {@code spring.mail.*}. El aviso sale solo después de que el
 * movimiento se guarda en la base de datos; si el envío falla, el movimiento no se deshace
 * (el error queda en el log).
 */
@Component
public class NotificadorStockCritico {

    private static final Logger log = LoggerFactory.getLogger(NotificadorStockCritico.class);

    private final ObjectProvider<JavaMailSender> correo;
    private final boolean habilitado;
    private final String[] destinatarios;
    private final String remitente;

    public NotificadorStockCritico(ObjectProvider<JavaMailSender> correo,
                                   @Value("${kardextock.alertas.correo.habilitado:false}") boolean habilitado,
                                   @Value("${kardextock.alertas.correo.destinatarios:}") String destinatarios,
                                   @Value("${kardextock.alertas.correo.remitente:}") String remitente) {
        this.correo = correo;
        this.habilitado = habilitado;
        this.destinatarios = destinatarios == null ? new String[0]
                : Arrays.stream(destinatarios.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                        .toArray(String[]::new);
        this.remitente = remitente == null || remitente.isBlank() ? null : remitente.trim();
    }

    /** Se ejecuta al confirmarse la transacción del movimiento (AFTER_COMMIT). */
    @TransactionalEventListener
    public void avisar(StockCriticoEvento evento) {
        if (!habilitado) {
            return;
        }
        if (destinatarios.length == 0) {
            log.warn("Alerta de stock crítico de \"{}\" sin enviar: no hay destinatarios configurados "
                    + "(kardextock.alertas.correo.destinatarios)", evento.producto());
            return;
        }
        JavaMailSender sender = correo.getIfAvailable();
        if (sender == null) {
            log.warn("Alerta de stock crítico de \"{}\" sin enviar: falta configurar el servidor de correo "
                    + "(spring.mail.host)", evento.producto());
            return;
        }

        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setTo(destinatarios);
        if (remitente != null) {
            mensaje.setFrom(remitente);
        }
        mensaje.setSubject("[KardexTock] Stock crítico: " + evento.producto());
        mensaje.setText("""
                El producto "%s" (id %d) llegó a su stock mínimo.

                Stock actual: %d u.
                Stock mínimo: %d u.
                Registró la salida: %s

                Registre una entrada para reponerlo.
                """.formatted(evento.producto(), evento.productoId(), evento.stock(), evento.stockMinimo(),
                evento.registradoPor()));
        try {
            sender.send(mensaje);
            log.info("Alerta de stock crítico enviada: \"{}\" (id {}) quedó en {} u.; destinatarios {}",
                    evento.producto(), evento.productoId(), evento.stock(), destinatarios.length);
        } catch (MailException e) {
            log.error("No se pudo enviar la alerta de stock crítico de \"{}\" (id {})",
                    evento.producto(), evento.productoId(), e);
        }
    }
}
