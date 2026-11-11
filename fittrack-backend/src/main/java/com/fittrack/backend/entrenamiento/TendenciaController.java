package com.fittrack.backend.entrenamiento;

import java.util.List;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;

@RestController
@RequestMapping("/api/v1/progreso/tendencias")
public class TendenciaController {
    private static final String VERSION = "medianas-relativas-v2";
    private static final Map<String,String> MENSAJES = Map.of(
            "PROGRESO","Se observa una tendencia positiva en tu rendimiento.",
            "ESTABILIDAD","Tu rendimiento se ha mantenido relativamente estable.",
            "POSIBLE_ESTANCAMIENTO","Se observa una posible estabilización prolongada en este ejercicio.",
            "DATOS_INSUFICIENTES","Aún no hay suficientes datos para evaluar esta tendencia.",
            "ADHERENCIA_IRREGULAR","La frecuencia semanal ha variado y varias semanas quedaron por debajo de tu disponibilidad.",
            "ADHERENCIA_REGULAR","No se detectó irregularidad semanal relevante.");
    private final JdbcTemplate db;
    private final String consulta;

    public TendenciaController(JdbcTemplate db) throws IOException {
        this.db = db;
        consulta = new ClassPathResource("tendencias.sql").getContentAsString(StandardCharsets.UTF_8);
    }

    @GetMapping
    public List<Map<String,Object>> listar(@AuthenticationPrincipal UsuarioResumen u) {
        var resultados = db.queryForList("""
                select distinct on (a.id_ejercicio,a.id_grupo_muscular,a.metrica) a.id_analisis as id,coalesce(e.nombre,g.nombre) as nombre,a.metrica,
                a.clasificacion as estado,a.fecha_inicio_periodo as inicio,a.fecha_fin_periodo as fin,
                a.fecha_analisis as actualizacion
                from analisis_progreso a left join ejercicios e using(id_ejercicio) left join grupos_musculares g using(id_grupo_muscular)
                where a.id_usuario=? and a.version_algoritmo=?
                and (a.metrica in ('RENDIMIENTO','FRECUENCIA','CARGA') or (a.metrica='VOLUMEN' and a.tipo_alcance='GLOBAL'))
                order by a.id_ejercicio,a.id_grupo_muscular,a.metrica,a.id_analisis desc
                """, u.idUsuario(), VERSION);
        resultados.forEach(r -> r.put("mensaje", MENSAJES.get(r.get("estado"))));
        return resultados;
    }

    @PostMapping
    @Transactional
    public List<Map<String,Object>> actualizar(@AuthenticationPrincipal UsuarioResumen u) {
        long user = u.idUsuario();
        db.queryForObject("select id_usuario from usuarios where id_usuario=? for update",Long.class,user);
        var nuevos = db.queryForList(consulta + """
                insert into analisis_progreso(id_usuario,tipo_alcance,id_ejercicio,id_grupo_muscular,metrica,fecha_inicio_periodo,
                    fecha_fin_periodo,cantidad_sesiones,cantidad_datos,valor_inicial,valor_final,pendiente_regresion,
                    coeficiente_determinacion,clasificacion,version_algoritmo)
                select ?,case when ejercicio is not null then 'EJERCICIO' when grupo is not null then 'GRUPO_MUSCULAR' else 'GLOBAL' end,ejercicio,grupo,metrica,inicio,fin,
                    sesiones,n,inicial,final,pendiente,case when r2 is not null then least(1,greatest(0,r2)) end,estado,?
                from resultados r where r.inicio is not null and not exists (
                    select 1 from analisis_progreso a where a.id_usuario=? and a.version_algoritmo=?
                    and a.id_ejercicio is not distinct from r.ejercicio and a.id_grupo_muscular is not distinct from r.grupo and a.metrica=r.metrica
                    and a.fecha_inicio_periodo=r.inicio and a.fecha_fin_periodo=r.fin and a.cantidad_sesiones=r.sesiones
                    and a.cantidad_datos=r.n and a.clasificacion=r.estado
                    and a.valor_inicial is not distinct from round(r.inicial::numeric,4) and a.valor_final is not distinct from round(r.final::numeric,4)
                    and a.pendiente_regresion is not distinct from round(r.pendiente::numeric,6)
                    and a.coeficiente_determinacion is not distinct from round(r.r2::numeric,6)
                )
                returning id_analisis,id_ejercicio,id_grupo_muscular,metrica,clasificacion
                """,user,user,VERSION,user,VERSION);
        for (var nuevo : nuevos) {
            String estado = (String)nuevo.get("clasificacion");
            String metrica = (String)nuevo.get("metrica");
            Object ejercicio = nuevo.get("id_ejercicio");
            Object grupo = nuevo.get("id_grupo_muscular");
            boolean mesetaCarga = "CARGA".equals(metrica) && "POSIBLE_ESTANCAMIENTO".equals(estado)
                    && Boolean.TRUE.equals(db.queryForObject("""
                    select coalesce((select clasificacion='ESTABILIDAD' from analisis_progreso
                    where id_usuario=? and id_ejercicio=? and metrica='RENDIMIENTO' and version_algoritmo=?
                    order by id_analisis desc limit 1),false)
                    """,Boolean.class,user,ejercicio,VERSION));
            if (!mesetaCarga && (!List.of("PROGRESO","POSIBLE_ESTANCAMIENTO","ADHERENCIA_IRREGULAR").contains(estado)
                    || !List.of("RENDIMIENTO","FRECUENCIA").contains(metrica))) continue;
            String tipo = "FRECUENCIA".equals(metrica) ? "ADHERENCIA" : estado;
            String titulo = ejercicio == null ? (grupo == null ? ("ADHERENCIA".equals(tipo) ? "Frecuencia semanal" : "Rendimiento general") : db.queryForObject("select nombre from grupos_musculares where id_grupo_muscular=?",String.class,grupo)) : db.queryForObject(
                    "select nombre from ejercicios where id_ejercicio=?",String.class,ejercicio);
            String mensaje = mesetaCarga ? "La carga de este ejercicio se mantuvo casi plana durante varias semanas." : MENSAJES.get(estado);
            Long feedback = db.queryForObject("""
                    insert into retroalimentaciones(id_usuario,id_analisis,tipo,titulo,mensaje,generado_por,modelo_ia)
                    values(?,?,?,?,?,'REGLAS',?) returning id_retroalimentacion
                    """,Long.class,user,nuevo.get("id_analisis"),tipo,titulo,mensaje,VERSION);
            if (!"ESTABILIDAD".equals(estado)) db.update("""
                    insert into notificaciones(id_usuario,id_retroalimentacion,tipo,titulo,mensaje)
                    select ?,?,'RETROALIMENTACION',?,? where not exists (
                        select 1 from notificaciones n join retroalimentaciones r using(id_retroalimentacion)
                        join analisis_progreso a using(id_analisis)
                        where n.id_usuario=? and r.tipo=? and a.id_ejercicio is not distinct from cast(? as bigint)
                        and a.id_grupo_muscular is not distinct from cast(? as bigint)
                        and n.fecha_creacion>=current_timestamp-interval '7 days'
                    )
                    """,user,feedback,titulo,mensaje,user,tipo,ejercicio,grupo);
        }
        return listar(u);
    }
}
