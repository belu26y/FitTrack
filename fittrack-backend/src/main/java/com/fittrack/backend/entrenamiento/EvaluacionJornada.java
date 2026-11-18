package com.fittrack.backend.entrenamiento;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit web declarations constrain eligibility; they are never RF predictors. */
final class EvaluacionJornada {
    record Resultado(List<Map<String,Object>> candidatos,List<String> motivos,Map<String,Object> traza) {}
    static Resultado aplicar(JdbcTemplate db,long usuario,List<Map<String,Object>> catalogo) {
        var bloqueados=new HashSet<Long>();
        var conocidos=new HashSet<Long>();
        var variantes=new HashSet<Long>();
        var motivos=new LinkedHashSet<String>();
        var ids=new HashSet<Long>();
        catalogo.forEach(e->ids.add(((Number)e.get("id")).longValue()));
        var declaraciones=db.queryForList("SELECT id_ejercicio,experiencia,evitar,ajuste,declarado_en::text AS declarado_en,procedencia FROM evaluacion_entrenamiento_web WHERE id_usuario=?",usuario);
        for(var d:declaraciones) {
            long id=((Number)d.get("id_ejercicio")).longValue();
            if(Boolean.TRUE.equals(d.get("evitar"))) {
                bloqueados.add(id);if(ids.contains(id))motivos.add("EJERCICIOS_EVITADOS");
            }
            if("INCOMPATIBLE".equals(d.get("ajuste"))) {
                bloqueados.add(id);if(ids.contains(id))motivos.add("EQUIPO_INCOMPATIBLE");
            }
            if("VARIANTE".equals(d.get("experiencia"))) {
                bloqueados.add(id);
                var alternativas=db.queryForList("SELECT id_variante FROM ejercicios_variantes WHERE id_origen=?",Long.class,id);
                variantes.addAll(alternativas);
                if(ids.contains(id))motivos.add(alternativas.isEmpty()?"VARIANTE_SIN_RELACION":"VARIANTE_SOLICITADA");
            }
            if("PUEDO".equals(d.get("experiencia")))conocidos.add(id);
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
        return new Resultado(resultado,List.copyOf(motivos),Map.of("declaraciones",declaraciones,"excluidos",bloqueados,"variantesRelacionadas",variantes));
    }
    private EvaluacionJornada() {}
}
