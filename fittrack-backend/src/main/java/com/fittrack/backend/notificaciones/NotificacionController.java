package com.fittrack.backend.notificaciones;

import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;

@RestController @RequestMapping("/api/v1/notificaciones")
public class NotificacionController {
    private final NotificacionService service;
    public NotificacionController(NotificacionService service) { this.service=service; }
    @GetMapping public ResponseEntity<?> list(@AuthenticationPrincipal UsuarioResumen u,@RequestParam(defaultValue="0") int pagina,@RequestParam(defaultValue="20") int tamano) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(u.idUsuario(),pagina,tamano));
    }
    @GetMapping("/no-leidas") public ResponseEntity<?> unread(@AuthenticationPrincipal UsuarioResumen u) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("noLeidas",service.unread(u.idUsuario())));
    }
    public record PreferenciaRecuperacion(@jakarta.validation.constraints.NotNull Boolean activa) {}
    @GetMapping("/preferencias/recuperacion") public ResponseEntity<?> recuperacion(@AuthenticationPrincipal UsuarioResumen u) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new PreferenciaRecuperacion(service.recuperacionActiva(u.idUsuario())));
    }
    @PutMapping("/preferencias/recuperacion") public ResponseEntity<?> guardarRecuperacion(
            @AuthenticationPrincipal UsuarioResumen u,@jakarta.validation.Valid @RequestBody PreferenciaRecuperacion preferencia) {
        service.guardarRecuperacion(u.idUsuario(),preferencia.activa());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(preferencia);
    }
    @PutMapping("/{id}/lectura") public ResponseEntity<?> read(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) {
        service.read(u.idUsuario(),id);return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @PutMapping("/lectura") public ResponseEntity<?> readAll(@AuthenticationPrincipal UsuarioResumen u) {
        service.readAll(u.idUsuario());return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @ExceptionHandler(ResponseStatusException.class) public ProblemDetail error(ResponseStatusException e) { return ProblemDetail.forStatusAndDetail(e.getStatusCode(),e.getReason()); }
    @ExceptionHandler(MethodArgumentTypeMismatchException.class) public ProblemDetail invalid() { return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Parámetros inválidos."); }
}
