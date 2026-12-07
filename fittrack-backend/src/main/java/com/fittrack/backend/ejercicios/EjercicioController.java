package com.fittrack.backend.ejercicios;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import static com.fittrack.backend.ejercicios.EjercicioResponse.*;

@RestController
public class EjercicioController {
    private final EjercicioService servicio;
    public EjercicioController(EjercicioService servicio) { this.servicio=servicio; }
    private <T> ResponseEntity<T> ok(T body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
    @GetMapping("/api/v1/ejercicios") public ResponseEntity<Pagina> listar(@AuthenticationPrincipal UsuarioResumen u,
            @RequestParam(required=false) String texto, @RequestParam(required=false) Long grupo,
            @RequestParam(required=false) Long equipamiento, @RequestParam(required=false) EjercicioRequest.Dificultad dificultad,
            @RequestParam(defaultValue="TODOS") String origen, @RequestParam(defaultValue="0") int pagina,
            @RequestParam(defaultValue="12") int tamano, @RequestParam(defaultValue="es") String idioma) {
        return ok(servicio.listar(u.idUsuario(),texto,grupo,equipamiento,dificultad,origen,pagina,tamano,idioma));
    }
    @GetMapping("/api/v1/ejercicios/metadata") public ResponseEntity<Metadata> metadata(@AuthenticationPrincipal UsuarioResumen u) { return ok(servicio.metadata(u.idUsuario())); }
    @GetMapping("/api/v1/ejercicios/{id}") public ResponseEntity<EjercicioResponse> detalle(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id, @RequestParam(defaultValue="es") String idioma) { return ok(servicio.detalle(u.idUsuario(),id,idioma)); }
    @GetMapping("/api/v1/ejercicios/archivados") public ResponseEntity<?> archivados(
            @AuthenticationPrincipal UsuarioResumen u,@RequestParam(defaultValue="es") String idioma) {
        return ok(servicio.archivados(u.idUsuario(),idioma));
    }
    @PutMapping("/api/v1/ejercicios/{id}/restaurar") public ResponseEntity<Void> restaurar(
            @AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) {
        servicio.restaurar(u.idUsuario(),id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @PostMapping("/api/v1/ejercicios") public ResponseEntity<EjercicioResponse> crear(@AuthenticationPrincipal UsuarioResumen u,@Valid @RequestBody EjercicioRequest r) {
        var body=servicio.guardar(u.idUsuario(),null,r);
        return ResponseEntity.created(java.net.URI.create("/api/v1/ejercicios/"+body.id())).cacheControl(CacheControl.noStore()).body(body);
    }
    @GetMapping("/api/v1/admin/ejercicios")
    public ResponseEntity<java.util.List<CatalogoRepository.ResumenCatalogo>> catalogoAdmin(
            @AuthenticationPrincipal UsuarioResumen u, @RequestParam(defaultValue="") String texto,
            @RequestParam(defaultValue="es") String idioma, @RequestParam(defaultValue="false") boolean archivados) {
        return ok(servicio.catalogoAdmin(u.idUsuario(), texto, idioma, archivados));
    }
    @GetMapping("/api/v1/admin/ejercicios/{id}")
    public ResponseEntity<EjercicioResponse> detalleAdmin(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) {
        return ok(servicio.detalleAdmin(u.idUsuario(),id));
    }
    @PutMapping("/api/v1/admin/ejercicios/{id}")
    public ResponseEntity<EjercicioResponse> editarAdmin(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,
                                                         @Valid @RequestBody EjercicioRequest r) {
        return ok(servicio.editarCatalogo(u.idUsuario(),id,r));
    }
    record Disponibilidad(@NotNull Boolean activo) {}
    @PatchMapping("/api/v1/admin/ejercicios/{id}/estado")
    public ResponseEntity<Void> estadoAdmin(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,
                                            @Valid @RequestBody Disponibilidad estado) {
        servicio.cambiarDisponibilidad(u.idUsuario(),id,estado.activo());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @PostMapping("/api/v1/admin/ejercicios")
    public ResponseEntity<EjercicioResponse> crearEnCatalogo(@AuthenticationPrincipal UsuarioResumen u, @Valid @RequestBody EjercicioRequest r) {
        var body = servicio.crearEnCatalogo(u.idUsuario(), r);
        return ResponseEntity.created(java.net.URI.create("/api/v1/ejercicios/" + body.id())).cacheControl(CacheControl.noStore()).body(body);
    }
    @PutMapping("/api/v1/ejercicios/{id}") public ResponseEntity<EjercicioResponse> editar(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@Valid @RequestBody EjercicioRequest r) { return ok(servicio.guardar(u.idUsuario(),id,r)); }
    @DeleteMapping("/api/v1/ejercicios/{id}") public ResponseEntity<Void> archivar(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) {
        servicio.archivar(u.idUsuario(),id); return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class})
    public ProblemDetail invalido() { return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Revisa los datos del ejercicio y sus valores permitidos."); }
    @ExceptionHandler(ResponseStatusException.class) public ProblemDetail controlado(ResponseStatusException e) { return e.getBody(); }
    @ExceptionHandler(DataIntegrityViolationException.class) public ProblemDetail integridad(DataIntegrityViolationException e) {
        for (Throwable c=e;c!=null;c=c.getCause()) if (c instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()))
            return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,"Ya existe un ejercicio con ese nombre en tu catálogo.");
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo guardar el ejercicio.");
    }
}
