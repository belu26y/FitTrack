package com.fittrack.backend.usuarios;

import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.*;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RecuperacionContrasenaService {
    private final UsuarioRepository usuarios;
    private final TokenRecuperacionContrasenaRepository repositorio;
    private final SesionUsuarioRepository sesiones;
    private final TokenService tokens;
    private final PasswordEncoder encoder;
    private final PasswordBlocklistService blocklist;
    private final ApplicationEventPublisher eventos;
    private final CorreoService correo;
    private final org.springframework.core.task.TaskExecutor correoExecutor;
    private final Duration duracion;
    private final Duration cooldown;

    public RecuperacionContrasenaService(UsuarioRepository usuarios, TokenRecuperacionContrasenaRepository repositorio,
            SesionUsuarioRepository sesiones, TokenService tokens, PasswordEncoder encoder,
            PasswordBlocklistService blocklist, ApplicationEventPublisher eventos, CorreoService correo,
            @org.springframework.beans.factory.annotation.Qualifier("correoRecuperacionExecutor") org.springframework.core.task.TaskExecutor correoExecutor,
            @Value("${fittrack.auth.password-reset-duration:30m}") Duration duracion,
            @Value("${fittrack.auth.password-reset-cooldown:60s}") Duration cooldown) {
        if (duracion.isNegative() || duracion.isZero() || cooldown.isNegative() || cooldown.isZero())
            throw new IllegalArgumentException("Duraciones de recuperación inválidas.");
        this.usuarios = usuarios; this.repositorio = repositorio; this.sesiones = sesiones; this.tokens = tokens;
        this.encoder = encoder; this.blocklist = blocklist; this.eventos = eventos; this.correo = correo;
        this.duracion = duracion; this.cooldown = cooldown; this.correoExecutor = correoExecutor;
    }
    record Envio(String correo, String token, OffsetDateTime expiracion) {
        @Override public String toString() { return "Envio[contenido protegido]"; }
    }
    record Notificacion(String correo) {
        @Override public String toString() { return "Notificacion[contenido protegido]"; }
    }
    long esperaSegundos() { return cooldown.toSeconds() + (cooldown.getNano() == 0 ? 0 : 1); }
    @Transactional
    public void solicitar(String direccion) {
        var usuario = usuarios.findByCorreo(direccion.trim().toLowerCase(java.util.Locale.ROOT)).orElse(null);
        if (usuario == null || usuario.getEstado() != EstadoUsuario.ACTIVO || usuario.getContrasenaHash() == null) return;
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        var anteriores = repositorio.findByUsuarioOrderByFechaCreacionDesc(usuario);
        if (!anteriores.isEmpty() && anteriores.getFirst().getFechaCreacion().plus(cooldown).isAfter(ahora)) return;
        anteriores.stream().filter(t -> t.activo(ahora)).forEach(t -> t.invalidar(ahora));
        String original = tokens.refreshToken();
        var token = new TokenRecuperacionContrasena(usuario, tokens.hashRefresh(original), ahora, ahora.plus(duracion));
        repositorio.save(token);
        eventos.publishEvent(new Envio(usuario.getCorreo(), original, token.getFechaExpiracion()));
    }
    @Transactional
    public void restablecer(RestablecimientoRequest solicitud) {
        String original = solicitud.token();
        if (original == null || !original.matches("[A-Za-z0-9_-]{43}")) throw invalido();
        String hash = tokens.hashRefresh(original);
        var direccion = repositorio.findCorreoByHash(hash).orElseThrow(RecuperacionContrasenaService::invalido);
        // Mismo orden de bloqueo que login y verificación; leer tokens solo después de obtener el lock.
        var usuario = usuarios.findByCorreo(direccion).orElseThrow(RecuperacionContrasenaService::invalido);
        var pendientes = repositorio.findByUsuarioOrderByFechaCreacionDesc(usuario);
        var token = pendientes.stream().filter(t -> t.getTokenHash().equals(hash)).findFirst()
                .orElseThrow(RecuperacionContrasenaService::invalido);
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        if (usuario.getEstado() != EstadoUsuario.ACTIVO || usuario.getContrasenaHash() == null || !token.activo(ahora)) throw invalido();
        String password = PasswordConfig.normalizar(solicitud.nuevaContrasena());
        blocklist.validar(password);
        usuario.setContrasenaHash(encoder.encode(password));
        token.utilizar(ahora);
        pendientes.stream().filter(t -> t.activo(ahora)).forEach(t -> t.invalidar(ahora));
        sesiones.revocarActivas(usuario, ahora);
        eventos.publishEvent(new Notificacion(usuario.getCorreo()));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void enviar(Envio envio) {
        enviarCorreo(() -> correo.enviarRecuperacionContrasena(envio.correo(), envio.token(), envio.expiracion()));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notificar(Notificacion notificacion) {
        enviarCorreo(() -> correo.enviarContrasenaModificada(notificacion.correo()));
    }
    private void enviarCorreo(Runnable envio) {
        // SMTP fuera del hilo HTTP: su latencia no revela si existe una cuenta local.
        try {
            correoExecutor.execute(() -> {
                try { envio.run(); }
                catch (RuntimeException error) { falloCorreo(); }
            });
        } catch (RuntimeException error) { falloCorreo(); }
    }
    private static void falloCorreo() {
        // No registrar excepciones del transporte: pueden incluir destinatarios, cuerpos o tokens.
        org.slf4j.LoggerFactory.getLogger(RecuperacionContrasenaService.class)
                .warn("Correo de recuperación no disponible; la operación confirmada se conserva.");
    }
    private static ResponseStatusException invalido() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token inválido o expirado.");
    }
}
