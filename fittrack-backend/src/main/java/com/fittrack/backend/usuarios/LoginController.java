package com.fittrack.backend.usuarios;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class LoginController {
    private final LimitesAcceso limites;
    private final OrigenSolicitud origen;

    public LoginController(LimitesAcceso limites, OrigenSolicitud origen) {
        this.limites = limites;
        this.origen = origen;
    }

    @PostMapping("/api/v1/usuarios/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest solicitud, HttpServletRequest peticion) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache").body(limites.ingresar(solicitud, origen.resolver(peticion)));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> errorControlado(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                .body(ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ProblemDetail solicitudInvalida() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Solicitud de login inválida.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail persistencia() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo iniciar la sesión.");
    }
}
