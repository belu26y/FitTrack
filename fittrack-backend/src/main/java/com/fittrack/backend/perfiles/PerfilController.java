package com.fittrack.backend.perfiles;

import java.util.List;
import jakarta.validation.Valid;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PerfilController {
    private final PerfilService servicio;
    public PerfilController(PerfilService servicio) { this.servicio = servicio; }
    @GetMapping("/api/v1/perfil")
    public ResponseEntity<PerfilResponse> consultar(@AuthenticationPrincipal UsuarioResumen usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(servicio.consultar(usuario));
    }
    @PutMapping("/api/v1/perfil")
    public ResponseEntity<PerfilResponse> guardar(@AuthenticationPrincipal UsuarioResumen usuario,
            @Valid @RequestBody PerfilRequest solicitud) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(servicio.guardar(usuario, solicitud));
    }
    @PutMapping("/api/v1/perfil/web")
    public ResponseEntity<PerfilResponse> guardarWeb(@AuthenticationPrincipal UsuarioResumen usuario,
            @Valid @RequestBody PerfilRequest solicitud) {
        if (!"HOMBRE".equals(solicitud.genero()) && !"MUJER".equals(solicitud.genero()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona Hombre o Mujer.");
        return guardar(usuario, solicitud);
    }
    @GetMapping("/api/v1/objetivos")
    public List<ObjetivoResponse> objetivos() { return servicio.objetivosActivos(); }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ProblemDetail invalido() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Revisa los datos del perfil y sus valores permitidos.");
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail controlado(ResponseStatusException error) {
        return ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason());
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail integridad(DataIntegrityViolationException error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause())
            if (causa instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()))
                return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "El nombre de usuario ya está en uso o existe un guardado en conflicto.");
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo guardar el perfil.");
    }
}
