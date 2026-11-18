package com.fittrack.backend.entrenamiento;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit web declarations constrain eligibility; they are never RF predictors. */
final class EvaluacionJornada {
    record Resultado(List<Map<String,Object>> candidatos,List<String> motivos,Map<String,Object> traza) {}
    static Resultado aplicar(JdbcTemplate db,long usuario,List<Map<String,Object>> catalogo,java.time.ZonedDateTime ahora) {
        var bloqueados=new HashSet<Long>();
        var conocidos=new HashSet<Long>();
        var variantes=new HashSet<Long>();
        var motivos=new LinkedHashSet<String>();
        var exclusiones=new TreeMap<Long,List<String>>();
        var calidad=new ArrayList<Map<String,Object>>();
        var ids=new HashSet<Long>();
        catalogo.forEach(e->ids.add(((Number)e.get("id")).longValue()));
        var declaraciones=db.queryForList("SELECT id_ejercicio,experiencia,evitar,ajuste,declarado_en,procedencia,declarado_en<=statement_timestamp() AS fecha_valida,identificacion,(SELECT codigo FROM equipamientos eq WHERE eq.id_equipamiento=evaluacion_entrenamiento_web.id_equipamiento) AS equipo FROM evaluacion_entrenamiento_web WHERE id_usuario=?",usuario);
        for(var d:declaraciones) {
            long id=((Number)d.get("id_ejercicio")).longValue();
            var fecha=((java.sql.Timestamp)d.get("declarado_en")).toInstant();
            boolean valida=Boolean.TRUE.equals(d.get("fecha_valida"));
            calidad.add(Map.of("ejercicio",id,"declaradoEn",fecha.toString(),"procedencia",d.get("procedencia"),
                    "estado",valida?"DECLARADO_NO_CERTIFICADO":"FECHA_FUTURA",
                    "diasDesdeDeclaracion",valida?Math.max(0,java.time.Duration.between(fecha,ahora.toInstant()).toDays()):0,
                    "experiencia",Objects.toString(d.get("experiencia"),"DESCONOCIDA"),
                    "ajuste",Objects.toString(d.get("ajuste"),"DESCONOCIDO"),
                    "equipo",Objects.toString(d.get("equipo"),""),"identificacion",Objects.toString(d.get("identificacion"),"")));
            var razones=new ArrayList<String>();
            if(Boolean.TRUE.equals(d.get("evitar"))) {
                bloqueados.add(id);razones.add("EVITAR_DECLARADO");if(ids.contains(id))motivos.add("EJERCICIOS_EVITADOS");
            }
            if("INCOMPATIBLE".equals(d.get("ajuste"))) {
                bloqueados.add(id);razones.add("AJUSTE_INCOMPATIBLE_DECLARADO");if(ids.contains(id))motivos.add("EQUIPO_INCOMPATIBLE");
            }
            if("VARIANTE".equals(d.get("experiencia"))) {
                bloqueados.add(id);razones.add("ADAPTACION_SOLICITADA");
                var alternativas=db.queryForList("SELECT id_variante FROM ejercicios_variantes WHERE id_origen=?",Long.class,id);
                if(valida)variantes.addAll(alternativas);
                if(ids.contains(id))motivos.add(alternativas.isEmpty()?"VARIANTE_SIN_RELACION":"VARIANTE_SOLICITADA");
            }
            if(valida && "PUEDO".equals(d.get("experiencia")))conocidos.add(id);
            if(!razones.isEmpty())exclusiones.put(id,razones);
        }
        var resultado=new ArrayList<Map<String,Object>>();
        for(var e:catalogo) {
            long id=((Number)e.get("id")).longValue();
            if(bloqueados.contains(id))continue;
            var copia=new LinkedHashMap<>(e);
            int preferencia=variantes.contains(id)?2:conocidos.contains(id)?1:0;
            // Only a contextual tie-breaker after coverage and model priority; no capability certification.
            if(preferencia>0)copia.put("preferencia",preferencia);
            resultado.add(copia);
        }
        if(resultado.stream().anyMatch(e->conocidos.contains(((Number)e.get("id")).longValue())))motivos.add("EXPERIENCIA_DECLARADA");
        return new Resultado(resultado,List.copyOf(motivos),Map.of("declaraciones",calidad,"excluidos",bloqueados,"motivosExclusion",exclusiones,
                "variantesRelacionadas",variantes,"vigencia","RESTRICCIONES_HASTA_RETIRADA_EXPLICITA"));
    }
    private EvaluacionJornada() {}
}
