package com.fittrack.backend.usuarios;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@EnableScheduling
public class LimitesAcceso {
    private final JdbcTemplate db;
    private final TokenService tokens;
    private final LoginService login;
    private final String secreto;
    private final int maximo;
    private final Duration pausa;

    public LimitesAcceso(JdbcTemplate db, TokenService tokens, LoginService login,
                         @Value("${fittrack.auth.jwt-secret}") String secreto,
                         @Value("${fittrack.auth.login-max-failures:5}") int maximo,
                         @Value("${fittrack.auth.login-lock-duration:15m}") Duration pausa) {
        this.db = db; this.tokens = tokens; this.login = login; this.secreto = secreto;
        this.maximo = maximo; this.pausa = pausa;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public LoginResponse ingresar(LoginRequest solicitud, String origen) {
        var ahora = OffsetDateTime.now();
        String fuente = clave("login-origen", origen);
        String par = clave(fuente, solicitud.correo());
        bloquear(fuente);
        exigirDisponible(fuente, maximo * 10, ahora);
        exigirDisponible(par, maximo, ahora);
        try {
            var resultado = login.login(solicitud, false);
            db.update("DELETE FROM limites_acceso WHERE clave=?", par);
            return resultado;
        } catch (ResponseStatusException error) {
            if (error.getStatusCode() != HttpStatus.UNAUTHORIZED) throw error;
            incrementar(fuente, maximo * 10, ahora);
            incrementar(par, maximo, ahora);
            exigirDisponible(fuente, maximo * 10, ahora);
            exigirDisponible(par, maximo, ahora);
            throw error;
        }
    }

    @Transactional
    public void pedirAyuda(String correo, String descripcion, String origen) {
        var ahora = OffsetDateTime.now();
        String fuente = clave("ayuda-origen", origen);
        String destinatario = clave("ayuda-correo", correo);
        String duplicado = clave(destinatario, descripcion);
        bloquear(fuente);
        bloquear(destinatario);
        exigirDisponible(fuente, 3, ahora);
        if (contador(duplicado, ahora) != null) return;
        exigirDisponible(destinatario, 3, ahora);
        incrementar(fuente, 3, ahora);
        incrementar(destinatario, 3, ahora);
        incrementar(duplicado, 1, ahora);
        db.update("INSERT INTO solicitudes_ayuda(correo,descripcion) VALUES (?,?)", correo, descripcion);
    }

    private String clave(String ambito, String valor) {
        return tokens.hashRefresh(secreto + "|" + ambito + "|" + valor.strip().toLowerCase(Locale.ROOT));
    }

    @Transactional
    public void limitarCambioCorreo(long usuario) {
        String clave = clave("cambio-correo-admin", Long.toString(usuario));
        var ahora = OffsetDateTime.now();
        bloquear(clave);
        exigirDisponible(clave, 3, ahora);
        incrementar(clave, 3, ahora);
    }
    @Scheduled(fixedDelay = 300_000, initialDelay = 300_000)
    public void purgarVencidos() {
        db.update("DELETE FROM limites_acceso WHERE vence <= now()");
    }
    private void bloquear(String clave) {
        db.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", (rs, n) -> true, clave);
    }
    private record Contador(int intentos, OffsetDateTime vence) {}
    private Contador contador(String clave, OffsetDateTime ahora) {
        return db.query("SELECT intentos,vence FROM limites_acceso WHERE clave=? AND vence>?",
                (rs, n) -> new Contador(rs.getInt(1), rs.getObject(2, OffsetDateTime.class)), clave, ahora)
                .stream().findFirst().orElse(null);
    }
    private void exigirDisponible(String clave, int maximo, OffsetDateTime ahora) {
        var contador = contador(clave, ahora);
        if (contador == null || contador.intentos() < maximo) return;
        long segundos = Duration.between(ahora, contador.vence()).toSeconds() + 1;
        throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Demasiadas solicitudes. Inténtalo más tarde.") {
            @Override public HttpHeaders getHeaders() {
                var headers = new HttpHeaders();
                headers.set(HttpHeaders.RETRY_AFTER, Long.toString(segundos));
                return headers;
            }
        };
    }
    private void incrementar(String clave, int maximo, OffsetDateTime ahora) {
        var anterior = contador(clave, ahora);
        int intentos = anterior == null ? 1 : anterior.intentos() + 1;
        var vence = anterior == null || intentos >= maximo ? ahora.plus(pausa) : anterior.vence();
        db.update("""
            INSERT INTO limites_acceso(clave,intentos,vence) VALUES (?,?,?)
            ON CONFLICT (clave) DO UPDATE SET intentos=EXCLUDED.intentos,vence=EXCLUDED.vence
            """, clave, intentos, vence);
    }
}
