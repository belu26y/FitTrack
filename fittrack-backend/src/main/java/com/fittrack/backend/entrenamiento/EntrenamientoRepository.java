package com.fittrack.backend.entrenamiento;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static com.fittrack.backend.entrenamiento.EntrenamientoDto.*;

@Repository
public class EntrenamientoRepository {
    private final JdbcTemplate db;
    private final RutinaRepository routines;
    private final SesionRepository sessions;
    public EntrenamientoRepository(JdbcTemplate db,RutinaRepository routines,SesionRepository sessions) {
        this.db=db; this.routines=routines; this.sessions=sessions;
    }
    static ResponseStatusException absent() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"Recurso no disponible."); }
    static ResponseStatusException invalid() { return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Revisa los datos del entrenamiento."); }
    void lock(long user) { db.queryForObject("SELECT id_usuario FROM usuarios WHERE id_usuario=? FOR UPDATE",Long.class,user); }
    Map<String,Object> one(String sql,Object... args) { return db.queryForList(sql,args).stream().findFirst().orElseThrow(EntrenamientoRepository::absent); }
    long number(Map<String,Object> row,String key) { return ((Number)row.get(key)).longValue(); }
    void accessible(long user,long exercise) {
        accessible(user,exercise,false);
    }
    private void accessible(long user,long exercise,boolean referenciaExistente) {
        if (db.queryForList("""
            SELECT id_ejercicio FROM ejercicios WHERE id_ejercicio=?
              AND (es_catalogo_sistema AND (activo OR ?) OR activo AND id_creador_usuario=?)
            FOR SHARE
            """,Long.class,exercise,referenciaExistente,user).isEmpty()) throw invalid();
    }
    public List<Map<String,Object>> routines(long user) { return routines(user,false); }
    public List<Map<String,Object>> routines(long user, boolean archived) {
        return db.queryForList("""
            SELECT r.id_rutina AS id,r.nombre,r.descripcion,
            (SELECT count(*) FROM rutina_ejercicios e WHERE e.id_rutina=r.id_rutina) AS cantidad,
            COALESCE((SELECT string_agg(g.nombre,', ' ORDER BY g.nombre) FROM rutinas_grupos_musculares m JOIN grupos_musculares g USING(id_grupo_muscular) WHERE m.id_rutina=r.id_rutina),'') AS musculos,
            (SELECT min(g.codigo) FROM rutinas_grupos_musculares m JOIN grupos_musculares g USING(id_grupo_muscular)
                WHERE m.id_rutina=r.id_rutina) AS "codigoMusculo",
            (SELECT string_agg(DISTINCT g.nombre,', ') FROM rutina_ejercicios e
                JOIN ejercicios_musculos m USING(id_ejercicio) JOIN grupos_musculares g USING(id_grupo_muscular)
                WHERE e.id_rutina=r.id_rutina AND g.activo) AS "musculosEjercicios",
            COALESCE((SELECT string_agg(d.dia_semana,', ' ORDER BY CASE d.dia_semana WHEN 'LUNES' THEN 1 WHEN 'MARTES' THEN 2 WHEN 'MIERCOLES' THEN 3 WHEN 'JUEVES' THEN 4 WHEN 'VIERNES' THEN 5 WHEN 'SABADO' THEN 6 ELSE 7 END) FROM plan_dias d JOIN planes_entrenamiento p USING(id_plan) WHERE p.id_usuario=r.id_usuario AND p.estado='ACTIVO' AND d.id_rutina=r.id_rutina),'') AS dias
            FROM rutinas r WHERE r.id_usuario=? AND r.activa=? ORDER BY r.fecha_actualizacion DESC,r.id_rutina DESC LIMIT 200
            """,user,!archived);
    }
    public Map<String,Object> routine(long user,long id) {
        var r=one("SELECT id_rutina AS id,nombre,descripcion FROM rutinas WHERE id_rutina=? AND id_usuario=? AND activa",id,user);
        r.put("musculos",db.queryForObject("SELECT string_agg(g.nombre,', ') FROM rutinas_grupos_musculares rg JOIN grupos_musculares g USING(id_grupo_muscular) WHERE rg.id_rutina=?",String.class,id));
        r.put("codigosGrupos",db.queryForList("SELECT g.codigo FROM rutinas_grupos_musculares rg JOIN grupos_musculares g USING(id_grupo_muscular) WHERE rg.id_rutina=?",String.class,id));
        r.put("grupos",db.queryForList("SELECT id_grupo_muscular FROM rutinas_grupos_musculares WHERE id_rutina=? ORDER BY id_grupo_muscular",Long.class,id));
        r.put("ejercicios",db.queryForList("""
            SELECT re.id_ejercicio AS "idEjercicio",e.nombre,e.nombre_en AS "nombreEn",re.orden_ejercicio AS orden,re.series_programadas AS series,
            re.repeticiones_min AS "repsMin",re.repeticiones_max AS "repsMax",re.descanso_segundos AS descanso,
            re.unidad_carga_preferida AS unidad,re.observaciones AS notas
            FROM rutina_ejercicios re JOIN ejercicios e USING(id_ejercicio) WHERE re.id_rutina=? ORDER BY re.orden_ejercicio
            """,id));
        return r;
    }
    public Map<String,Object> saveRoutine(long user,Long id,Rutina r) {
        lock(user);
        var entity=id==null ? new RutinaEntity(user) : routines.findByIdAndUsuarioAndActivaTrue(id,user).orElseThrow(EntrenamientoRepository::absent);
        var valid=db.queryForList("SELECT id_grupo_muscular FROM grupos_musculares WHERE activo AND (es_catalogo_sistema OR id_creador_usuario=?)",Long.class,user);
        if(!valid.containsAll(r.grupos()) || new HashSet<>(r.grupos()).size()!=r.grupos().size()) throw invalid();
        if(r.ejercicios().stream().map(Ejercicio::idEjercicio).distinct().count()!=r.ejercicios().size()) throw invalid();
        var existentes = id == null ? Set.<Long>of() : new HashSet<>(db.queryForList(
                "SELECT id_ejercicio FROM rutina_ejercicios WHERE id_rutina=?",Long.class,id));
        for(var e:r.ejercicios()) {
            accessible(user,e.idEjercicio(),existentes.contains(e.idEjercicio()));
            if(e.repsMin()!=null && e.repsMax()!=null && e.repsMin()>e.repsMax()) throw invalid();
        }
        entity.update(r); id=routines.saveAndFlush(entity).id;
        db.update("DELETE FROM rutinas_grupos_musculares WHERE id_rutina=?",id);
        db.update("DELETE FROM rutina_ejercicios WHERE id_rutina=?",id);
        for(var g:r.grupos()) db.update("INSERT INTO rutinas_grupos_musculares(id_rutina,id_grupo_muscular) VALUES (?,?)",id,g);
        int order=0;
        for(var e:r.ejercicios()) db.update("""
            INSERT INTO rutina_ejercicios(id_rutina,id_ejercicio,orden_ejercicio,series_programadas,repeticiones_min,repeticiones_max,descanso_segundos,unidad_carga_preferida,observaciones)
            VALUES (?,?,?,?,?,?,?,?,?)
            """,id,e.idEjercicio(),++order,e.series(),e.repsMin(),e.repsMax(),e.descanso(),e.unidad().name(),e.notas());
        return routine(user,id);
    }
    void changeRoutineArchive(long user,long id,boolean archived) {
        lock(user);
        one("SELECT id_rutina FROM rutinas WHERE id_rutina=? AND id_usuario=?",id,user);
        if (archived && Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM planes_entrenamiento p JOIN plan_dias d USING(id_plan)
                WHERE p.id_usuario=? AND p.estado='ACTIVO' AND d.id_rutina=?)
            """,Boolean.class,user,id))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"La rutina está asignada al plan vigente.");
        }
        db.update("UPDATE rutinas SET activa=?,fecha_actualizacion=CURRENT_TIMESTAMP WHERE id_rutina=? AND id_usuario=? AND activa<>?",
            !archived,id,user,!archived);
    }
    public void archiveRoutine(long user,long id,LocalDate date) {
        lock(user);
        one("SELECT id_rutina FROM rutinas WHERE id_rutina=? AND id_usuario=?",id,user);
        var active=db.queryForList("""
            SELECT p.id_plan,p.nombre FROM planes_entrenamiento p JOIN plan_dias d USING(id_plan)
            WHERE p.id_usuario=? AND p.estado='ACTIVO' AND d.id_rutina=? LIMIT 1
            """,user,id);
        if(!active.isEmpty()) {
            var plan=active.getFirst();
            if(Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sesiones_entrenamiento
                    WHERE id_usuario=? AND id_rutina_origen=? AND fecha_entrenamiento=? AND estado='COMPLETADO')
                """,Boolean.class,user,id,date))) throw completedDayConflict();
            db.update("UPDATE planes_entrenamiento SET estado='ARCHIVADO',fecha_fin=GREATEST(fecha_inicio,?) WHERE id_plan=?",
                date,plan.get("id_plan"));
            long replacement=db.queryForObject("""
                INSERT INTO planes_entrenamiento(id_usuario,nombre,fecha_inicio) VALUES (?,?,?) RETURNING id_plan
                """,Long.class,user,plan.get("nombre"),date);
            db.update("""
                INSERT INTO plan_dias(id_plan,dia_semana,id_rutina,es_descanso)
                SELECT ?,dia_semana,NULLIF(id_rutina,?),es_descanso OR COALESCE(id_rutina=?,false)
                FROM plan_dias WHERE id_plan=?
                """,replacement,id,id,plan.get("id_plan"));
        }
        db.update("UPDATE rutinas SET activa=false,fecha_actualizacion=CURRENT_TIMESTAMP WHERE id_rutina=?",id);
    }
    public Map<String,Object> plan(long user) {
        var rows=db.queryForList("SELECT id_plan AS id,nombre FROM planes_entrenamiento WHERE id_usuario=? AND estado='ACTIVO'",user);
        if(rows.isEmpty()) return Map.of("dias",List.of());
        var p=rows.getFirst();
        p.put("dias",db.queryForList("SELECT dia_semana AS dia,id_rutina AS \"idRutina\",es_descanso AS descanso FROM plan_dias WHERE id_plan=? ORDER BY CASE dia_semana WHEN 'LUNES' THEN 1 WHEN 'MARTES' THEN 2 WHEN 'MIERCOLES' THEN 3 WHEN 'JUEVES' THEN 4 WHEN 'VIERNES' THEN 5 WHEN 'SABADO' THEN 6 ELSE 7 END",p.get("id")));
        return p;
    }
    Map<String,Object> planView(long user,LocalDate date) {
        var plan=new LinkedHashMap<>(plan(user));
        if (!completedDay(user,date).isEmpty())
            plan.put("diaBloqueado",Dia.values()[date.getDayOfWeek().getValue()-1].name());
        return plan;
    }
    public Map<String,Object> savePlan(long user,Plan p,LocalDate date) {
        lock(user); var days=new HashSet<Dia>();
        for(var d:p.dias()) {
            if(!days.add(d.dia()) || d.descanso()!=(d.idRutina()==null)) throw invalid();
            if(d.idRutina()!=null) routine(user,d.idRutina());
        }
        var completed=completedDay(user,date);
        if(!completed.isEmpty()) {
            var original=db.queryForList("""
                SELECT s.id_rutina_origen FROM sesiones_entrenamiento s WHERE s.id_sesion=?
                """,Long.class,completed.getFirst());
            var day=Dia.values()[date.getDayOfWeek().getValue()-1];
            if(p.dias().stream().noneMatch(d -> d.dia()==day && !d.descanso()
                    && Objects.equals(d.idRutina(),original.getFirst())))
                throw completedDayConflict();
        }
        // Archivar el plan conserva referencias desde sesiones históricas.
        db.update("UPDATE planes_entrenamiento SET estado='ARCHIVADO',fecha_fin=GREATEST(fecha_inicio,?) WHERE id_usuario=? AND estado='ACTIVO'",date,user);
        long id=db.queryForObject("INSERT INTO planes_entrenamiento(id_usuario,nombre,fecha_inicio) VALUES (?,?,?) RETURNING id_plan",Long.class,user,p.nombre().strip(),date);
        for(var d:p.dias()) db.update("INSERT INTO plan_dias(id_plan,dia_semana,id_rutina,es_descanso) VALUES (?,?,?,?)",id,d.dia().name(),d.idRutina(),d.descanso());
        return planView(user,date);
    }
    public Map<String,Object> today(long user,LocalDate date) {
        String day=Dia.values()[date.getDayOfWeek().getValue()-1].name();
        var completed=completedDay(user,date);
        if(!completed.isEmpty()) {
            var snapshot=session(user,completed.getFirst());
            return Map.of("estado","COMPLETADO","fecha",date.toString(),"dia",day,
                "completado",Map.of("nombre",snapshot.get("nombre"),"resumen",snapshot.get("resumen")));
        }
        var rows=db.queryForList("""
            SELECT d.id_plan_dia AS id,d.id_rutina AS rutina,d.es_descanso AS descanso
            FROM planes_entrenamiento p JOIN plan_dias d USING(id_plan)
            WHERE p.id_usuario=? AND p.estado='ACTIVO' AND p.fecha_inicio<=? AND (p.fecha_fin IS NULL OR p.fecha_fin>=?) AND d.dia_semana=?
            """,user,date,date,day);
        if(rows.isEmpty()) return Map.of("estado","SIN_PLAN","fecha",date.toString(),"dia",day);
        var d=rows.getFirst();
        if(Boolean.TRUE.equals(d.get("descanso"))) return Map.of("estado","DESCANSO","fecha",date.toString(),"dia",day);
        var r=routine(user,number(d,"rutina"));
        @SuppressWarnings("unchecked") var exercises=(List<Map<String,Object>>)r.get("ejercicios");
        long estimate=exercises.stream().mapToLong(e -> number(e,"series")*45+Math.max(0,number(e,"series")-1)*number(e,"descanso")).sum();
        return Map.of("estado","RUTINA","fecha",date.toString(),"dia",day,"idPlanDia",d.get("id"),"rutina",r,"minutosEstimados",Math.max(1,(estimate+59)/60));
    }
    int streak(long user, LocalDate today) {
        return db.queryForObject("""
            WITH finalizados AS (
                SELECT DISTINCT fecha_entrenamiento AS fecha
                FROM sesiones_entrenamiento
                WHERE id_usuario=? AND estado='COMPLETADO' AND finalizado_en IS NOT NULL
                  AND zona_entrenamiento IS NOT NULL AND fecha_entrenamiento<=?
                  AND (finalizado_en AT TIME ZONE zona_entrenamiento)::date=fecha_entrenamiento
            ), dias AS (
                SELECT fecha::date AS fecha FROM generate_series(
                    (SELECT min(fecha) FROM finalizados), CAST(? AS date), interval '1 day') AS fecha
            ), corte AS (
                SELECT max(d.fecha) AS fecha FROM dias d WHERE d.fecha<? AND NOT EXISTS (
                    SELECT 1 FROM finalizados f WHERE f.fecha=d.fecha
                ) AND NOT COALESCE((
                    SELECT pd.es_descanso FROM planes_entrenamiento p JOIN plan_dias pd USING(id_plan)
                    WHERE p.id_usuario=? AND p.fecha_inicio<=d.fecha
                      AND (p.fecha_fin IS NULL OR p.fecha_fin>d.fecha)
                      AND pd.dia_semana=(ARRAY['LUNES','MARTES','MIERCOLES','JUEVES','VIERNES','SABADO','DOMINGO'])
                          [EXTRACT(ISODOW FROM d.fecha)::int]
                    ORDER BY p.fecha_inicio DESC,p.id_plan DESC LIMIT 1
                ), false)
            )
            SELECT count(*) FROM finalizados f CROSS JOIN corte c WHERE c.fecha IS NULL OR f.fecha>c.fecha
            """, Integer.class,user,today,today,today,user);
    }
    Map<String,Object> constancy(long user, LocalDate today, LocalDate month, String zone) {
        var first = db.queryForObject(
            """
            SELECT least((u.fecha_creacion AT TIME ZONE ?)::date,
                (SELECT min(s.fecha_entrenamiento) FROM sesiones_entrenamiento s WHERE s.id_usuario=u.id_usuario AND s.estado='COMPLETADO'))
            FROM usuarios u WHERE u.id_usuario=?
            """,
            LocalDate.class, zone, user);
        var days = db.queryForList("""
            SELECT d.fecha::date::text AS fecha,
                CASE WHEN d.fecha::date>? THEN 'FUTURO'
                     WHEN s.estado='COMPLETADO' THEN 'COMPLETADO'
                     WHEN s.estado IN ('EN_PROGRESO','PENDIENTE_COMPLETAR') THEN 'PENDIENTE'
                     WHEN p.es_descanso THEN 'DESCANSO'
                     WHEN d.fecha::date=? AND (p.id_rutina IS NOT NULL OR s.id_sesion IS NOT NULL) THEN 'PENDIENTE'
                     WHEN p.id_rutina IS NOT NULL THEN 'INCUMPLIDO'
                     ELSE 'SIN_REGISTRO' END AS estado,
                CASE WHEN d.fecha::date<=? THEN COALESCE(s.nombre_rutina_snapshot,
                    CASE WHEN (r.fecha_actualizacion AT TIME ZONE ?)::date<=d.fecha THEN r.nombre END) END AS rutina,
                CASE WHEN s.estado IS DISTINCT FROM 'COMPLETADO'
                      AND d.fecha::date<=? AND (r.fecha_actualizacion AT TIME ZONE ?)::date<=d.fecha THEN
                    (SELECT string_agg(g.codigo, ',' ORDER BY g.codigo)
                     FROM rutinas_grupos_musculares rg JOIN grupos_musculares g USING(id_grupo_muscular)
                     WHERE rg.id_rutina=r.id_rutina) END AS "gruposProgramados",
                CASE WHEN s.estado='COMPLETADO' THEN s.id_sesion END AS sesion
            FROM generate_series(CAST(? AS date), CAST(? AS date), interval '1 day') d(fecha)
            LEFT JOIN LATERAL (
                SELECT pd.id_rutina,pd.es_descanso
                FROM planes_entrenamiento plan JOIN plan_dias pd USING(id_plan)
                WHERE plan.id_usuario=? AND plan.fecha_inicio<=d.fecha
                  AND (plan.fecha_fin IS NULL OR plan.fecha_fin>d.fecha)
                  AND pd.dia_semana=(ARRAY['LUNES','MARTES','MIERCOLES','JUEVES','VIERNES','SABADO','DOMINGO'])
                      [EXTRACT(ISODOW FROM d.fecha)::int]
                ORDER BY plan.fecha_inicio DESC,plan.id_plan DESC LIMIT 1
            ) p ON d.fecha>=CAST(? AS date)
            LEFT JOIN rutinas r ON r.id_rutina=p.id_rutina AND r.id_usuario=?
            LEFT JOIN LATERAL (
                SELECT se.id_sesion,se.estado,se.nombre_rutina_snapshot
                FROM sesiones_entrenamiento se
                WHERE se.id_usuario=? AND se.fecha_entrenamiento=d.fecha::date
                  AND se.estado IN ('COMPLETADO','EN_PROGRESO','PENDIENTE_COMPLETAR')
                ORDER BY (se.estado='COMPLETADO') DESC,se.id_sesion DESC LIMIT 1
            ) s ON true
            ORDER BY fecha
            """, today,today,today,zone,today,zone,month,month.plusMonths(1).minusDays(1),user,first,user,user);
        var rachas = db.queryForMap("""
            WITH fechas AS (
                SELECT DISTINCT fecha_entrenamiento AS fecha FROM sesiones_entrenamiento
                WHERE id_usuario=? AND estado='COMPLETADO' AND fecha_entrenamiento<=?
            ), islas AS (
                SELECT fecha, fecha-row_number() OVER (ORDER BY fecha)::int AS inicio FROM fechas
            ), tramos AS (
                SELECT count(*) AS dias,max(fecha) AS fin FROM islas GROUP BY inicio
            )
            SELECT coalesce(max(dias),0) AS mejor,
                   coalesce(max(dias) FILTER (WHERE fin>=?),0) AS actual FROM tramos
            """,user,today,today.minusDays(1));
        return Map.of("hoy",today.toString(),"desde",first.toString(),
            "actual",rachas.get("actual"),"mejor",rachas.get("mejor"),"dias",days);
    }
    List<Map<String,Object>> personalRecords(long user) {
        // Volumen comparable por sesión y ejercicio: suma de kg normalizados × repeticiones.
        return db.queryForList("""
            WITH tramos AS (
                SELECT s.id_sesion AS sesion,s.fecha_entrenamiento AS fecha,
                    COALESCE(s.finalizado_en,s.hora_fin,s.fecha_creacion) AS fin,
                    e.id_ejercicio_realizado AS ejercicio, e.nombre_realizado_snapshot AS nombre,
                    round(t.carga_kg_normalizada,2) AS kg,t.repeticiones AS reps
                FROM sesiones_entrenamiento s JOIN sesion_ejercicios e USING(id_sesion)
                JOIN serie_tramos t USING(id_sesion_ejercicio)
                WHERE s.id_usuario=? AND s.estado='COMPLETADO'
                    AND t.carga_kg_normalizada>=0 AND t.repeticiones BETWEEN 1 AND 50
                    AND NOT EXISTS (
                        SELECT FROM sesion_ejercicios x WHERE x.id_sesion=s.id_sesion
                        AND (SELECT count(*) FROM series_entrenamiento a
                            WHERE a.id_sesion_ejercicio=x.id_sesion_ejercicio
                              AND a.repeticiones BETWEEN 1 AND 50 AND a.carga IS NOT NULL)
                            < COALESCE(x.series_programadas,0)+x.series_adicionales
                    )
            ), comparables AS (
                SELECT sesion,fecha,fin,ejercicio,max(nombre) AS nombre,'CARGA' AS tipo,
                    NULL::numeric AS misma_carga,max(kg) AS valor
                FROM tramos GROUP BY sesion,fecha,fin,ejercicio HAVING max(kg)>0
                UNION ALL
                SELECT sesion,fecha,fin,ejercicio,max(nombre),'REPETICIONES',kg,max(reps)::numeric
                FROM tramos GROUP BY sesion,fecha,fin,ejercicio,kg
                UNION ALL
                SELECT sesion,fecha,fin,ejercicio,max(nombre),'VOLUMEN',NULL::numeric,sum(kg*reps)
                FROM tramos GROUP BY sesion,fecha,fin,ejercicio HAVING sum(kg*reps)>0
            ), maximos AS (
                SELECT *,max(valor) OVER (
                    PARTITION BY ejercicio,tipo,misma_carga ORDER BY fin,sesion
                    ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING
                ) AS anterior FROM comparables
            )
            SELECT m.sesion,m.fecha::text AS fecha,m.ejercicio,
                COALESCE(m.nombre,e.nombre) AS nombre,m.tipo,m.misma_carga AS "mismaCarga",
                m.valor,m.anterior,m.valor-m.anterior AS mejora,
                (SELECT string_agg(g.nombre, ', ' ORDER BY g.nombre)
                  FROM ejercicios_musculos x JOIN grupos_musculares g USING(id_grupo_muscular)
                  WHERE x.id_ejercicio=m.ejercicio AND x.tipo_participacion='PRINCIPAL') AS musculos,
                (SELECT min(g.codigo) FROM ejercicios_musculos x JOIN grupos_musculares g USING(id_grupo_muscular)
                  WHERE x.id_ejercicio=m.ejercicio AND x.tipo_participacion='PRINCIPAL') AS "codigoMusculo",
                (SELECT string_agg(g.codigo, ',') FROM ejercicios_musculos x JOIN grupos_musculares g USING(id_grupo_muscular)
                  WHERE x.id_ejercicio=m.ejercicio AND x.tipo_participacion='PRINCIPAL') AS "codigosGrupos"
            FROM maximos m JOIN ejercicios e ON e.id_ejercicio=m.ejercicio
            WHERE m.anterior IS NULL OR m.valor>m.anterior
            ORDER BY m.fin DESC,m.sesion DESC,(m.anterior IS NULL),m.ejercicio,m.tipo,m.misma_carga
            """,user);
    }
    public Map<String,Object> current(long user) {
        var ids=db.queryForList("SELECT id_sesion FROM sesiones_entrenamiento WHERE id_usuario=? AND estado IN ('EN_PROGRESO','PENDIENTE_COMPLETAR') ORDER BY (estado='EN_PROGRESO') DESC,fecha_creacion DESC LIMIT 1",Long.class,user);
        return ids.isEmpty() ? Map.of() : session(user,ids.getFirst());
    }
    public Map<String,Object> start(long user,LocalDate date,String zona,boolean english) {
        lock(user);
        requireUncompletedDay(user,date);
        var running=current(user); if(!running.isEmpty()) return running;
        var t=today(user,date); if(!"RUTINA".equals(t.get("estado"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"No hay una rutina programada para hoy.");
        @SuppressWarnings("unchecked") var r=(Map<String,Object>)t.get("rutina");
        @SuppressWarnings("unchecked") var exercises=(List<Map<String,Object>>)r.get("ejercicios");
        if(exercises.isEmpty()) throw invalid();
        for(var e:exercises) accessible(user,number(e,"idEjercicio"),true);
        long id=db.queryForObject("""
            INSERT INTO sesiones_entrenamiento(id_usuario,id_rutina_origen,id_plan_dia_origen,fecha_entrenamiento,hora_inicio,nombre_rutina_snapshot,dia_plan_snapshot,zona_entrenamiento,id_solicitud_ia)
            VALUES (?,?,?,?,CURRENT_TIMESTAMP,?,?,?,(
                SELECT id_solicitud FROM solicitudes_rutina_ia
                WHERE id_usuario=? AND id_rutina_guardada=? AND decision_usuario='GUARDADA' AND decision_en IS NOT NULL
                ORDER BY id_solicitud DESC LIMIT 1
            )) RETURNING id_sesion
            """,Long.class,user,r.get("id"),t.get("idPlanDia"),date,r.get("nombre"),t.get("dia"),zona,user,r.get("id"));
        db.update("""
            INSERT INTO sesion_ejercicios(id_sesion,id_rutina_ejercicio_origen,id_ejercicio_planificado,id_ejercicio_realizado,orden_ejercicio,nombre_planificado_snapshot,nombre_realizado_snapshot,series_programadas,repeticiones_min,repeticiones_max,descanso_segundos,unidad_programada,notas)
            SELECT ?,re.id_rutina_ejercicio,re.id_ejercicio,re.id_ejercicio,re.orden_ejercicio,CASE WHEN ? THEN COALESCE(e.nombre_en,e.nombre) ELSE e.nombre END,CASE WHEN ? THEN COALESCE(e.nombre_en,e.nombre) ELSE e.nombre END,re.series_programadas,re.repeticiones_min,re.repeticiones_max,re.descanso_segundos,re.unidad_carga_preferida,re.observaciones
            FROM rutina_ejercicios re JOIN ejercicios e USING(id_ejercicio) WHERE re.id_rutina=?
            """,id,english,english,r.get("id"));
        return session(user,id);
    }
    public Map<String,Object> session(long user,long id) {
        var s=one("""
            SELECT id_sesion AS id,nombre_rutina_snapshot AS nombre,estado,to_char(hora_inicio,'YYYY-MM-DD"T"HH24:MI:SS.MSTZH:TZM') AS inicio,to_char(hora_fin,'YYYY-MM-DD"T"HH24:MI:SS.MSTZH:TZM') AS fin,
            duracion_segundos AS duracion,fecha_entrenamiento::text AS fecha,
            (id_solicitud_ia IS NOT NULL AND estado='COMPLETADO' AND NOT EXISTS (
                SELECT 1 FROM evaluaciones_experiencia_ia ev WHERE ev.id_sesion=sesiones_entrenamiento.id_sesion
            )) AS "evaluacionIaDisponible" FROM sesiones_entrenamiento WHERE id_usuario=? AND id_sesion=?
            """,user,id);
        var exercises=db.queryForList("""
            SELECT se.id_sesion_ejercicio AS id,id_ejercicio_planificado AS planificado,id_ejercicio_realizado AS realizado,
            nombre_realizado_snapshot AS nombre,nombre_planificado_snapshot AS "nombrePlanificado",es_sustitucion AS sustitucion,orden_ejercicio AS orden,
            COALESCE(series_programadas,0)+series_adicionales AS series,repeticiones_min AS "repsMin",repeticiones_max AS "repsMax",descanso_segundos AS descanso,unidad_programada AS unidad,se.notas,se.series_programadas AS "seriesProgramadas",se.series_adicionales AS "seriesAdicionales",ex.icono,
            (SELECT string_agg(g.codigo,',' ORDER BY g.nombre) FROM ejercicios_musculos em JOIN grupos_musculares g USING(id_grupo_muscular) WHERE em.id_ejercicio=ex.id_ejercicio AND em.tipo_participacion='PRINCIPAL' AND g.activo) AS "codigoMusculo",
            (SELECT string_agg(q.codigo,',' ORDER BY q.nombre) FROM ejercicios_equipamientos eq JOIN equipamientos q USING(id_equipamiento) WHERE eq.id_ejercicio=ex.id_ejercicio AND q.activo) AS "codigoEquipo",
            (SELECT m.recurso_url FROM ejercicios_multimedia m WHERE m.id_ejercicio=ex.id_ejercicio AND m.activo AND m.tipo='IMAGEN' ORDER BY (m.recurso_url LIKE '/api/v1/%') DESC,m.orden,m.id_multimedia LIMIT 1) AS imagen
            FROM sesion_ejercicios se JOIN ejercicios ex ON ex.id_ejercicio=se.id_ejercicio_realizado WHERE se.id_sesion=? ORDER BY orden_ejercicio
            """,id);
        var sets=db.queryForList("""
            SELECT st.id_serie AS id,st.id_sesion_ejercicio AS ejercicio,st.numero_serie AS numero,st.repeticiones,st.carga,st.unidad_carga AS unidad,st.duracion_segundos AS duracion,st.notas,st.rir,
                   q.codigo AS "contextoEquipo",c.identificacion AS "contextoIdentificacion",
                   c.configuracion AS "contextoConfiguracion",c.convencion AS "contextoConvencion",
                   c.asistencia_kg AS "contextoAsistencia",c.peso_corporal_kg AS "contextoPeso"
            FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio)
            LEFT JOIN configuraciones_carga_serie c USING(id_serie)
            LEFT JOIN equipamientos q USING(id_equipamiento) WHERE e.id_sesion=? ORDER BY st.numero_serie
            """,id);
        var segments=db.queryForList("""
            SELECT d.id_serie AS serie,d.orden,d.repeticiones,d.carga,d.unidad_carga AS unidad,d.duracion_segundos AS duracion,d.notas
            FROM serie_segmentos d JOIN series_entrenamiento st USING(id_serie) JOIN sesion_ejercicios e USING(id_sesion_ejercicio)
            WHERE e.id_sesion=? ORDER BY d.orden
            """,id);
        for(var st:sets) {
            st.put("segmentos",segments.stream().filter(d -> d.get("serie").equals(st.get("id"))).toList());
            var contexto = new LinkedHashMap<String,Object>();
            contexto.put("equipo",st.remove("contextoEquipo"));
            contexto.put("identificacion",st.remove("contextoIdentificacion"));
            contexto.put("configuracion",st.remove("contextoConfiguracion"));
            contexto.put("convencion",st.remove("contextoConvencion"));
            contexto.put("asistenciaKg",st.remove("contextoAsistencia"));
            contexto.put("pesoCorporalKg",st.remove("contextoPeso"));
            if(contexto.get("equipo")!=null) st.put("contextoCarga",contexto);
        }
        for(var e:exercises) {
            e.put("registros",sets.stream().filter(st -> st.get("ejercicio").equals(e.get("id"))).toList());
            e.put("icono",com.fittrack.backend.ejercicios.IconoEjercicio.resolver((String)e.get("icono"),Arrays.asList(Objects.toString(e.get("codigoMusculo"),"").split(",")),Arrays.asList(Objects.toString(e.get("codigoEquipo"),"").split(","))));
            e.put("multimedia",e.get("imagen")==null ? List.of() : List.of(Map.of("tipo","IMAGEN","recursoUrl",e.get("imagen"))));
        }
        long target=exercises.stream().mapToLong(e -> number(e,"series")).sum();
        long done=exercises.stream().filter(e -> sets.stream().anyMatch(st -> st.get("ejercicio").equals(e.get("id")))).count();
        long extra=sets.stream().filter(st -> exercises.stream().anyMatch(e -> e.get("id").equals(st.get("ejercicio")) && number(st,"numero")>(e.get("seriesProgramadas")==null?0:number(e,"seriesProgramadas")))).count();
        var volume=db.queryForObject("SELECT COALESCE(sum(st.carga_kg_normalizada*st.repeticiones),0) FROM serie_tramos st JOIN sesion_ejercicios e USING(id_sesion_ejercicio) WHERE e.id_sesion=?",BigDecimal.class,id);
        var groups=db.queryForList("SELECT DISTINCT g.codigo,g.nombre FROM sesion_ejercicios e JOIN ejercicios_musculos m ON m.id_ejercicio=e.id_ejercicio_realizado AND m.tipo_participacion='PRINCIPAL' JOIN grupos_musculares g USING(id_grupo_muscular) WHERE e.id_sesion=? AND EXISTS(SELECT 1 FROM series_entrenamiento st WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio) ORDER BY g.nombre",id);
        s.put("resumen",Map.of("ejercicios",done,"series",sets.size(),"seriesObjetivo",target,"seriesFaltantes",Math.max(0,target-sets.size()),"seriesAdicionales",extra,"volumen",volume,"grupos",groups));
        s.put("ejercicios",exercises); return s;
    }
    private void writable(long user,long id) {
        var s=sessions.findByIdAndUsuario(id,user).orElseThrow(EntrenamientoRepository::absent);
        if(!Set.of("EN_PROGRESO","PENDIENTE_COMPLETAR").contains(s.estado)) throw new ResponseStatusException(HttpStatus.CONFLICT,"La sesión ya está cerrada.");
    }
    Map<String,Object> withPreviousSets(long user, Map<String,Object> session) {
        if (!"EN_PROGRESO".equals(session.get("estado")) && !"PENDIENTE_COMPLETAR".equals(session.get("estado"))) return session;
        var rows = db.queryForList("""
            SELECT current_exercise.id_sesion_ejercicio AS ejercicio, st.numero_serie AS numero,
                   st.repeticiones, st.carga, st.unidad_carga AS unidad, st.duracion_segundos AS duracion
            FROM sesion_ejercicios current_exercise
            JOIN LATERAL (
                SELECT previous_exercise.id_sesion_ejercicio
                FROM sesiones_entrenamiento previous_session
                JOIN sesion_ejercicios previous_exercise USING(id_sesion)
                WHERE previous_session.id_usuario = ? AND previous_session.estado = 'COMPLETADO'
                    AND previous_session.id_sesion <> current_exercise.id_sesion
                    AND previous_exercise.id_ejercicio_realizado = current_exercise.id_ejercicio_realizado
                    AND EXISTS (SELECT 1 FROM series_entrenamiento st
                        WHERE st.id_sesion_ejercicio = previous_exercise.id_sesion_ejercicio)
                ORDER BY previous_session.hora_fin DESC NULLS LAST, previous_session.id_sesion DESC,
                    previous_exercise.id_sesion_ejercicio DESC
                LIMIT 1
            ) previous ON true
            JOIN series_entrenamiento st ON st.id_sesion_ejercicio = previous.id_sesion_ejercicio
            WHERE current_exercise.id_sesion = ?
            ORDER BY current_exercise.id_sesion_ejercicio, st.numero_serie
            """, user, session.get("id"));
        @SuppressWarnings("unchecked")
        var exercises = (List<Map<String,Object>>) session.get("ejercicios");
        for (var exercise : exercises) {
            exercise.put("registrosAnteriores", rows.stream()
                    .filter(row -> row.get("ejercicio").equals(exercise.get("id"))).toList());
        }
        return session;
    }
    public Map<String,Object> saveSet(long user,long id,long exercise,int number,Serie r) {
        lock(user); writable(user,id);
        var e=one("SELECT COALESCE(series_programadas,0)+series_adicionales AS series FROM sesion_ejercicios WHERE id_sesion=? AND id_sesion_ejercicio=?",id,exercise);
        if(number<1 || number>number(e,"series")) throw invalid();
        validateSegment(r.repeticiones(),r.carga(),r.unidad(),r.duracion());
        var drops=r.segmentos()==null ? List.<Segmento>of() : r.segmentos();
        for(var d:drops) validateSegment(d.repeticiones(),d.carga(),d.unidad(),d.duracion());
        var contexto=r.contextoCarga();
        Long equipo=null;
        if(contexto!=null) {
            equipo=db.queryForList("""
                SELECT q.id_equipamiento FROM sesion_ejercicios e
                JOIN ejercicios_equipamientos eq ON eq.id_ejercicio=e.id_ejercicio_realizado
                JOIN equipamientos q USING(id_equipamiento)
                WHERE e.id_sesion=? AND e.id_sesion_ejercicio=? AND q.activo AND q.codigo=?
                """,Long.class,id,exercise,contexto.equipo()).stream().findFirst().orElseThrow(EntrenamientoRepository::invalid);
            boolean corporal=contexto.convencion()==ConvencionCarga.CORPORAL;
            if (corporal!="CORPORAL".equals(contexto.equipo())
                    || !corporal && (contexto.asistenciaKg()!=null || contexto.pesoCorporalKg()!=null || r.carga()==null || r.carga().signum()<=0)
                    || contexto.convencion()==ConvencionCarga.POR_MANCUERNA && !"MANCUERNAS".equals(contexto.equipo())
                    || corporal && contexto.asistenciaKg()!=null && contexto.asistenciaKg().signum()>0 && r.carga()!=null && r.carga().signum()>0)
                throw invalid();
        }
        String unidad = r.unidad()==null ? null : r.unidad().name();
        boolean cargaCambiada = Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM series_entrenamiento
                WHERE id_sesion_ejercicio=? AND numero_serie=?
                AND (carga IS DISTINCT FROM CAST(? AS numeric) OR unidad_carga IS DISTINCT FROM CAST(? AS varchar)))
            """,Boolean.class,exercise,number,r.carga(),unidad));
        long serie=db.queryForObject("""
            INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones,carga,unidad_carga,carga_kg_normalizada,duracion_segundos,notas)
            VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(id_sesion_ejercicio,numero_serie) DO UPDATE SET repeticiones=EXCLUDED.repeticiones,carga=EXCLUDED.carga,unidad_carga=EXCLUDED.unidad_carga,carga_kg_normalizada=EXCLUDED.carga_kg_normalizada,duracion_segundos=EXCLUDED.duracion_segundos,notas=EXCLUDED.notas,fecha_registro=CURRENT_TIMESTAMP RETURNING id_serie
            """,Long.class,exercise,number,r.repeticiones(),r.carga(),unidad,kg(r.carga(),r.unidad()),r.duracion(),r.notas());
        // Omitted by old clients preserves the recorded value; explicit null clears it.
        if(r.rirEnviado())db.update("UPDATE series_entrenamiento SET rir=? WHERE id_serie=?",r.rir(),serie);
        if(contexto==null) {
            if(r.contextoEnviado() || cargaCambiada)
                db.update("DELETE FROM configuraciones_carga_serie WHERE id_serie=?",serie);
        } else {
            db.update("""
                INSERT INTO configuraciones_carga_serie
                    (id_serie,id_equipamiento,identificacion,configuracion,convencion,asistencia_kg,peso_corporal_kg)
                VALUES (?,?,NULLIF(btrim(?),''),btrim(?),?,?,?)
                ON CONFLICT (id_serie) DO UPDATE SET id_equipamiento=EXCLUDED.id_equipamiento,
                    identificacion=EXCLUDED.identificacion,configuracion=EXCLUDED.configuracion,
                    convencion=EXCLUDED.convencion,asistencia_kg=EXCLUDED.asistencia_kg,peso_corporal_kg=EXCLUDED.peso_corporal_kg
                """,serie,equipo,contexto.identificacion(),contexto.configuracion(),contexto.convencion().name(),
                contexto.asistenciaKg(),contexto.pesoCorporalKg());
        }
        db.update("DELETE FROM serie_segmentos WHERE id_serie=?",serie);
        int order=1;
        for(var d:drops) db.update("INSERT INTO serie_segmentos(id_serie,orden,repeticiones,carga,unidad_carga,carga_kg_normalizada,duracion_segundos,notas) VALUES (?,?,?,?,?,?,?,?)",serie,++order,d.repeticiones(),d.carga(),d.unidad()==null ? null : d.unidad().name(),kg(d.carga(),d.unidad()),d.duracion(),d.notas());
        return session(user,id);
    }
    private static void validateSegment(Integer reps,BigDecimal load,Unidad unit,Integer duration) {
        if((load==null)!=(unit==null) || reps==null && duration==null && (load==null || load.signum()<=0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Registra al menos un dato de la serie antes de completarla.");
    }
    private static BigDecimal kg(BigDecimal load,Unidad unit) {
        return load==null ? null : load.multiply(unit==Unidad.LB ? new BigDecimal("0.45359237") : BigDecimal.ONE).setScale(2,RoundingMode.HALF_UP);
    }
    public Map<String,Object> remove(long user,long id,long exercise,int number) {
        lock(user); writable(user,id);
        var count=one("""
            SELECT COALESCE(series_programadas,0) AS programadas, series_adicionales AS adicionales
            FROM sesion_ejercicios WHERE id_sesion=? AND id_sesion_ejercicio=?
            """,id,exercise);
        long planned=number(count,"programadas"), extra=number(count,"adicionales");
        if(number<1 || number>planned+extra || planned+extra<=1) throw invalid();
        db.update("DELETE FROM series_entrenamiento WHERE id_sesion_ejercicio=? AND numero_serie=?",exercise,number);
        // Mover en orden ascendente deja libre cada posición antes de reutilizarla.
        var later=db.queryForList("""
            SELECT numero_serie FROM series_entrenamiento
            WHERE id_sesion_ejercicio=? AND numero_serie>? ORDER BY numero_serie
            """,Integer.class,exercise,number);
        for(int position:later) db.update("""
            UPDATE series_entrenamiento SET numero_serie=? WHERE id_sesion_ejercicio=? AND numero_serie=?
            """,position-1,exercise,position);
        db.update("""
            UPDATE sesion_ejercicios SET series_programadas=?, series_adicionales=?
            WHERE id_sesion_ejercicio=?
            """,number<=planned && planned>1 ? planned-1 : planned,
                number<=planned && planned>1 ? extra : extra-1,exercise);
        return session(user,id);
    }

    public Map<String,Object> extra(long user,long id,long exercise) {
        lock(user); writable(user,id);
        var e=one("SELECT COALESCE(series_programadas,0)+series_adicionales AS series FROM sesion_ejercicios WHERE id_sesion=? AND id_sesion_ejercicio=?",id,exercise);
        if(number(e,"series")>=200) throw invalid();
        db.update("UPDATE sesion_ejercicios SET series_adicionales=series_adicionales+1 WHERE id_sesion_ejercicio=?",exercise);
        return session(user,id);
    }
    public Map<String,Object> substitute(long user,long id,long exercise,long replacement) {
        lock(user); writable(user,id); accessible(user,replacement);
        var e=one("SELECT id_ejercicio_planificado AS planificado FROM sesion_ejercicios WHERE id_sesion=? AND id_sesion_ejercicio=?",id,exercise);
        if(db.queryForObject("SELECT count(*) FROM series_entrenamiento WHERE id_sesion_ejercicio=?",Integer.class,exercise)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Sustituye antes de registrar series.");
        db.update("UPDATE sesion_ejercicios SET id_ejercicio_realizado=?,nombre_realizado_snapshot=(SELECT nombre FROM ejercicios WHERE id_ejercicio=?),es_sustitucion=? WHERE id_sesion_ejercicio=?",replacement,replacement,replacement!=number(e,"planificado"),exercise);
        return session(user,id);
    }
    record CierreGuardado(Map<String,Object> sesion, boolean completadoNuevo) {}
    private List<Long> completedDay(long user, LocalDate date) {
        return db.queryForList("""
            SELECT id_sesion FROM sesiones_entrenamiento WHERE id_usuario=? AND fecha_entrenamiento=?
                AND estado='COMPLETADO' ORDER BY id_sesion DESC LIMIT 1
            """,Long.class,user,date);
    }
    private static ResponseStatusException completedDayConflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,"El entrenamiento de esta jornada ya está completado.");
    }
    private void requireUncompletedDay(long user, LocalDate date) {
        if (!completedDay(user,date).isEmpty()) throw completedDayConflict();
    }

    CierreGuardado close(long user,long id,Estado state) {
        lock(user); var s=session(user,id);
        if(state.name().equals(s.get("estado"))) return new CierreGuardado(s,false);
        writable(user,id);
        if(state==Estado.COMPLETADO) {
            requireUncompletedDay(user,LocalDate.parse((String)s.get("fecha")));
            boolean complete = Boolean.TRUE.equals(db.queryForObject("""
                SELECT count(*)>0 AND bool_and(
                    (SELECT count(*) FROM series_entrenamiento st
                       WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio
                         AND st.numero_serie BETWEEN 1 AND COALESCE(e.series_programadas,0)+e.series_adicionales
                         AND st.repeticiones BETWEEN 1 AND 50 AND st.carga IS NOT NULL)
                    = COALESCE(e.series_programadas,0)+e.series_adicionales)
                FROM sesion_ejercicios e WHERE e.id_sesion=?
                """,Boolean.class,id));
            if (!complete) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Completa los campos para continuar");
        }
        db.update("""
            UPDATE sesiones_entrenamiento SET estado=?,hora_fin=COALESCE(hora_fin,CURRENT_TIMESTAMP),
                duracion_segundos=COALESCE(duracion_segundos,GREATEST(0,EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP-hora_inicio))::int)),
                finalizado_en=CASE WHEN ? THEN clock_timestamp() ELSE finalizado_en END,
                fecha_actualizacion=CURRENT_TIMESTAMP WHERE id_sesion=?
            """,state.name(),state==Estado.COMPLETADO,id);
        return new CierreGuardado(session(user,id),state==Estado.COMPLETADO);
    }
    record AvisoAyer(String estado, Long sesion, List<Long> grupos) {}

    List<AvisoAyer> avisosAyer(long usuario, LocalDate ayer, List<Long> grupos) {
        if (grupos.isEmpty()) return List.of();
        var coincidencias = db.query("""
                WITH ayer AS (SELECT CAST(? AS bigint) usuario, CAST(? AS date) fecha, CAST(? AS varchar) dia)
                SELECT CASE WHEN s.estado='COMPLETADO' THEN 'COMPLETADO' ELSE 'INCOMPLETO' END estado,
                       s.id_sesion, m.id_grupo_muscular
                FROM ayer a JOIN sesiones_entrenamiento s ON s.id_usuario=a.usuario AND s.fecha_entrenamiento=a.fecha
                JOIN sesion_ejercicios e USING(id_sesion)
                JOIN ejercicios_musculos m ON m.id_ejercicio=e.id_ejercicio_realizado
                WHERE s.estado IN ('COMPLETADO','EN_PROGRESO','PENDIENTE_COMPLETAR')
                  AND (s.estado<>'COMPLETADO' OR EXISTS (
                      SELECT 1 FROM series_entrenamiento st WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio))
                UNION ALL
                SELECT 'PROGRAMADO',NULL,m.id_grupo_muscular
                FROM ayer a JOIN planes_entrenamiento p ON p.id_usuario=a.usuario
                JOIN plan_dias d ON d.id_plan=p.id_plan AND d.dia_semana=a.dia AND NOT d.es_descanso
                JOIN rutina_ejercicios e ON e.id_rutina=d.id_rutina
                JOIN ejercicios_musculos m USING(id_ejercicio)
                WHERE p.estado IN ('ACTIVO','ARCHIVADO') AND p.fecha_inicio<=a.fecha
                  AND (p.fecha_fin IS NULL OR (p.estado='ARCHIVADO' AND p.fecha_fin>a.fecha)
                       OR (p.estado='ACTIVO' AND p.fecha_fin>=a.fecha))
                  AND NOT EXISTS (SELECT 1 FROM sesiones_entrenamiento s WHERE s.id_usuario=a.usuario
                      AND s.fecha_entrenamiento=a.fecha AND s.id_plan_dia_origen=d.id_plan_dia)
                """, (r,i) -> new AvisoAyer(r.getString(1),r.getObject(2,Long.class),List.of(r.getLong(3))),
                usuario,ayer,Dia.values()[ayer.getDayOfWeek().getValue()-1].name());
        var resultado = new LinkedHashMap<AvisoAyer,Set<Long>>();
        var registrados = new HashSet<Long>();
        for (var aviso : coincidencias) if (!"PROGRAMADO".equals(aviso.estado())) registrados.addAll(aviso.grupos());
        for (var aviso : coincidencias) {
            long grupo = aviso.grupos().getFirst();
            if (!grupos.contains(grupo) || "PROGRAMADO".equals(aviso.estado()) && registrados.contains(grupo)) continue;
            var clave = new AvisoAyer(aviso.estado(),"INCOMPLETO".equals(aviso.estado())?aviso.sesion():null,List.of());
            resultado.computeIfAbsent(clave,k->new TreeSet<>()).add(grupo);
        }
        return resultado.entrySet().stream().map(e->new AvisoAyer(e.getKey().estado(),e.getKey().sesion(),List.copyOf(e.getValue())))
                .sorted(Comparator.comparing(AvisoAyer::estado).thenComparing(a->Objects.requireNonNullElse(a.sesion(),0L))).toList();
    }

    PersonalizacionJornada.Contexto contextoAutomatico(long usuario,
            com.fittrack.backend.perfiles.PerfilResponse perfil, java.time.ZonedDateTime ahora) {
        var hoy = ahora.toLocalDate();
        var exposiciones = db.query("""
            SELECT m.id_grupo_muscular,m.tipo_participacion,s.fecha_entrenamiento,s.hora_fin,count(*) AS series
            FROM sesiones_entrenamiento s JOIN sesion_ejercicios e USING(id_sesion)
            JOIN series_entrenamiento st USING(id_sesion_ejercicio)
            JOIN ejercicios_musculos m ON m.id_ejercicio=e.id_ejercicio_realizado
            WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.fecha_entrenamiento BETWEEN ? AND ?
            GROUP BY m.id_grupo_muscular,m.tipo_participacion,s.fecha_entrenamiento,s.hora_fin
            """, (r,i) -> new PersonalizacionJornada.Exposicion(r.getLong(1), "PRINCIPAL".equals(r.getString(2)),
                r.getObject(3,LocalDate.class),r.getObject(4,OffsetDateTime.class),r.getInt(5)),
                usuario,hoy.minusDays(6),hoy);
        var plan = new ArrayList<PersonalizacionJornada.Planificado>();
        for (int dia = 0; dia < 3; dia++) {
            var fecha = hoy.plusDays(dia);
            var grupos = db.queryForList("""
                SELECT DISTINCT m.id_grupo_muscular
                FROM planes_entrenamiento p JOIN plan_dias d USING(id_plan)
                JOIN rutinas r USING(id_rutina) JOIN rutina_ejercicios e USING(id_rutina)
                JOIN ejercicios_musculos m USING(id_ejercicio)
                WHERE p.id_usuario=? AND p.estado='ACTIVO' AND p.fecha_inicio<=?
                AND r.id_usuario=p.id_usuario AND r.activa
                AND (p.fecha_fin IS NULL OR p.fecha_fin>=?) AND d.dia_semana=? AND NOT d.es_descanso
                AND m.tipo_participacion='PRINCIPAL' AND NOT EXISTS (
                  SELECT 1 FROM sesiones_entrenamiento s WHERE s.id_usuario=p.id_usuario
                  AND s.estado='COMPLETADO' AND s.fecha_entrenamiento=? AND s.id_plan_dia_origen=d.id_plan_dia)
                """,Long.class,usuario,fecha,fecha,Dia.values()[fecha.getDayOfWeek().getValue()-1].name(),fecha);
            plan.add(new PersonalizacionJornada.Planificado(dia,Set.copyOf(grupos)));
        }
        var cargas = db.query("""
            SELECT e.id_ejercicio_realizado,s.fecha_entrenamiento,t.carga_kg_normalizada,t.repeticiones,
                   s.id_sesion,t.id_serie,t.carga,t.unidad_carga,s.hora_fin,
                   q.codigo,c.identificacion,c.configuracion,c.convencion,c.asistencia_kg,c.peso_corporal_kg,base.rir
            FROM sesiones_entrenamiento s JOIN sesion_ejercicios e USING(id_sesion)
            JOIN serie_tramos t USING(id_sesion_ejercicio)
            JOIN series_entrenamiento base ON base.id_serie=t.id_serie
            LEFT JOIN configuraciones_carga_serie c ON c.id_serie=t.id_serie
            LEFT JOIN equipamientos q USING(id_equipamiento)
            WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.fecha_entrenamiento BETWEEN ? AND ?
            AND t.repeticiones>0 AND t.orden=1
            AND NOT EXISTS (SELECT 1 FROM serie_tramos extra WHERE extra.id_serie=t.id_serie AND extra.orden>1)
            """, (r,i) -> new PersonalizacionJornada.SeriePrevia(r.getLong(1),r.getObject(2,LocalDate.class),
                r.getBigDecimal(3),r.getInt(4),r.getLong(5),r.getLong(6),r.getBigDecimal(7),r.getString(8),
                r.getObject(9,OffsetDateTime.class),r.getString(10),r.getString(11),r.getString(12),r.getString(13),
                r.getBigDecimal(14),r.getBigDecimal(15),r.getObject(16,Integer.class)),
                usuario,hoy.minusDays(41),hoy);
        boolean descansoHoy = Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM planes_entrenamiento p JOIN plan_dias d USING(id_plan)
                WHERE p.id_usuario=? AND p.estado='ACTIVO' AND p.fecha_inicio<=?
                AND (p.fecha_fin IS NULL OR p.fecha_fin>=?) AND d.dia_semana=? AND d.es_descanso)
            """,Boolean.class,usuario,hoy,hoy,Dia.values()[hoy.getDayOfWeek().getValue()-1].name()));
        var codigos = new HashMap<String,Long>();
        db.query("SELECT codigo,id_grupo_muscular FROM grupos_musculares WHERE codigo IS NOT NULL", r -> {
            String codigo = r.getString(1);
            codigos.put("CORE".equals(codigo) ? "ABDOMINALES" : codigo,r.getLong(2));
        });
        var preferencias = db.query("""
                SELECT inicio_gradual,limitar_equipo FROM preferencias_entrenamiento_web WHERE id_usuario=?
                """,(r,i) -> List.of(r.getBoolean(1),r.getBoolean(2)),usuario)
                .stream().findFirst().orElse(List.of(false,false));
        record Medicion(BigDecimal peso, OffsetDateTime fecha) {}
        var medicion = db.query("""
                SELECT peso_kg,fecha_medicion FROM mediciones_corporales WHERE id_usuario=?
                ORDER BY (peso_kg BETWEEN 1 AND 500 AND fecha_medicion<=?) DESC,
                         fecha_medicion DESC,id_medicion DESC LIMIT 1
                """, (r,i) -> new Medicion(r.getBigDecimal(1),r.getObject(2,OffsetDateTime.class)),
                usuario,ahora.toOffsetDateTime()).stream().findFirst().orElse(new Medicion(null,null));
        var perfilJornada = new com.fittrack.backend.perfiles.PerfilResponse(
                perfil.identidad(),perfil.nombre(),perfil.apellidos(),perfil.nombreUsuario(),perfil.fechaNacimiento(),
                perfil.edad(),perfil.estaturaCm(),medicion.peso(),perfil.nivelExperiencia(),perfil.disponibilidadSemanal(),
                perfil.objetivos(),perfil.genero(),perfil.perfilCompleto());
        return new PersonalizacionJornada.Contexto(ahora,perfilJornada,exposiciones,plan,cargas,codigos,descansoHoy,
                preferencias.get(0),preferencias.get(1),medicion.fecha());
    }

    LocalDate ultimoDiaCompletado(long usuario, LocalDate hoy) {
        var ultima = db.queryForObject("""
            SELECT max(fecha_entrenamiento) FROM sesiones_entrenamiento
            WHERE id_usuario=? AND estado='COMPLETADO' AND fecha_entrenamiento<=?
            """, LocalDate.class, usuario, hoy);
        return ultima == null ? hoy : ultima;
    }

    private static final String SESIONES_DASHBOARD = """
        SELECT id_sesion, fecha_entrenamiento, hora_inicio, hora_fin, nombre_rutina_snapshot, duracion_segundos
        FROM sesiones_entrenamiento
        WHERE id_usuario=? AND estado='COMPLETADO' AND fecha_entrenamiento BETWEEN ? AND ?
        """;

    Map<String,Object> dashboard(long usuario, String zona, LocalDate hoy, EntrenamientoService.AlcanceProgreso alcance,
                                ComparacionProgreso.Periodo rango, ComparacionProgreso.Ventana comparacion, Long ejercicio) {
        var datos = new LinkedHashMap<String,Object>();
        var args = new Object[]{usuario, rango.inicio(), rango.fin()};
        boolean diario = alcance == EntrenamientoService.AlcanceProgreso.DIA || alcance == EntrenamientoService.AlcanceProgreso.ULTIMO;
        if (ejercicio != null) {
            datos.put("sesionesDetalle", sesionesDashboard(args, ejercicio));
            datos.put("evolucion", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
            )
            SELECT fecha_entrenamiento::text AS fecha, max(t.repeticiones) AS repeticiones,
                count(DISTINCT sesiones.id_sesion) AS sesiones,
                count(DISTINCT t.id_serie) AS series,
                max(t.carga_kg_normalizada) FILTER (WHERE t.carga_kg_normalizada>0) AS carga,
                sum(t.carga_kg_normalizada*t.repeticiones) FILTER (WHERE t.carga_kg_normalizada>0) AS volumen
            FROM sesiones JOIN sesion_ejercicios e USING(id_sesion) JOIN serie_tramos t USING(id_sesion_ejercicio)
            WHERE e.id_ejercicio_realizado=? GROUP BY fecha_entrenamiento ORDER BY fecha_entrenamiento
            """, usuario, rango.inicio(), rango.fin(), ejercicio));
            if (alcance == EntrenamientoService.AlcanceProgreso.HISTORICO)
                datos.put("comparacionHistorica", comparacionHistorica(usuario, rango, ejercicio));
            return datos;
        }
        datos.put("hoy", hoy);
        datos.put("inicio", rango.inicio());
        datos.put("fin", rango.fin());
        datos.put("totales", one("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
            ), actividad AS (
                SELECT count(DISTINCT e.id_ejercicio_realizado) AS ejercicios,
                    count(DISTINCT e.id_sesion_ejercicio) AS "ejerciciosRealizados",
                    count(DISTINCT t.id_serie) AS series, sum(t.repeticiones) AS repeticiones,
                    sum(t.carga_kg_normalizada*t.repeticiones) FILTER (WHERE t.carga_kg_normalizada>0) AS volumen
                FROM sesiones JOIN sesion_ejercicios e USING(id_sesion) JOIN serie_tramos t USING(id_sesion_ejercicio)
            )
            SELECT count(id_sesion) AS sesiones, count(DISTINCT fecha_entrenamiento) AS dias, min(fecha_entrenamiento)::text AS primera,
                sum(duracion_segundos) AS segundos, actividad.*
            FROM actividad LEFT JOIN sesiones ON true GROUP BY actividad.ejercicios,actividad."ejerciciosRealizados",actividad.series,actividad.repeticiones,actividad.volumen
            """, args));
        datos.put("musculos", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
            )
            SELECT g.codigo,g.nombre,count(DISTINCT e.id_sesion_ejercicio) AS realizados,count(DISTINCT t.id_serie) AS series
            FROM sesiones JOIN sesion_ejercicios e USING(id_sesion)
            JOIN ejercicios_musculos m ON m.id_ejercicio=e.id_ejercicio_realizado AND m.tipo_participacion='PRINCIPAL'
            JOIN grupos_musculares g USING(id_grupo_muscular)
            JOIN series_entrenamiento t USING(id_sesion_ejercicio)
            GROUP BY g.id_grupo_muscular ORDER BY realizados DESC,g.nombre
            """, args));
        datos.put("evolucionMuscular", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
            )
            SELECT g.codigo,fecha_entrenamiento::text AS fecha,
                count(DISTINCT e.id_sesion_ejercicio) AS realizados,
                max(t.carga_kg_normalizada) FILTER (WHERE t.carga_kg_normalizada>0) AS carga,
                sum(t.carga_kg_normalizada*t.repeticiones) FILTER (WHERE t.carga_kg_normalizada>0) AS volumen
            FROM sesiones JOIN sesion_ejercicios e USING(id_sesion)
            JOIN ejercicios_musculos m ON m.id_ejercicio=e.id_ejercicio_realizado AND m.tipo_participacion='PRINCIPAL'
            JOIN grupos_musculares g USING(id_grupo_muscular)
            JOIN serie_tramos t USING(id_sesion_ejercicio)
            GROUP BY g.codigo,fecha_entrenamiento ORDER BY fecha_entrenamiento,g.codigo
            """,args));
        datos.put("ejercicios", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
            )
            SELECT ex.id_ejercicio AS id, ex.nombre, ex.nombre_en AS "nombreEn",
                count(DISTINCT e.id_sesion_ejercicio) AS realizados,
                max(t.carga_kg_normalizada) FILTER (WHERE t.carga_kg_normalizada>0) AS "mejorCarga",
                (SELECT string_agg(g.codigo, ',' ORDER BY g.codigo) FROM ejercicios_musculos m JOIN grupos_musculares g USING(id_grupo_muscular)
                      WHERE m.id_ejercicio=ex.id_ejercicio AND m.tipo_participacion='PRINCIPAL') AS "codigosGrupos"
            FROM sesiones JOIN sesion_ejercicios e USING(id_sesion)
            JOIN ejercicios ex ON ex.id_ejercicio=e.id_ejercicio_realizado
            JOIN serie_tramos t USING(id_sesion_ejercicio)
            GROUP BY ex.id_ejercicio
            ORDER BY ex.nombre,ex.id_ejercicio
            """, args));
        if (alcance != EntrenamientoService.AlcanceProgreso.HISTORICO) datos.put("sesiones", sesionesDashboard(args, null));
        if (diario) {
            datos.put("ejerciciosDia", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
                )
                SELECT s.id_sesion AS sesion, e.id_sesion_ejercicio AS id, ex.id_ejercicio AS "idEjercicio", ex.nombre, ex.nombre_en AS "nombreEn",
                    count(DISTINCT t.id_serie) AS series, sum(t.repeticiones) AS repeticiones,
                    max(t.carga_kg_normalizada) FILTER (WHERE t.carga_kg_normalizada>0) AS carga,
                    max(c.asistencia_kg) AS asistencia
                FROM sesiones s JOIN sesion_ejercicios e USING(id_sesion)
                JOIN ejercicios ex ON ex.id_ejercicio=e.id_ejercicio_realizado
                JOIN serie_tramos t USING(id_sesion_ejercicio)
                LEFT JOIN configuraciones_carga_serie c USING(id_serie)
                GROUP BY s.id_sesion,e.id_sesion_ejercicio,ex.id_ejercicio ORDER BY s.id_sesion,e.orden_ejercicio
                """, args));
            datos.put("cambiosDia", cambiosDiarios(usuario, rango.inicio()));
            if (alcance == EntrenamientoService.AlcanceProgreso.ULTIMO) datos.put("historial", historialProgreso(usuario, null));
            return datos;
        }
        String unidad = switch (alcance) {
            case SEMANA -> "day";
            case MES -> "week";
            default -> "month";
        };
        datos.put("actividad", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
            ) SELECT date_trunc(?,fecha_entrenamiento::timestamp)::date::text AS fecha,count(*) AS sesiones,
                count(DISTINCT fecha_entrenamiento) AS dias
            FROM sesiones GROUP BY 1 ORDER BY 1
            """, usuario, rango.inicio(), rango.fin(), unidad));
        if (comparacion != null) datos.put("comparacion", compararPeriodo(usuario, comparacion));
        if (alcance == EntrenamientoService.AlcanceProgreso.SEMANA) {
            datos.put("frecuencia", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
                ) SELECT date_trunc('week',fecha_entrenamiento::timestamp)::date::text AS fecha,count(*) AS sesiones
                FROM sesiones GROUP BY 1 ORDER BY 1
                """, usuario, rango.inicio().minusWeeks(11), rango.fin()));
        }
        if (alcance == EntrenamientoService.AlcanceProgreso.HISTORICO) {
            datos.put("actividadMuscular", db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
                ), por_ejercicio AS (
                  SELECT s.id_sesion, s.fecha_entrenamiento, e.id_ejercicio_realizado,
                         count(DISTINCT t.id_serie) AS series, sum(t.repeticiones) AS repeticiones
                  FROM sesiones s JOIN sesion_ejercicios e USING(id_sesion)
                  JOIN serie_tramos t USING(id_sesion_ejercicio)
                  GROUP BY s.id_sesion,s.fecha_entrenamiento,e.id_ejercicio_realizado
                )
                SELECT g.codigo, date_trunc('month',e.fecha_entrenamiento::timestamp)::date::text AS mes,
                       max(e.fecha_entrenamiento)::text AS ultima, count(DISTINCT e.id_sesion) AS sesiones,
                       sum(e.series) AS series, sum(e.repeticiones) AS repeticiones
                FROM por_ejercicio e JOIN ejercicios_musculos m
                  ON m.id_ejercicio=e.id_ejercicio_realizado AND m.tipo_participacion='PRINCIPAL'
                JOIN grupos_musculares g USING(id_grupo_muscular)
                GROUP BY g.codigo,mes ORDER BY mes,g.codigo
                """, args));
        }
        if (alcance == EntrenamientoService.AlcanceProgreso.HISTORICO) datos.put("historial", historialProgreso(usuario, null));
        if (alcance == EntrenamientoService.AlcanceProgreso.HISTORICO) datos.put("pesoCorporal", db.queryForList("""
            SELECT DISTINCT ON (fecha) (fecha_medicion AT TIME ZONE ?)::date::text AS fecha, peso_kg AS peso
            FROM mediciones_corporales WHERE id_usuario=? AND fecha_medicion<=CURRENT_TIMESTAMP
            ORDER BY fecha,fecha_medicion DESC,id_medicion DESC
            """, zona, usuario));
        return datos;
    }

    private Map<String,Object> comparacionHistorica(long usuario, ComparacionProgreso.Periodo rango, long ejercicio) {
        var historial = db.query("""
            WITH series AS (
                SELECT s.id_sesion, s.fecha_entrenamiento, coalesce(s.hora_fin,s.hora_inicio) AS hora,
                       t.id_serie, t.repeticiones, t.carga_kg_normalizada AS kg, t.duracion_segundos,
                       jsonb_build_array(t.repeticiones IS NOT NULL, t.duracion_segundos IS NOT NULL,
                           t.carga_kg_normalizada IS NOT NULL)::text AS modalidad,
                       jsonb_build_array(c.id_equipamiento,c.identificacion,c.configuracion,c.convencion,
                           c.asistencia_kg,c.peso_corporal_kg)::text AS configuracion,
                       EXISTS (SELECT 1 FROM serie_segmentos d WHERE d.id_serie=t.id_serie) AS segmentos
                FROM sesiones_entrenamiento s JOIN sesion_ejercicios e USING(id_sesion)
                JOIN series_entrenamiento t USING(id_sesion_ejercicio)
                LEFT JOIN configuraciones_carga_serie c USING(id_serie)
                WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.fecha_entrenamiento BETWEEN ? AND ?
                  AND e.id_ejercicio_realizado=?
            )
            SELECT fecha_entrenamiento, count(*) AS series, max(repeticiones)::integer AS reps, max(kg) AS carga,
                   sum(kg*repeticiones) FILTER (WHERE kg>0) AS volumen, sum(duracion_segundos) AS duracion,
                   count(DISTINCT modalidad)=1 AND count(DISTINCT configuracion)=1 AS uniforme,
                   min(modalidad) AS modalidad,min(configuracion) AS configuracion,
                   jsonb_agg(kg ORDER BY id_serie)::text AS cargas,
                   jsonb_agg(repeticiones ORDER BY id_serie)::text AS repeticiones,
                   jsonb_agg(duracion_segundos ORDER BY id_serie)::text AS tiempos, bool_or(segmentos) AS segmentos
            FROM series GROUP BY id_sesion,fecha_entrenamiento,hora
            ORDER BY fecha_entrenamiento,hora,id_sesion
            """, (r,i) -> new ComparacionHistorica.Registro(new ComparacionHistorica.Punto(
                r.getObject("fecha_entrenamiento", LocalDate.class), r.getInt("series"),
                r.getObject("reps", Integer.class), r.getBigDecimal("carga"), r.getBigDecimal("volumen"),
                r.getObject("duracion", Long.class)), r.getBoolean("uniforme"), r.getString("modalidad"),
                r.getString("configuracion"), r.getString("cargas"), r.getString("repeticiones"),
                r.getString("tiempos"), r.getBoolean("segmentos")), usuario, rango.inicio(), rango.fin(), ejercicio);
        return ComparacionHistorica.resumir(historial);
    }

    private List<Map<String,Object>> sesionesDashboard(Object[] args, Long ejercicio) {
        return db.queryForList("WITH sesiones AS ("+SESIONES_DASHBOARD+"""
            ) SELECT id_sesion AS id, fecha_entrenamiento::text AS fecha, nombre_rutina_snapshot AS nombre,
                duracion_segundos AS duracion, 'COMPLETADO' AS estado
              FROM sesiones s
              WHERE CAST(? AS bigint) IS NULL OR EXISTS (
                  SELECT 1 FROM sesion_ejercicios e JOIN series_entrenamiento t USING(id_sesion_ejercicio)
                  WHERE e.id_sesion=s.id_sesion AND e.id_ejercicio_realizado=?
              )
              ORDER BY fecha_entrenamiento DESC,coalesce(hora_fin,hora_inicio) DESC NULLS FIRST,id_sesion DESC
            """, args[0], args[1], args[2], ejercicio, ejercicio);
    }

    private static final String METRICAS_COMPARABLES = """
        CROSS JOIN LATERAL (VALUES
            ('REPETICIONES',coalesce(kg,0),reps::numeric),
            ('CARGA',reps::numeric,kg)
        ) AS senal(metrica,referencia,valor)
        WHERE valor>0 AND reps>0 AND orden=1 AND NOT segmentos AND id_equipamiento IS NOT NULL
          AND ((convencion='CORPORAL' AND coalesce(kg,0)=0 AND peso_corporal_kg IS NOT NULL AND asistencia_kg IS NOT NULL)
            OR (convencion<>'CORPORAL' AND kg>0))
        """;

    private List<Map<String,Object>> cambiosDiarios(long usuario, LocalDate fecha) {
        return db.queryForList("""
            WITH registros AS (
                SELECT s.id_sesion AS sesion,s.fecha_entrenamiento AS fecha,s.hora_inicio AS inicio,
                    e.id_ejercicio_realizado AS ejercicio,t.repeticiones AS reps,t.carga_kg_normalizada AS kg,
                    c.id_equipamiento,c.identificacion,c.configuracion,c.convencion,c.asistencia_kg,c.peso_corporal_kg,t.orden,
                    EXISTS (SELECT 1 FROM serie_tramos x WHERE x.id_serie=t.id_serie AND x.orden>1) AS segmentos
                FROM sesiones_entrenamiento s JOIN sesion_ejercicios e USING(id_sesion)
                JOIN serie_tramos t USING(id_sesion_ejercicio) JOIN configuraciones_carga_serie c USING(id_serie)
                WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.fecha_entrenamiento<=?
                  AND e.id_ejercicio_realizado IN (
                    SELECT e.id_ejercicio_realizado FROM sesiones_entrenamiento s JOIN sesion_ejercicios e USING(id_sesion)
                    WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.fecha_entrenamiento=?
                  )
            ), comparables AS (
                SELECT sesion,fecha,inicio,ejercicio,id_equipamiento,identificacion,configuracion,convencion,
                    asistencia_kg,peso_corporal_kg,metrica,referencia,max(valor) AS valor FROM registros
            """+METRICAS_COMPARABLES+"""
                GROUP BY sesion,fecha,inicio,ejercicio,id_equipamiento,identificacion,configuracion,convencion,
                    asistencia_kg,peso_corporal_kg,metrica,referencia
            ), pares AS (
                SELECT DISTINCT ON (a.sesion,a.ejercicio,a.metrica)
                    a.sesion,a.ejercicio,a.metrica,a.referencia,a.valor AS despues,p.valor AS antes,p.fecha,
                    CASE WHEN a.valor>p.valor THEN 'PROGRESO' WHEN a.valor<p.valor THEN 'DESCENSO' ELSE 'ESTABILIDAD' END AS estado
                FROM comparables a JOIN LATERAL (
                    SELECT b.valor,b.fecha,b.inicio,b.sesion FROM comparables b
                    WHERE (b.fecha,b.inicio,b.sesion)<(a.fecha,a.inicio,a.sesion)
                      AND (b.ejercicio,b.metrica,b.referencia,b.id_equipamiento,b.identificacion,b.configuracion,
                           b.convencion,b.asistencia_kg,b.peso_corporal_kg) IS NOT DISTINCT FROM
                          (a.ejercicio,a.metrica,a.referencia,a.id_equipamiento,a.identificacion,a.configuracion,
                           a.convencion,a.asistencia_kg,a.peso_corporal_kg)
                    ORDER BY b.fecha DESC,b.inicio DESC,b.sesion DESC LIMIT 1
                ) p ON true
                WHERE a.fecha=?
                ORDER BY a.sesion,a.ejercicio,a.metrica,p.fecha DESC,p.inicio DESC,p.sesion DESC,a.referencia,a.valor DESC
            )
            SELECT p.sesion,p.ejercicio AS id,ex.nombre,ex.nombre_en AS "nombreEn",
                p.metrica,p.referencia,p.antes,p.despues,p.fecha::text AS fecha,p.estado
            FROM pares p JOIN ejercicios ex ON ex.id_ejercicio=p.ejercicio
            ORDER BY p.sesion,ex.nombre,ex.id_ejercicio,p.metrica
            """, usuario, fecha, usuario, fecha, fecha);
    }

    List<Map<String,Object>> historialProgreso(long user, Long antes) {
        return db.queryForList("""
            SELECT s.id_sesion AS id,s.fecha_entrenamiento::text AS fecha,s.nombre_rutina_snapshot AS nombre,s.estado,s.duracion_segundos AS duracion,
            (SELECT count(*) FROM sesion_ejercicios e WHERE e.id_sesion=s.id_sesion AND EXISTS(SELECT 1 FROM series_entrenamiento st WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio)) AS ejercicios,
            COALESCE((SELECT sum(st.carga_kg_normalizada*st.repeticiones) FROM serie_tramos st JOIN sesion_ejercicios e USING(id_sesion_ejercicio) WHERE e.id_sesion=s.id_sesion),0) AS volumen
            FROM sesiones_entrenamiento s WHERE s.id_usuario=?
            AND (CAST(? AS bigint) IS NULL OR (s.fecha_creacion,s.id_sesion)<
                (SELECT fecha_creacion,id_sesion FROM sesiones_entrenamiento WHERE id_usuario=? AND id_sesion=?))
            ORDER BY s.fecha_creacion DESC,s.id_sesion DESC LIMIT 30
            """,user,antes,user,antes);
    }

    public Map<String,Object> progress(long user,LocalDate date) {
        var totals=one("SELECT count(*) AS completados,COALESCE(sum(duracion_segundos),0) AS segundos,count(*) FILTER(WHERE fecha_entrenamiento>=? AND fecha_entrenamiento<=?) AS semana,count(*) FILTER(WHERE fecha_entrenamiento>=? AND fecha_entrenamiento<=?) AS mes FROM sesiones_entrenamiento WHERE id_usuario=? AND estado='COMPLETADO'",date.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),date,date.withDayOfMonth(1),date,user);
        totals.put("volumen",db.queryForObject("SELECT COALESCE(sum(st.carga_kg_normalizada*st.repeticiones),0) FROM serie_tramos st JOIN sesion_ejercicios e USING(id_sesion_ejercicio) JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario=? AND s.estado='COMPLETADO'",BigDecimal.class,user));
        totals.put("historial",historialProgreso(user, null));
        totals.put("evolucion",db.queryForList("""
            SELECT s.fecha_entrenamiento::text AS fecha,COALESCE(sum(st.carga_kg_normalizada*st.repeticiones),0) AS volumen
            FROM sesiones_entrenamiento s LEFT JOIN sesion_ejercicios e USING(id_sesion) LEFT JOIN serie_tramos st USING(id_sesion_ejercicio)
            WHERE s.id_usuario=? AND s.estado='COMPLETADO' GROUP BY s.fecha_entrenamiento ORDER BY s.fecha_entrenamiento DESC LIMIT 12
            """,user));
        totals.put("frecuencia",db.queryForList("SELECT date_trunc('week',fecha_entrenamiento)::date::text AS fecha,count(*) AS sesiones FROM sesiones_entrenamiento WHERE id_usuario=? AND estado='COMPLETADO' GROUP BY 1 ORDER BY 1 DESC LIMIT 12",user));
        totals.put("distribucion",db.queryForList("""
            SELECT g.codigo,g.nombre,count(DISTINCT e.id_sesion_ejercicio) AS realizados FROM sesiones_entrenamiento s
            JOIN sesion_ejercicios e USING(id_sesion) JOIN ejercicios_musculos m ON m.id_ejercicio=e.id_ejercicio_realizado AND m.tipo_participacion='PRINCIPAL'
            JOIN grupos_musculares g USING(id_grupo_muscular) WHERE s.id_usuario=? AND s.estado='COMPLETADO'
            AND EXISTS(SELECT 1 FROM series_entrenamiento st WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio) GROUP BY g.id_grupo_muscular ORDER BY realizados DESC,g.nombre
            """,user));
        totals.put("ejercicios",db.queryForList("""
            SELECT e.id_ejercicio AS id,e.nombre,e.nombre_en AS "nombreEn" FROM ejercicios e JOIN sesion_ejercicios se ON se.id_ejercicio_realizado=e.id_ejercicio
            JOIN sesiones_entrenamiento s USING(id_sesion) JOIN serie_tramos st USING(id_sesion_ejercicio)
            WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND st.carga_kg_normalizada IS NOT NULL
            GROUP BY e.id_ejercicio HAVING count(DISTINCT s.fecha_entrenamiento)>=2 ORDER BY e.nombre
            """,user));
        totals.put("comparaciones", ComparacionProgreso.ventanas(date).stream().map(v -> compararPeriodo(user,v)).toList());
        return totals;
    }

    Map<String,Object> compararPeriodo(long user, ComparacionProgreso.Ventana v) {
        return Map.of("tipo", v.tipo(), "anterior", resumenPeriodo(user, v.anterior()),
            "reciente", resumenPeriodo(user, v.reciente()), "ejercicios", compararEjercicios(user, v));
    }

    private Map<String,Object> resumenPeriodo(long user, ComparacionProgreso.Periodo periodo) {
        var resumen = one("""
            SELECT count(DISTINCT s.id_sesion) AS sesiones, count(DISTINCT s.fecha_entrenamiento) AS dias,
                   count(DISTINCT e.id_ejercicio_realizado) FILTER (WHERE t.id_serie IS NOT NULL) AS ejercicios,
                   sum(t.carga_kg_normalizada*t.repeticiones) FILTER (WHERE t.carga_kg_normalizada>0 AND t.repeticiones>0) AS volumen
            FROM sesiones_entrenamiento s LEFT JOIN sesion_ejercicios e USING(id_sesion)
            LEFT JOIN serie_tramos t USING(id_sesion_ejercicio)
            WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.fecha_entrenamiento BETWEEN ? AND ?
            """,user,periodo.inicio(),periodo.fin());
        resumen.put("inicio", periodo.inicio());
        resumen.put("fin", periodo.fin());
        return resumen;
    }

    private List<Map<String,Object>> compararEjercicios(long user, ComparacionProgreso.Ventana ventana) {
        var anterior = ventana.anterior();
        var reciente = ventana.reciente();
        List<Map<String,Object>> señales = db.query("""
            WITH registros AS (
                SELECT s.fecha_entrenamiento AS fecha, (s.fecha_entrenamiento>=CAST(? AS date)) AS reciente,
                       e.id_ejercicio_realizado AS ejercicio, t.repeticiones AS reps, t.carga_kg_normalizada AS kg,
                       c.id_equipamiento, c.identificacion, c.configuracion, c.convencion,
                       c.asistencia_kg, c.peso_corporal_kg, t.orden,
                       EXISTS (SELECT 1 FROM serie_tramos x WHERE x.id_serie=t.id_serie AND x.orden>1) AS segmentos
                FROM sesiones_entrenamiento s JOIN sesion_ejercicios e USING(id_sesion)
                JOIN serie_tramos t USING(id_sesion_ejercicio)
                LEFT JOIN configuraciones_carga_serie c USING(id_serie)
                WHERE s.id_usuario=? AND s.estado='COMPLETADO'
                  AND (s.fecha_entrenamiento BETWEEN ? AND ? OR s.fecha_entrenamiento BETWEEN ? AND ?)
            ), diarios AS (
                SELECT ejercicio, fecha, reciente, id_equipamiento, identificacion, configuracion, convencion,
                       asistencia_kg, peso_corporal_kg, metrica, referencia, max(valor) AS valor
                FROM registros
            """+METRICAS_COMPARABLES+"""
                GROUP BY ejercicio, fecha, reciente, id_equipamiento, identificacion, configuracion, convencion,
                         asistencia_kg, peso_corporal_kg, metrica, referencia
            ), resultados AS (
                SELECT ejercicio, metrica, referencia, min(fecha) AS primera, max(fecha) AS ultima,
                       count(*) FILTER (WHERE NOT reciente) AS dias_antes,
                       count(*) FILTER (WHERE reciente) AS dias_despues,
                       percentile_cont(.5) WITHIN GROUP (ORDER BY valor) FILTER (WHERE NOT reciente) AS antes,
                       percentile_cont(.5) WITHIN GROUP (ORDER BY valor) FILTER (WHERE reciente) AS despues
                FROM diarios
                GROUP BY ejercicio, id_equipamiento, identificacion, configuracion, convencion,
                         asistencia_kg, peso_corporal_kg, metrica, referencia
            ), representativos AS (
                SELECT DISTINCT ON (ejercicio,metrica) * FROM resultados
                WHERE dias_antes>=2 AND dias_despues>=2
                ORDER BY ejercicio, metrica, least(dias_antes,dias_despues) DESC, ultima DESC, referencia, antes, despues, primera, dias_antes, dias_despues
            )
            SELECT e.id_ejercicio AS id,e.nombre,e.nombre_en AS "nombreEn",g.codigo AS musculo,r.metrica,r.referencia,
                   r.primera,r.ultima,r.antes,r.despues,r.dias_antes,r.dias_despues
            FROM (SELECT DISTINCT ejercicio FROM registros) x JOIN ejercicios e ON e.id_ejercicio=x.ejercicio
            LEFT JOIN representativos r ON r.ejercicio=x.ejercicio
            LEFT JOIN LATERAL (
                SELECT gm.codigo FROM ejercicios_musculos m JOIN grupos_musculares gm USING(id_grupo_muscular)
                WHERE m.id_ejercicio=e.id_ejercicio AND m.tipo_participacion='PRINCIPAL'
                ORDER BY m.id_grupo_muscular LIMIT 1
            ) g ON true
            ORDER BY e.nombre,e.id_ejercicio,r.metrica
            """, (r,i) -> {
                var resultado = new LinkedHashMap<String,Object>();
                resultado.put("id", r.getLong("id"));
                resultado.put("nombre", r.getString("nombre"));
                resultado.put("nombreEn", r.getString("nombreEn"));
                resultado.put("musculo", r.getString("musculo"));
                var metrica = r.getString("metrica");
                if (metrica == null) {
                    resultado.put("estado", "DATOS_INSUFICIENTES");
                    return resultado;
                }
                double antes = r.getDouble("antes"), despues = r.getDouble("despues");
                int diasAntes = r.getInt("dias_antes"), diasDespues = r.getInt("dias_despues");
                resultado.put("metrica", metrica);
                resultado.put("referencia", r.getBigDecimal("referencia"));
                resultado.put("antes", antes);
                resultado.put("despues", despues);
                resultado.put("diasAntes", diasAntes);
                resultado.put("diasDespues", diasDespues);
                resultado.put("estado", ComparacionProgreso.estado(antes, despues, diasAntes, diasDespues,
                    r.getObject("primera", LocalDate.class), r.getObject("ultima", LocalDate.class)));
                return resultado;
            }, reciente.inicio(),user,anterior.inicio(),anterior.fin(),reciente.inicio(),reciente.fin());
        ComparacionProgreso.conciliarSeñales(señales);
        return señales;
    }

    public List<Map<String,Object>> loadHistory(long user,long exercise) {
        return db.queryForList("""
            SELECT s.fecha_entrenamiento::text AS fecha,max(st.carga_kg_normalizada) AS carga FROM sesiones_entrenamiento s
            JOIN sesion_ejercicios e USING(id_sesion) JOIN serie_tramos st USING(id_sesion_ejercicio)
            WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND e.id_ejercicio_realizado=? AND st.carga_kg_normalizada IS NOT NULL
            GROUP BY s.fecha_entrenamiento ORDER BY s.fecha_entrenamiento DESC LIMIT 30
            """,user,exercise);
    }

}
