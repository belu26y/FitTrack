package com.fittrack.backend.usuarios;

import jakarta.validation.Valid;
import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class GoogleLoginController {
    private final GoogleLoginService servicio;
    public GoogleLoginController(GoogleLoginService servicio) { this.servicio = servicio; }

    @PostMapping("/api/v1/usuarios/login/google")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody GoogleLoginRequest solicitud) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.PRAGMA, "no-cache")
                .body(servicio.login(solicitud));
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
