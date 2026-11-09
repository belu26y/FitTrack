package com.fittrack.backend.usuarios;

import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class SesionController {
    private final SesionService servicio;

    public SesionController(SesionService servicio) { this.servicio = servicio; }

    @PostMapping("/api/v1/usuarios/token/refresh")
    public ResponseEntity<LoginResponse> refresh(@RequestBody RefreshTokenRequest solicitud) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.PRAGMA, "no-cache")
                .body(servicio.refresh(solicitud));
    }

    @PostMapping("/api/v1/usuarios/logout")
    public ResponseEntity<Void> logout(@RequestBody RefreshTokenRequest solicitud) {
        servicio.logout(solicitud);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).header(HttpHeaders.PRAGMA, "no-cache").build();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail errorControlado(ResponseStatusException error) {
        return ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail solicitudInvalida() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Solicitud de sesión inválida.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ProblemDetail persistencia() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo actualizar la sesión.");
    }
}
