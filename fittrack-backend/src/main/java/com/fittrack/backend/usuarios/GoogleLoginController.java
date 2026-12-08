package com.fittrack.backend.usuarios;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@RestController
public class GoogleLoginController {
    private final GoogleLoginService servicio;
    private final RegistroActividad actividad;
    public GoogleLoginController(GoogleLoginService servicio, RegistroActividad actividad) {
        this.servicio = servicio;
        this.actividad = actividad;
    }

    @PostMapping("/api/v1/usuarios/google/vincular")
    public ResponseEntity<Void> vincular(@AuthenticationPrincipal LoginResponse.UsuarioResumen usuario,
            @Valid @RequestBody Vinculacion solicitud) {
        if (usuario == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticación requerida.");
        servicio.vincular(usuario, solicitud.contrasena(), solicitud.idToken());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    public record Vinculacion(@NotBlank @Size(max = 256) String contrasena, @NotBlank @Size(max = 8192) String idToken) {
        @Override public String toString() { return "Vinculacion[contenido protegido]"; }
    }

    @PostMapping("/api/v1/usuarios/login/google")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody GoogleLoginRequest solicitud) {
        var resultado = servicio.login(solicitud);
        if (resultado.cuentaNueva())
            actividad.guardar(resultado.sesion().usuario().idUsuario(), "AUTENTICACION", "REGISTRAR_CUENTA", "CORRECTO");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.PRAGMA, "no-cache")
                .body(resultado.sesion());
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail errorControlado(ResponseStatusException error) {
        var detail = ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason());
        if (error.getStatusCode().value() == 409) detail.setProperty("codigo", "VINCULACION_REQUERIDA");
        return detail;
    }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ProblemDetail solicitudInvalida() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Solicitud de login inválida.");
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail persistencia(DataIntegrityViolationException error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                var detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                        "Conflicto de identidad. Reintenta el inicio de sesión.");
                detail.setProperty("codigo", "CONFLICTO_IDENTIDAD");
                return detail;
            }
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo iniciar la sesión.");
    }
}
