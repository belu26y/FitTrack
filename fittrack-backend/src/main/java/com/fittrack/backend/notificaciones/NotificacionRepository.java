package com.fittrack.backend.notificaciones;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class NotificacionRepository {
    private final JdbcTemplate db;
    public NotificacionRepository(JdbcTemplate db) { this.db=db; }
    public record Pagina(List<Map<String,Object>> contenido,long total,int pagina,int tamano) {}
    public long unread(long user) { return db.queryForObject("SELECT count(*) FROM notificaciones WHERE id_usuario=? AND NOT leida",Long.class,user); }
    public Pagina list(long user,int page,int size) {
        if(page<0 || size<1 || size>50) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paginación inválida.");
        long total=db.queryForObject("SELECT count(*) FROM notificaciones WHERE id_usuario=?",Long.class,user);
        var rows=db.queryForList("""
            SELECT n.id_notificacion AS id,COALESCE(r.tipo,n.tipo) AS tipo,n.titulo,n.mensaje,n.leida,
            to_char(n.fecha_creacion,'YYYY-MM-DD"T"HH24:MI:SS.MSTZH:TZM') AS fecha,
            n.inicio_racha_recuperacion::text AS "inicioRachaRecuperacion",
            CASE WHEN r.modelo_ia='resumen-periodo-v1' THEN r.datos_contexto::text END AS "resumenPeriodo",
            CASE WHEN a.id_analisis IS NOT NULL OR r.modelo_ia='resumen-periodo-v1' THEN '/app/progreso' ELSE NULL END AS contexto
            FROM notificaciones n LEFT JOIN retroalimentaciones r ON r.id_retroalimentacion=n.id_retroalimentacion AND r.id_usuario=n.id_usuario AND r.visible
            LEFT JOIN analisis_progreso a ON a.id_analisis=r.id_analisis AND a.id_usuario=n.id_usuario
            WHERE n.id_usuario=? ORDER BY n.fecha_creacion DESC,n.id_notificacion DESC LIMIT ? OFFSET ?
            """,user,size,(long)page*size);
        return new Pagina(rows,total,page,size);
    }
    public boolean recuperacionActiva(long user) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT COALESCE((SELECT recuperacion FROM preferencias_notificaciones_web WHERE id_usuario=?),true)
            """,Boolean.class,user));
    }
    public void guardarRecuperacion(long user,boolean activa) {
        db.update("""
            INSERT INTO preferencias_notificaciones_web(id_usuario,recuperacion) VALUES (?,?)
            ON CONFLICT (id_usuario) DO UPDATE SET recuperacion=EXCLUDED.recuperacion
            """,user,activa);
    }
    public void read(long user,long id) {
        if(db.update("UPDATE notificaciones SET leida=true,fecha_lectura=COALESCE(fecha_lectura,CURRENT_TIMESTAMP) WHERE id_usuario=? AND id_notificacion=?",user,id)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notificación no disponible.");
    }
    public void readAll(long user) { db.update("UPDATE notificaciones SET leida=true,fecha_lectura=CURRENT_TIMESTAMP WHERE id_usuario=? AND NOT leida",user); }
}
