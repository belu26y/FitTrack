package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.mail.MailSendException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BrevoCorreoTests {
    @ParameterizedTest
    @CsvSource({"201,verificar-correo", "201,restablecer-contrasena",
                "400,verificar-correo", "429,verificar-correo", "503,restablecer-contrasena"})
    void enviaYSanitizaRespuesta(int status, String ruta) {
        String base = "https://fittrack-web-one.vercel.app";
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var servicio = spy(new SmtpCorreoService(null, "fittrack@example.org", base));
        doReturn(builder.build()).when(servicio).httpMailClient();
        ReflectionTestUtils.setField(servicio, "brevoApiKey", "credencial-simulada");
        ReflectionTestUtils.setField(servicio, "resendApiKey", "alternativa-simulada");
        server.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "credencial-simulada"))
                .andExpect(jsonPath("$.sender.email").value("fittrack@example.org"))
                .andExpect(jsonPath("$.to[0].email").value("demo@example.org"))
                .andExpect(jsonPath("$.textContent").value(org.hamcrest.Matchers.containsString(
                        base + "/" + ruta + ".html#token=token-ficticio")))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).body("contenido-privado-simulado"));

        var expira = OffsetDateTime.now().plusHours(1);
        Runnable envio = ruta.equals("verificar-correo")
                ? () -> servicio.enviarVerificacionCorreo("demo@example.org", "token-ficticio", expira)
                : () -> servicio.enviarRecuperacionContrasena("demo@example.org", "token-ficticio", expira);
        if (status == 201) {
            assertDoesNotThrow(envio::run);
        } else {
            var error = assertThrows(MailSendException.class, envio::run);
            assertEquals("Brevo rechazó el envío.", error.getMessage());
            assertNull(error.getCause());
        }
        server.verify();
    }
}
