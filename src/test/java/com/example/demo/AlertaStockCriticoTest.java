package com.example.demo;

import com.example.demo.exception.NegocioException;
import com.example.demo.model.Categoria;
import com.example.demo.model.Movimiento;
import com.example.demo.model.Producto;
import com.example.demo.model.TipoMovimiento;
import com.example.demo.repository.CategoriaRepository;
import com.example.demo.repository.MovimientoRepository;
import com.example.demo.repository.ProductoRepository;
import com.example.demo.service.MovimientoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Correo de alerta cuando un movimiento deja un producto en su stock mínimo o por debajo. */
@SpringBootTest(properties = {
        "kardextock.alertas.correo.habilitado=true",
        "kardextock.alertas.correo.destinatarios=almacen@ejemplo.com, jefe@ejemplo.com",
        "kardextock.alertas.correo.remitente=kardextock@ejemplo.com"})
@ExtendWith(OutputCaptureExtension.class)
class AlertaStockCriticoTest {

    @MockitoBean JavaMailSender correo;
    @Autowired MovimientoService movimientoService;
    @Autowired CategoriaRepository categorias;
    @Autowired ProductoRepository productos;
    @Autowired MovimientoRepository movimientos;
    @Autowired PlatformTransactionManager transacciones;
    Producto aceite; // stock 10, mínimo 5

    @BeforeEach
    void setup() {
        movimientos.deleteAll();
        productos.deleteAll();
        categorias.deleteAll();
        aceite = productos.save(new Producto("Aceite Primor 1L", null, new BigDecimal("9.9"), 10,
                categorias.save(new Categoria("Abarrotes", null))));
    }

    private Movimiento registrar(TipoMovimiento tipo, int cantidad) {
        return movimientoService.registrarMovimiento(new Movimiento(aceite, tipo, cantidad, null));
    }

    @Test
    void salidaQueLlegaAlMinimoEnviaUnCorreoALosDestinatarios() {
        registrar(TipoMovimiento.SALIDA, 5); // 10 -> 5 (= mínimo)

        ArgumentCaptor<SimpleMailMessage> enviado = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correo).send(enviado.capture());
        SimpleMailMessage m = enviado.getValue();
        assertArrayEquals(new String[]{"almacen@ejemplo.com", "jefe@ejemplo.com"}, m.getTo());
        assertEquals("kardextock@ejemplo.com", m.getFrom());
        assertEquals("[KardexTock] Stock crítico: Aceite Primor 1L", m.getSubject());
        assertTrue(m.getText().contains("Stock actual: 5 u."), m.getText());
        assertTrue(m.getText().contains("Stock mínimo: 5 u."), m.getText());
    }

    @Test
    void salidaQueNoLlegaAlMinimoNoEnviaNada() {
        registrar(TipoMovimiento.SALIDA, 4); // 10 -> 6
        verifyNoInteractions(correo);
    }

    @Test
    void siYaEstabaEnStockCriticoNoRepiteElAviso() {
        registrar(TipoMovimiento.SALIDA, 6); // 10 -> 4: avisa
        registrar(TipoMovimiento.SALIDA, 1); // 4 -> 3: ya estaba en crítico
        verify(correo, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void entradaNoEnviaAunqueElProductoSigaEnCritico() {
        registrar(TipoMovimiento.SALIDA, 8); // 10 -> 2: avisa
        registrar(TipoMovimiento.ENTRADA, 1); // 2 -> 3: sigue en crítico, sin aviso
        verify(correo, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void salidaRechazadaPorStockInsuficienteNoEnvia() {
        assertThrows(NegocioException.class, () -> registrar(TipoMovimiento.SALIDA, 11));
        verifyNoInteractions(correo);
    }

    @Test
    void soloSeAvisaCuandoElMovimientoSeConfirmaEnLaBaseDeDatos() {
        new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
            registrar(TipoMovimiento.SALIDA, 7);
            estado.setRollbackOnly(); // la transacción se deshace: no hubo movimiento
        });
        verifyNoInteractions(correo);
        assertEquals(10, productos.findById(aceite.getId()).orElseThrow().getStock());
    }

    @Test
    void siElServidorDeCorreoFallaElMovimientoQuedaRegistradoYSeAnotaElError(CapturedOutput salida) {
        doThrow(new MailSendException("servidor SMTP caído")).when(correo).send(any(SimpleMailMessage.class));

        Movimiento m = registrar(TipoMovimiento.SALIDA, 6); // no debe lanzar

        assertTrue(movimientos.existsById(m.getId()));
        assertEquals(4, productos.findById(aceite.getId()).orElseThrow().getStock());
        // (sin tildes: la consola de Windows puede no usar UTF-8 al capturar la salida)
        assertTrue(salida.getOut().contains("No se pudo enviar la alerta")
                        && salida.getOut().contains("\"Aceite Primor 1L\" (id " + aceite.getId() + ")"),
                "el log debe explicar qué alerta no salió");
    }
}
