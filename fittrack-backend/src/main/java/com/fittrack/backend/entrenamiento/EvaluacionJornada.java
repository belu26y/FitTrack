package com.fittrack.backend.entrenamiento;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit web declarations constrain eligibility; they are never RF predictors. */
final class EvaluacionJornada {
    record Resultado(List<Map<String,Object>> candidatos,List<String> motivos,Map<String,Object> traza,
                     Map<Long,Map<String,String>> ajustesEstatura) {}
    static Resultado aplicar(JdbcTemplate db,long usuario,List<Map<String,Object>> catalogo,java.time.ZonedDateTime ahora) {
        return aplicar(db,usuario,catalogo,ahora,null,null);
    }
    static Resultado aplicar(JdbcTemplate db,long usuario,List<Map<String,Object>> catalogo,java.time.ZonedDateTime ahora,
            java.math.BigDecimal estatura, java.math.BigDecimal pesoVigente) {
        var bloqueados=new HashSet<Long>();
        var conocidos=new HashSet<Long>();
        var variantes=new HashSet<Long>();
        var motivos=new LinkedHashSet<String>();
        var exclusiones=new TreeMap<Long,List<String>>();
        var calidad=new ArrayList<Map<String,Object>>();
        var ids=new HashSet<Long>();
        catalogo.forEach(e->ids.add(((Number)e.get("id")).longValue()));
        var ajusteEvaluado=new TreeSet<Long>();
        var ajusteExcluido=new TreeSet<Long>();
        var pesoExcluido=new TreeSet<Long>();
        var ajustesEstatura=new TreeMap<Long,Map<String,String>>();
        var declaraciones=db.queryForList("""
            SELECT d.id_ejercicio,d.experiencia,d.evitar,d.ajuste,d.declarado_en,d.procedencia,
                   d.declarado_en<=statement_timestamp() AS fecha_valida,d.identificacion,eq.codigo AS equipo,
                   a.estatura_min_cm,a.estatura_max_cm,a.peso_usuario_max_kg,
                   a.estatura_segura_min_cm,a.estatura_segura_max_cm,
                   a.estatura_ajustada_min_cm,a.estatura_ajustada_max_cm,a.ajuste_estatura_es,a.ajuste_estatura_en
            FROM evaluacion_entrenamiento_web d
            LEFT JOIN equipamientos eq USING(id_equipamiento)
            LEFT JOIN ajustes_ergonomicos_equipo a ON a.id_equipamiento=d.id_equipamiento
                AND a.identificacion=lower(btrim(d.identificacion))
                AND (a.id_ejercicio IS NULL OR a.id_ejercicio=d.id_ejercicio)
            WHERE d.id_usuario=?
            """,usuario);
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
            boolean evaluarEquipo=valida && ids.contains(id) && !bloqueados.contains(id);
            if (evaluarEquipo && estatura != null
                    && d.get("estatura_min_cm") instanceof java.math.BigDecimal min
                    && d.get("estatura_max_cm") instanceof java.math.BigDecimal max) {
                ajusteEvaluado.add(id);
                boolean fueraLimite = fueraDeRango(estatura, d.get("estatura_segura_min_cm"), d.get("estatura_segura_max_cm"));
                boolean fueraRecomendacion = fueraDeRango(estatura, min, max);
                if (fueraLimite || fueraRecomendacion) {
                    boolean ajusteConfirmado = d.get("ajuste_estatura_es") instanceof String
                            && !fueraDeRango(estatura, d.get("estatura_ajustada_min_cm"), d.get("estatura_ajustada_max_cm"));
                    if (!fueraLimite && ajusteConfirmado) {
                        ajustesEstatura.put(id, Map.of("es", (String)d.get("ajuste_estatura_es"), "en", (String)d.get("ajuste_estatura_en")));
                    } else {
                        String motivo = fueraLimite ? "ESTATURA_SUPERA_LIMITE_EQUIPO" : "ESTATURA_FUERA_RANGO_DOCUMENTADO";
                        bloqueados.add(id);
                        ajusteExcluido.add(id);
                        razones.add(motivo);
                        motivos.add(motivo);
                        variantes.addAll(db.queryForList("SELECT id_variante FROM ejercicios_variantes WHERE id_origen=?",Long.class,id));
                    }
                }
            }
            if (evaluarEquipo && pesoVigente!=null && d.get("peso_usuario_max_kg") instanceof java.math.BigDecimal maxPeso
                    && pesoVigente.compareTo(maxPeso)>0) {
                bloqueados.add(id);
                pesoExcluido.add(id);
                razones.add("PESO_SUPERA_LIMITE_EQUIPO");
                motivos.add("PESO_SUPERA_LIMITE_EQUIPO");
            }
            if(valida && "PUEDO".equals(d.get("experiencia")))conocidos.add(id);
            if(!razones.isEmpty())exclusiones.put(id,razones);
        }
        var resultado=new ArrayList<Map<String,Object>>();
        for(var e:catalogo) {
            long id=((Number)e.get("id")).longValue();
            if(bloqueados.contains(id)) {
                ajustesEstatura.remove(id);
                continue;
            }
            var copia=new LinkedHashMap<>(e);
            int preferencia=variantes.contains(id)?2:conocidos.contains(id)?1:0;
            // Only a contextual tie-breaker after coverage and model priority; no capability certification.
            if(preferencia>0)copia.put("preferencia",preferencia);
            resultado.add(copia);
        }
        if(resultado.stream().anyMatch(e->conocidos.contains(((Number)e.get("id")).longValue())))motivos.add("EXPERIENCIA_DECLARADA");
        return new Resultado(resultado,List.copyOf(motivos),Map.of("declaraciones",calidad,"excluidos",bloqueados,"motivosExclusion",exclusiones,
                "variantesRelacionadas",variantes,"vigencia","RESTRICCIONES_HASTA_RETIRADA_EXPLICITA",
                "ajusteEstaturaEvaluado",ajusteEvaluado,"ajusteEstaturaExcluido",ajusteExcluido,"ajustePesoExcluido",pesoExcluido),ajustesEstatura);
    }
    private static boolean fueraDeRango(java.math.BigDecimal estatura, Object minimo, Object maximo) {
        return (minimo instanceof java.math.BigDecimal min && estatura.compareTo(min) < 0)
                || (maximo instanceof java.math.BigDecimal max && estatura.compareTo(max) > 0);
    }
    private EvaluacionJornada() {}
}
