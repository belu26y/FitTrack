package com.fittrack.backend.usuarios;

import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.*;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VerificacionCorreoService {
    private final UsuarioRepository usuarios;
    private final TokenVerificacionCorreoRepository repositorio;
    private final TokenService tokens;
    private final CorreoService correo;
    private final ApplicationEventPublisher eventos;
    private final Duration duracion;
    private final Duration cooldown;

    public VerificacionCorreoService(UsuarioRepository usuarios, TokenVerificacionCorreoRepository repositorio,
            TokenService tokens, CorreoService correo, ApplicationEventPublisher eventos,
            @Value("${fittrack.auth.email-token-duration:24h}") Duration duracion,
            @Value("${fittrack.auth.email-resend-cooldown:60s}") Duration cooldown) {
        if (duracion.isNegative() || duracion.isZero() || cooldown.isNegative() || cooldown.isZero())
            throw new IllegalArgumentException("Duraciones de verificación inválidas.");
        this.usuarios = usuarios; this.repositorio = repositorio; this.tokens = tokens;
        this.correo = correo; this.eventos = eventos; this.duracion = duracion; this.cooldown = cooldown;
    }
    // El token original vive solo en memoria hasta el envío posterior al commit.
    record Envio(String correo, String token, OffsetDateTime expiracion) {
        @Override public String toString() { return "Envio[contenido protegido]"; }
    }
    public void crear(Usuario usuario, OffsetDateTime ahora) {
        String original = tokens.refreshToken();
        var token = new TokenVerificacionCorreo(usuario, tokens.hashRefresh(original), ahora, ahora.plus(duracion));
        repositorio.save(token);
        eventos.publishEvent(new Envio(usuario.getCorreo(), original, token.getFechaExpiracion()));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void enviar(Envio envio) {
        try { correo.enviarVerificacionCorreo(envio.correo(), envio.token(), envio.expiracion()); }
        catch (org.springframework.mail.MailException error) {
            // No registrar excepciones SMTP: podrían contener destinatario, cuerpo o enlace.
            org.slf4j.LoggerFactory.getLogger(VerificacionCorreoService.class).warn("Envío de verificación no disponible; se permite reenvío.");
        }
    }
    @Transactional
    public void reenviar(String direccion) {
        Usuario usuario = usuarios.findByCorreo(direccion).orElse(null);
        if (usuario == null || usuario.isCorreoVerificado()) return;
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        var anteriores = repositorio.findByUsuarioOrderByFechaCreacionDesc(usuario);
        if (!anteriores.isEmpty() && anteriores.getFirst().getFechaCreacion().plus(cooldown).isAfter(ahora)) return;
        anteriores.stream().filter(t -> t.activo(ahora)).forEach(t -> t.invalidar(ahora));
        crear(usuario, ahora);
    }
    @Transactional
    public void verificar(String original) {
        if (original == null || !original.matches("[A-Za-z0-9_-]{43}")) throw invalido();
        String hash = tokens.hashRefresh(original);
        var direccion = repositorio.findCorreoByHash(hash).orElseThrow(VerificacionCorreoService::invalido);
        // Todos los flujos bloquean primero el usuario: evita carreras con reenvío y doble consumo.
        var usuario = usuarios.findByCorreo(direccion).orElseThrow(VerificacionCorreoService::invalido);
        // Refrescar el token tras esperar el lock evita consumir estado leído antes de otro commit.
        var token = repositorio.findByUsuarioOrderByFechaCreacionDesc(usuario).stream()
                .filter(t -> t.getTokenHash().equals(hash)).findFirst().orElseThrow(VerificacionCorreoService::invalido);
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        if (usuario.isCorreoVerificado() || !token.activo(ahora)) throw invalido();
        usuario.setCorreoVerificado(true);
        token.utilizar(ahora);
    }
    private static ResponseStatusException invalido() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token inválido o expirado.");
    }
}
