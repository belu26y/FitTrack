package com.fittrack.backend.usuarios;

import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/usuarios/contrasena/recuperacion")
public class RecuperacionContrasenaController {
    private final RecuperacionContrasenaService servicio;
    public RecuperacionContrasenaController(RecuperacionContrasenaService servicio) { this.servicio = servicio; }
    @PostMapping("/solicitar")
    public Map<String, Object> solicitar(@Valid @RequestBody ReenvioRequest solicitud) {
        servicio.solicitar(solicitud.correo());
        return Map.of("mensaje", "Si existe una cuenta local asociada al correo, se enviaron instrucciones para restablecer la contraseña.",
                "esperaSegundos", servicio.esperaSegundos());
    }
    @PostMapping("/restablecer")
    public Map<String, String> restablecer(@Valid @RequestBody RestablecimientoRequest solicitud) {
        servicio.restablecer(solicitud);
        return Map.of("mensaje", "Contraseña restablecida. Inicia sesión nuevamente.");
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail errorControlado(ResponseStatusException error) {
        return ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason());
    }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ProblemDetail solicitudInvalida() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Solicitud de recuperación inválida.");
    }
}
