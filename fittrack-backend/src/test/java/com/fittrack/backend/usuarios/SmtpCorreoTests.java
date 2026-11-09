package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmtpCorreoTests {
    @SuppressWarnings("unchecked")
    private ObjectProvider<JavaMailSender> provider(JavaMailSender sender) {
        var provider = (ObjectProvider<JavaMailSender>) mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        return provider;
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://fittrack.example", "http://localhost:8080", "http://127.0.0.1:8080"})
    void mensajeYEnlaceConfigurados(String url) {
        var sender = mock(JavaMailSender.class);
        var servicio = new SmtpCorreoService(provider(sender), "fittrack@example.com", url);
        var expiracion = OffsetDateTime.now().plusHours(24);
        servicio.enviarVerificacionCorreo("test@example.com", "TOKEN-FICTICIO", expiracion);
        var captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        var mensaje = captor.getValue();
        assertEquals("Verifica tu correo en FitTrack", mensaje.getSubject());
        assertEquals("fittrack@example.com", mensaje.getFrom());
        assertArrayEquals(new String[]{"test@example.com"}, mensaje.getTo());
        assertTrue(mensaje.getText().contains(url + "/verificar-correo.html#token=TOKEN-FICTICIO"));
        assertTrue(mensaje.getText().contains(expiracion.toString()));
        assertTrue(mensaje.getText().contains("ignora este correo"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "http://fittrack.example", "ftp://fittrack.example", "https://fittrack.example#otro",
            "https://fittrack.example?x=y", "https://user:pass@fittrack.example"})
    void rechazaUrlInsegura(String url) {
        var sender = mock(JavaMailSender.class);
        var servicio = new SmtpCorreoService(provider(sender), "fittrack@example.com", url);
        assertThrows(MailSendException.class, () -> servicio.enviarVerificacionCorreo("test@example.com", "token", OffsetDateTime.now()));
        verifyNoInteractions(sender);
    }

    @Test
    void smtpSinConfigFallaControladamente() {
        var servicio = new SmtpCorreoService(provider(null), "fittrack@example.com", "https://fittrack.example");
        assertThrows(MailSendException.class, () -> servicio.enviarVerificacionCorreo("test@example.com", "token", OffsetDateTime.now()));
    }
    @Test
    void recuperacionEnFragmentoYNotificacionSinCredenciales() {
        var sender = mock(JavaMailSender.class);
        var servicio = new SmtpCorreoService(provider(sender), "fittrack@example.com", "https://fittrack.example");
        var expiracion = OffsetDateTime.now().plusMinutes(30);
        servicio.enviarRecuperacionContrasena("test@example.com", "TOKEN-FICTICIO", expiracion);
        servicio.enviarContrasenaModificada("test@example.com");
        var captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender, times(2)).send(captor.capture());
        var mensajes = captor.getAllValues();
        assertTrue(mensajes.getFirst().getText().contains("https://fittrack.example/restablecer-contrasena.html#token=TOKEN-FICTICIO"));
        assertTrue(mensajes.getFirst().getText().contains(expiracion.toString()));
        assertEquals("Tu contraseña de FitTrack fue modificada. Se revocaron tus sesiones. Si no realizaste el cambio, contacta con soporte.",
                mensajes.getLast().getText());
        assertFalse(mensajes.getLast().getText().contains("TOKEN-FICTICIO"));
    }
}
