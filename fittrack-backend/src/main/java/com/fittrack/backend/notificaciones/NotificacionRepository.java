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
            CASE WHEN a.id_analisis IS NOT NULL THEN jsonb_build_object(
                'usuario',p.nombre,'ejercicio',e.nombre,'ejercicioEn',e.nombre_en,'musculo',m.nombre,'codigo',m.codigo,
                'metrica',COALESCE(evidencia.metrica,a.metrica),'inicio',a.fecha_inicio_periodo,'fin',a.fecha_fin_periodo,
                'antes',COALESCE(evidencia.valor_inicial,a.valor_inicial),
                'despues',COALESCE(evidencia.valor_final,a.valor_final),'sesiones',a.cantidad_sesiones)::text END AS tendencia,
            CASE WHEN a.id_analisis IS NOT NULL OR r.modelo_ia='resumen-periodo-v1' THEN '/app/progreso' ELSE NULL END AS contexto
            FROM notificaciones n LEFT JOIN retroalimentaciones r ON r.id_retroalimentacion=n.id_retroalimentacion AND r.id_usuario=n.id_usuario AND r.visible
            LEFT JOIN analisis_progreso a ON a.id_analisis=r.id_analisis AND a.id_usuario=n.id_usuario
            LEFT JOIN perfiles p ON p.id_usuario=n.id_usuario
            LEFT JOIN ejercicios e ON e.id_ejercicio=a.id_ejercicio
            LEFT JOIN LATERAL (
                SELECT x.metrica,x.valor_inicial,x.valor_final FROM analisis_progreso x
                WHERE a.metrica='RENDIMIENTO' AND x.id_usuario=a.id_usuario AND x.id_ejercicio=a.id_ejercicio
                  AND x.version_algoritmo=a.version_algoritmo AND x.fecha_analisis<=a.fecha_analisis
                  AND x.fecha_inicio_periodo=a.fecha_inicio_periodo AND x.fecha_fin_periodo=a.fecha_fin_periodo
                  AND x.metrica IN ('CARGA','REPETICIONES') AND x.valor_inicial IS NOT NULL AND x.valor_final IS NOT NULL
                ORDER BY (x.clasificacion=a.clasificacion) DESC,(x.metrica='CARGA') DESC,x.id_analisis DESC LIMIT 1
            ) evidencia ON true
            LEFT JOIN LATERAL (
                SELECT g.nombre,g.codigo FROM grupos_musculares g WHERE g.id_grupo_muscular=a.id_grupo_muscular OR EXISTS (
                    SELECT 1 FROM ejercicios_musculos em WHERE em.id_ejercicio=e.id_ejercicio
                        AND em.tipo_participacion='PRINCIPAL' AND em.id_grupo_muscular=g.id_grupo_muscular)
                ORDER BY g.id_grupo_muscular LIMIT 1
            ) m ON true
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
