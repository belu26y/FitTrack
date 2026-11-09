package com.fittrack.backend.usuarios;

import java.sql.SQLException;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class UsuarioController {
    private final UsuarioService servicio;
    private final VerificacionCorreoService verificacion;

    public UsuarioController(UsuarioService servicio, VerificacionCorreoService verificacion) {
        this.servicio = servicio; this.verificacion = verificacion;
    }
    @PostMapping("/api/v1/usuarios/verificar-correo")
    public java.util.Map<String, String> verificar(@Valid @RequestBody VerificacionRequest solicitud) {
        verificacion.verificar(solicitud.token());
        return java.util.Map.of("mensaje", "Correo verificado.");
    }
    @PostMapping("/api/v1/usuarios/reenviar-verificacion")
    public java.util.Map<String, String> reenviar(@Valid @RequestBody ReenvioRequest solicitud) {
        verificacion.reenviar(solicitud.correo());
        return java.util.Map.of("mensaje", "Si existe una cuenta pendiente de verificación para ese correo, se enviará un nuevo mensaje.");
    }

    @PostMapping("/api/v1/usuarios/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroResponse registrar(@Valid @RequestBody RegistroRequest solicitud) {
        return servicio.registrar(solicitud);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail errorControlado(ResponseStatusException error) {
        return ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ProblemDetail solicitudInvalida() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Correo o contrasena invalidos. Correo: email de hasta 150 caracteres. "
                + "Contrasena: entre 15 y 128 caracteres Unicode.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail integridad(DataIntegrityViolationException error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "El correo ya esta registrado.");
            }
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "No se pudo completar el registro.");
    }
}
