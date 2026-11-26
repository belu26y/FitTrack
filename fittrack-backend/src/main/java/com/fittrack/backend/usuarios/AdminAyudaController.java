package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/ayuda")
public class AdminAyudaController {
    private static final int PAGE_SIZE = 20;
    private final JdbcTemplate db;
    public AdminAyudaController(JdbcTemplate db) { this.db = db; }

    enum Estado { PENDIENTE, EN_REVISION, RESUELTA }
    record Solicitud(long id, String correo, String descripcion, Estado estado, OffsetDateTime fecha) {}
    record Registro(long id, long administrador, OffsetDateTime fecha, Estado anterior, Estado nuevo, String nota) {}
    record Detalle(Solicitud solicitud, List<Registro> historial) {}
    record Conteos(long pendientes, long enRevision, long resueltas) {}
    record Bandeja(List<Solicitud> solicitudes, Conteos conteos, boolean hayMas) {}
    record Cambio(@NotNull Estado anterior, @NotNull Estado nuevo) {}
    record Nota(@NotBlank @Size(max=2000) String nota) {}

    @GetMapping
    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public ResponseEntity<Bandeja> listar(@RequestParam(defaultValue="") String buscar,
                                          @RequestParam(required=false) Estado estado,
                                          @RequestParam(defaultValue="0") int pagina) {
        if (pagina < 0 || buscar.length() > 150) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var conteos = db.queryForObject("""
            SELECT count(*) FILTER (WHERE estado='PENDIENTE'), count(*) FILTER (WHERE estado='EN_REVISION'),
                   count(*) FILTER (WHERE estado='RESUELTA') FROM solicitudes_ayuda
            """, (rs,n) -> new Conteos(rs.getLong(1),rs.getLong(2),rs.getLong(3)));
        String filtro = buscar.strip();
        String filtroEstado = estado == null ? "" : estado.name();
        var items = db.query("""
            SELECT id,correo,left(descripcion,120) AS descripcion,estado,fecha FROM solicitudes_ayuda
            CROSS JOIN LATERAL (
                SELECT regexp_replace(lower(normalize(?::text,NFD)), U&'[\\0300-\\036F]', '', 'g') AS filtro
            ) busqueda
            WHERE (?='' OR estado=?) AND (
                strpos(regexp_replace(lower(normalize(correo,NFD)), U&'[\\0300-\\036F]', '', 'g'),filtro)>0
                OR strpos(regexp_replace(lower(normalize(descripcion,NFD)), U&'[\\0300-\\036F]', '', 'g'),filtro)>0
            )
            ORDER BY fecha DESC,id DESC LIMIT ? OFFSET ?
            """, AdminAyudaController::solicitud, filtro,filtroEstado,filtroEstado,PAGE_SIZE+1,(long) pagina*PAGE_SIZE);
        return ok(new Bandeja(items.stream().limit(PAGE_SIZE).toList(),conteos,items.size()>PAGE_SIZE));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public ResponseEntity<Detalle> detalle(@PathVariable long id) {
        var solicitud = db.query("SELECT id,correo,descripcion,estado,fecha FROM solicitudes_ayuda WHERE id=?",
                AdminAyudaController::solicitud,id).stream().findFirst().orElseThrow(AdminAyudaController::ausente);
        var historial = db.query("""
            SELECT id,id_administrador,fecha,estado_anterior,estado_nuevo,nota
            FROM atencion_solicitudes_ayuda WHERE id_solicitud=? ORDER BY fecha DESC,id DESC
            """, (rs,n) -> new Registro(rs.getLong(1),rs.getLong(2),rs.getObject(3,OffsetDateTime.class),
                estado(rs.getString(4)),estado(rs.getString(5)),rs.getString(6)), id);
        return ok(new Detalle(solicitud,historial));
    }

    @PatchMapping("/{id}/estado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void cambiar(@PathVariable long id, @AuthenticationPrincipal LoginResponse.UsuarioResumen admin,
                        @Valid @RequestBody Cambio cambio) {
        Estado actual = bloquear(id);
        if (actual != cambio.anterior() || actual == cambio.nuevo())
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        db.update("UPDATE solicitudes_ayuda SET estado=? WHERE id=?", cambio.nuevo().name(),id);
        db.update("""
            INSERT INTO atencion_solicitudes_ayuda(id_solicitud,id_administrador,estado_anterior,estado_nuevo)
            VALUES (?,?,?,?)
            """, id,admin.idUsuario(),actual.name(),cambio.nuevo().name());
    }

    @PostMapping("/{id}/notas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void anotar(@PathVariable long id, @AuthenticationPrincipal LoginResponse.UsuarioResumen admin,
                       @Valid @RequestBody Nota nota) {
        bloquear(id);
        db.update("INSERT INTO atencion_solicitudes_ayuda(id_solicitud,id_administrador,nota) VALUES (?,?,?)",
                id,admin.idUsuario(),nota.nota().strip());
    }

    private Estado bloquear(long id) {
        return db.query("SELECT estado FROM solicitudes_ayuda WHERE id=? FOR UPDATE",
                (rs,n) -> estado(rs.getString(1)),id).stream().findFirst().orElseThrow(AdminAyudaController::ausente);
    }
    private static Solicitud solicitud(java.sql.ResultSet rs,int n) throws java.sql.SQLException {
        return new Solicitud(rs.getLong(1),rs.getString(2),rs.getString(3),estado(rs.getString(4)),
                rs.getObject(5,OffsetDateTime.class));
    }
    private static Estado estado(String nombre) { return nombre == null ? null : Estado.valueOf(nombre); }
    private static ResponseStatusException ausente() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }
    private static <T> ResponseEntity<T> ok(T body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
}
