package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailSendException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ResendCorreoTests {
    @Test void enviaPorHttpsYSanitizaRechazo() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var servicio = spy(new SmtpCorreoService(null, "fittrack@example.org", "https://fittrack.example"));
        doReturn(builder.build()).when(servicio).httpMailClient();
        ReflectionTestUtils.setField(servicio, "resendApiKey", "clave-ficticia");
        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer clave-ficticia"))
                .andExpect(jsonPath("$.from").value("fittrack@example.org"))
                .andExpect(jsonPath("$.to[0]").value("demo@example.org"))
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString(
                        "https://fittrack.example/verificar-correo.html#token=token-ficticio")))
                .andRespond(withSuccess());
        server.expect(requestTo("https://api.resend.com/emails"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("dato-privado-ficticio"));
        var expira = OffsetDateTime.now().plusHours(1);
        servicio.enviarVerificacionCorreo("demo@example.org", "token-ficticio", expira);
        var error = assertThrows(MailSendException.class,
                () -> servicio.enviarVerificacionCorreo("demo@example.org", "token-ficticio", expira));
        assertEquals("No se pudo enviar el correo por HTTPS.", error.getMessage());
        assertNull(error.getCause());
        server.verify();
    }
}
