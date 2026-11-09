package com.fittrack.backend.usuarios;

import java.net.URI;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class SmtpCorreoService implements CorreoService {
    private final ObjectProvider<JavaMailSender> sender;
    private final String from;
    private final String baseUrl;
    public SmtpCorreoService(ObjectProvider<JavaMailSender> sender,
            @Value("${fittrack.mail.from:}") String from,
            @Value("${fittrack.app.base-url:}") String baseUrl) {
        this.sender = sender; this.from = from; this.baseUrl = baseUrl;
    }
    public void enviarVerificacionCorreo(String correo, String token, OffsetDateTime expiracion) {
        enviar(correo, "Verifica tu correo en FitTrack", "Tu cuenta FitTrack ha sido creada. Verifica tu correo usando este enlace:\n"
                + enlace("/verificar-correo.html", token) + "\nExpira: " + expiracion
                + " (UTC).\nSi no realizaste el registro, ignora este correo.");
    }
    private String enlace(String ruta, String token) {
        return baseUrl.replaceAll("/+$", "") + ruta + "#token=" + token;
    }
    private void enviar(String correo, String asunto, String texto) {
        URI uri;
        try { uri = URI.create(baseUrl); }
        catch (IllegalArgumentException error) { throw new MailSendException("URL de correo no configurada."); }
        boolean local = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()) || "[::1]".equals(uri.getHost());
        if (uri.getHost() == null || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getUserInfo() != null
                || !("https".equals(uri.getScheme()) || local && "http".equals(uri.getScheme())) || from.isBlank())
            throw new MailSendException("Configuración de correo inválida.");
        JavaMailSender mail = sender.getIfAvailable();
        if (mail == null) throw new MailSendException("SMTP no configurado.");
        var mensaje = new SimpleMailMessage();
        mensaje.setFrom(from); mensaje.setTo(correo); mensaje.setSubject(asunto);
        mensaje.setText(texto);
        mail.send(mensaje);
    }
    public void enviarRecuperacionContrasena(String correo, String token, OffsetDateTime expiracion) {
        // Fragmento: el token no viaja en la petición GET ni en logs de acceso del servidor.
        enviar(correo, "Restablece tu contraseña de FitTrack", "Restablece tu contraseña usando este enlace:\n"
                + enlace("/restablecer-contrasena.html", token) + "\nExpira: " + expiracion
                + " (UTC).\nSi no solicitaste el cambio, ignora este correo.");
    }
    public void enviarContrasenaModificada(String correo) {
        enviar(correo, "Contraseña de FitTrack modificada", "Tu contraseña de FitTrack fue modificada. "
                + "Se revocaron tus sesiones. Si no realizaste el cambio, contacta con soporte.");
    }
}
