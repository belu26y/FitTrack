package com.fittrack.backend.entrenamiento;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import static com.fittrack.backend.entrenamiento.EntrenamientoDto.*;

@RestController
@RequestMapping("/api/v1")
public class EntrenamientoController {
    private final EntrenamientoService service;
    public EntrenamientoController(EntrenamientoService service) { this.service=service; }
    private <T> ResponseEntity<T> ok(T body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
    @GetMapping("/rutinas") public ResponseEntity<?> routines(@AuthenticationPrincipal UsuarioResumen u) { return ok(service.routines(u.idUsuario())); }
    @GetMapping("/rutinas/archivadas") public ResponseEntity<?> archived(@AuthenticationPrincipal UsuarioResumen u) {
        return ok(service.archivedRoutines(u.idUsuario()));
    }
    @PutMapping({"/rutinas/{id}/archivar","/rutinas/{id}/restaurar"})
    public ResponseEntity<Void> changeArchive(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,
            jakarta.servlet.http.HttpServletRequest request) {
        service.changeRoutineArchive(u.idUsuario(),id,request.getRequestURI().endsWith("/archivar"));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @GetMapping("/rutinas/{id}") public ResponseEntity<?> routine(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) { return ok(service.routine(u.idUsuario(),id)); }
    @PostMapping("/rutinas") public ResponseEntity<?> create(@AuthenticationPrincipal UsuarioResumen u,@Valid @RequestBody Rutina r) {
        var result=service.saveRoutine(u.idUsuario(),null,r);
        return ResponseEntity.created(java.net.URI.create("/api/v1/rutinas/"+result.get("id"))).cacheControl(CacheControl.noStore()).body(result);
    }
    @PutMapping("/rutinas/{id}") public ResponseEntity<?> update(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@Valid @RequestBody Rutina r) { return ok(service.saveRoutine(u.idUsuario(),id,r)); }
    @DeleteMapping("/rutinas/{id}") public ResponseEntity<?> archive(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@RequestParam(defaultValue="America/La_Paz") String zona) { service.archive(u.idUsuario(),id,zona); return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build(); }
    @GetMapping("/plan-actual") public ResponseEntity<?> plan(@AuthenticationPrincipal UsuarioResumen u,@RequestParam(defaultValue="America/La_Paz") String zona) { return ok(service.plan(u.idUsuario(),zona)); }
    @PutMapping("/plan-actual") public ResponseEntity<?> plan(@AuthenticationPrincipal UsuarioResumen u,@Valid @RequestBody Plan p,@RequestParam(defaultValue="America/La_Paz") String zona) { return ok(service.savePlan(u.idUsuario(),p,zona)); }
    @GetMapping("/entrenamiento-hoy") public ResponseEntity<?> today(@AuthenticationPrincipal UsuarioResumen u,@RequestParam(defaultValue="America/La_Paz") String zona) { return ok(service.today(u.idUsuario(),zona)); }
    @GetMapping("/sesiones/actual") public ResponseEntity<?> current(@AuthenticationPrincipal UsuarioResumen u) { return ok(service.current(u.idUsuario())); }
    @GetMapping("/constancia") public ResponseEntity<?> constancy(@AuthenticationPrincipal UsuarioResumen u,
            @RequestParam(defaultValue="America/La_Paz") String zona,
            @RequestParam(required=false) java.time.LocalDate mes) { return ok(service.constancy(u.idUsuario(),zona,mes)); }
    @GetMapping("/records-personales") public ResponseEntity<?> personalRecords(@AuthenticationPrincipal UsuarioResumen u) {
        return ok(service.personalRecords(u.idUsuario()));
    }
    @PostMapping("/sesiones") public ResponseEntity<?> start(@AuthenticationPrincipal UsuarioResumen u,@RequestParam(defaultValue="America/La_Paz") String zona,@RequestParam(defaultValue="es") String idioma) { return ok(service.start(u.idUsuario(),zona,idioma)); }
    @GetMapping("/sesiones/{id}") public ResponseEntity<?> session(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) { return ok(service.session(u.idUsuario(),id)); }
    @PutMapping("/sesiones/{id}/ejercicios/{exercise}/series/{number}") public ResponseEntity<?> set(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@PathVariable long exercise,@PathVariable int number,@Valid @RequestBody Serie r) { return ok(service.set(u.idUsuario(),id,exercise,number,r)); }
    @PutMapping("/sesiones/{id}/ejercicios/{exercise}/sustitucion") public ResponseEntity<?> substitute(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@PathVariable long exercise,@Valid @RequestBody Sustitucion r) { return ok(service.substitute(u.idUsuario(),id,exercise,r)); }
    @GetMapping("/sesiones/{id}/resumen") public ResponseEntity<?> summary(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id) { return ok(service.session(u.idUsuario(),id)); }
    @PutMapping("/sesiones/{id}/cierre") public ResponseEntity<?> close(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@Valid @RequestBody Cierre r) { return ok(service.close(u.idUsuario(),id,r)); }
    @GetMapping("/rutinas/contexto-ia") public ResponseEntity<?> context(@AuthenticationPrincipal UsuarioResumen u,
            @RequestParam(defaultValue="false") boolean permitirSinObjetivos) {
        return ok(service.contextoIa(u, permitirSinObjetivos));
    }
    @PostMapping("/sesiones/{id}/ejercicios/{exercise}/series") public ResponseEntity<?> extra(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@PathVariable long exercise) { return ok(service.extra(u.idUsuario(),id,exercise)); }
    @DeleteMapping("/sesiones/{id}/ejercicios/{exercise}/series/{number}") public ResponseEntity<?> remove(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long id,@PathVariable long exercise,@PathVariable int number) { return ok(service.remove(u.idUsuario(),id,exercise,number)); }
    @GetMapping("/progreso/ejercicios/{exercise}/carga") public ResponseEntity<?> history(@AuthenticationPrincipal UsuarioResumen u,@PathVariable long exercise) { return ok(service.loadHistory(u.idUsuario(),exercise)); }
    @GetMapping("/progreso") public ResponseEntity<?> progress(@AuthenticationPrincipal UsuarioResumen u,@RequestParam(defaultValue="America/La_Paz") String zona) { return ok(service.progress(u.idUsuario(),zona)); }
    @GetMapping("/progreso/dashboard")
    public ResponseEntity<?> dashboard(@AuthenticationPrincipal UsuarioResumen u,
            @RequestParam(defaultValue="America/La_Paz") String zona,
            @RequestParam(defaultValue="DIA") EntrenamientoService.AlcanceProgreso periodo,
            @RequestParam(required=false) java.time.LocalDate fecha,
            @RequestParam(required=false) Long ejercicio,
            @RequestParam(required=false) Long antes) {
        return ok(service.dashboard(u.idUsuario(), zona, periodo, fecha, ejercicio, antes));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class}) public ProblemDetail invalid() { return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Revisa los campos y valores permitidos."); }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail invalidFields(MethodArgumentNotValidException error) {
        var fields=error.getBindingResult().getFieldErrors();
        if(fields.stream().anyMatch(f -> "NotNull".equals(f.getCode()) && Set.of("repeticiones","carga").contains(f.getField())))
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Completa los campos para continuar");
        if(fields.stream().anyMatch(f -> Set.of("Min","Max").contains(f.getCode())
                && Set.of("repeticiones","repsMin","repsMax").contains(f.getField().replaceFirst("^.*\\.", ""))))
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Introduce entre 1 y 50 repeticiones");
        return invalid();
    }
    @ExceptionHandler(ResponseStatusException.class) public ProblemDetail controlled(ResponseStatusException e) { return ProblemDetail.forStatusAndDetail(e.getStatusCode(),e.getReason()); }
    @ExceptionHandler(DataIntegrityViolationException.class) public ProblemDetail conflict() { return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,"Existe un nombre o guardado en conflicto. Recarga e inténtalo de nuevo."); }
}
