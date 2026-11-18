package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;

/** Evidence quality, not physiological estimates. No demographic values are copied to the audit. */
final class TrazabilidadJornada {
    record Referencia(BigDecimal kg, int diasComparables, java.time.LocalDate fechaReferencia,
                      int repeticionesMinimas, String convencion, String equipo, long idEjercicio, List<Long> series) {}
    record RevisionCarga(String estado, List<String> motivos, List<Map<String,Object>> registrosEvaluados,
                         int diasConRepeticiones, int diasNecesarios, Referencia referencia, Integer diasEjecucion) {
        RevisionCarga(String estado, List<String> motivos, List<Map<String,Object>> registrosEvaluados,
                      int diasConRepeticiones, int diasNecesarios, Referencia referencia) {
            this(estado,motivos,registrosEvaluados,diasConRepeticiones,diasNecesarios,referencia,null);
        }
    }
    private record Configuracion(String equipo, String identificacion, String ajuste, String convencion) {}

    static RevisionCarga carga(Contexto ctx, long ejercicio, int reps, String nivel, boolean corporal) {
        var motivos = new LinkedHashSet<String>();
        var registros = new ArrayList<Map<String,Object>>();
        var validas = new ArrayList<SeriePrevia>();
        var fechaHoy = ctx.ahora().toLocalDate();
        var orden = Comparator.comparing(SeriePrevia::fecha).thenComparing(SeriePrevia::fin)
                .thenComparingLong(SeriePrevia::sesion).thenComparingLong(SeriePrevia::serie);
        if(corporal) return EvidenciaCorporal.evaluar(ctx,ejercicio,reps,nivel);
        for(var s : ctx.cargas()) {
            if(s.ejercicio()!=ejercicio) continue; // A substitute has its own actual exercise ID.
            var problemas = new ArrayList<String>();
            if(s.fecha()==null || s.fecha().isAfter(fechaHoy) || s.fecha().isBefore(fechaHoy.minusDays(41))
                    || s.fin()==null || s.fin().toInstant().isAfter(ctx.ahora().toInstant()))
                problemas.add("FECHA_NO_COMPARABLE");
            if(s.kg()==null || s.kg().signum()<=0 || s.cargaOriginal()==null
                    || !Set.of("KG","LB").contains(Objects.toString(s.unidad(),""))
                    || !normalizacionValida(s)) problemas.add("UNIDAD_NO_COMPARABLE");
            if(s.reps()<reps || s.reps()>reps+2) problemas.add("REPETICIONES_NO_COMPARABLES");
            if(s.sesion()<=0 || s.serie()<=0) problemas.add("REGISTRO_SIN_IDENTIFICAR");
            if(problemas.isEmpty()) validas.add(s);
            if(configuracion(s)==null) problemas.add("CONFIGURACION_NO_REGISTRADA");
            motivos.addAll(problemas);
            registros.add(Map.of("sesion",s.sesion(),"serie",s.serie(),"ejercicio",s.ejercicio(),
                    "fecha",Objects.toString(s.fecha(),""),"repeticiones",s.reps(),"problemas",problemas));
        }
        int necesarios = "PRINCIPIANTE".equals(nivel) ? 3 : 2;
        var porSesion = validas.stream().collect(java.util.stream.Collectors.groupingBy(SeriePrevia::sesion));
        int diasConReps = (int) porSesion.values().stream().filter(series -> series.size()>=2)
                .map(series -> series.getFirst().fecha()).distinct().count();
        if(registros.isEmpty()) motivos.add("SIN_HISTORIAL");
        Referencia referencia = null;
        if(!validas.isEmpty()) {
            var ultima = validas.stream().max(orden).orElseThrow();
            var condiciones = configuracion(ultima);
            boolean contradictoria = condiciones!=null && validas.stream().filter(s -> s.sesion()==ultima.sesion())
                    .anyMatch(s -> !condiciones.equals(configuracion(s)));
            if(contradictoria) motivos.add("CONFIGURACION_INCOMPATIBLE");
            if(condiciones!=null && !contradictoria) {
                var sesiones = porSesion.values().stream()
                        .filter(series -> series.stream().allMatch(s -> condiciones.equals(configuracion(s))));
                var dias = new HashSet<java.time.LocalDate>();
                var repetidas = sesiones.filter(series -> series.size()>=2)
                        .sorted(Comparator.comparing((List<SeriePrevia> series) -> series.stream().max(orden).orElseThrow(),orden).reversed())
                        .filter(series -> dias.add(series.getFirst().fecha())).limit(necesarios).toList();
                if(repetidas.size()>=necesarios && repetidas.getFirst().getFirst().sesion()==ultima.sesion()) {
                    var respaldo = repetidas.stream().flatMap(series -> series.stream()
                        .sorted(Comparator.comparing(SeriePrevia::kg).reversed().thenComparing(orden)).limit(2)).toList();
                    var limite = respaldo.stream().min(Comparator.comparing(SeriePrevia::kg).thenComparing(orden.reversed())).orElseThrow();
                    referencia = new Referencia(limite.kg(),repetidas.size(),limite.fecha(),reps,
                            condiciones.convencion(),condiciones.equipo(),ejercicio,respaldo.stream().map(SeriePrevia::serie).toList());
                } else if(diasConReps>=necesarios) {
                    motivos.add("CONFIGURACION_INCOMPATIBLE");
                }
            }
        }
        if(referencia==null && !registros.isEmpty()) motivos.add("HISTORIAL_INSUFICIENTE");
        return new RevisionCarga(referencia==null?"ABSTENCION":"REFERENCIA_HISTORICA",
                List.copyOf(motivos),registros,diasConReps,necesarios,referencia);
    }

    private static Configuracion configuracion(SeriePrevia s) {
        if(s.equipo()==null || s.configuracion()==null || s.configuracion().isBlank()
                || !Set.of("TOTAL","POR_MANCUERNA","POR_LADO").contains(Objects.toString(s.convencion(),""))
                || "CORPORAL".equals(s.equipo())
                || "POR_MANCUERNA".equals(s.convencion()) && !"MANCUERNAS".equals(s.equipo())
                || !Set.of("BARRA","MANCUERNAS","KETTLEBELL").contains(s.equipo())
                    && (s.identificacion()==null || s.identificacion().isBlank())) return null;
        return new Configuracion(s.equipo(),s.identificacion(),s.configuracion(),s.convencion());
    }

    private static boolean normalizacionValida(SeriePrevia s) {
        if(s.cargaOriginal()==null || s.kg()==null) return false;
        var esperado=s.cargaOriginal().multiply("LB".equals(s.unidad())?new BigDecimal("0.45359237"):BigDecimal.ONE)
                .setScale(2,RoundingMode.HALF_UP);
        return esperado.compareTo(s.kg())==0;
    }

    static Map<String,Object> contexto(Contexto c) {
        var p=c.perfil();
        var fisicos=new LinkedHashMap<String,Object>();
        fisicos.put("edad",Map.of("presente",p.edad()!=null,"uso","CONTEXTO_SIN_AJUSTE_AUTOMATICO"));
        fisicos.put("peso",Map.of("presente",p.pesoKg()!=null,"uso","PESO_SESION_SOLO_COMPARABILIDAD_CORPORAL"));
        fisicos.put("estatura",Map.of("presente",p.estaturaCm()!=null,"uso","SIN_DIMENSIONES_VERIFICADAS_EQUIPO"));
        fisicos.put("genero",Map.of("presente",p.genero()!=null,"uso","FUERA_DEL_MODELO_NO_INFIERE_CAPACIDAD"));
        for(var atributo:List.of("edad","peso","estatura","genero")) {
            @SuppressWarnings("unchecked") var anterior=(Map<String,Object>)fisicos.get(atributo);
            var auditoria=new LinkedHashMap<String,Object>(anterior);
            auditoria.put("consultado",true);
            auditoria.put("relevante",false);
            auditoria.put("reglaEjecutada","CONTEXTO_SIN_INFERENCIA_DE_CAPACIDAD");
            auditoria.put("decisionModificada",false);
            auditoria.put("faltaEvidencia",switch(atributo) {
                case "edad" -> "EDAD_NO_MIDE_CAPACIDAD";
                case "peso" -> "COMPARACION_REQUIERE_MEDICION_FECHADA_Y_EJECUCION_CORPORAL";
                case "estatura" -> "SIN_DIMENSIONES_VERIFICADAS_EQUIPO";
                default -> "GENERO_NO_MIDE_CAPACIDAD";
            });
            if(atributo.equals("peso"))auditoria.put("fechaMedicion",Objects.toString(c.fechaPeso(),""));
            fisicos.put(atributo,auditoria);
        }
        return Map.of("version",VERSION,"instante",c.ahora().toOffsetDateTime().toString(),
                "atributosFisicos",fisicos,"procedencia","REGLAS_SOBRE_DECLARACIONES_Y_REGISTROS",
                "exposicionesConsideradas",c.exposiciones().stream().filter(e->exposicionValida(c,e)).toList(),
                "exposicionesDescartadas",c.exposiciones().stream().filter(e->!exposicionValida(c,e)).count(),
                "planConsiderado",c.plan(),"reglas",List.of("EXPOSICION_7_DIAS_ORIENTATIVA","CARGAS_42_DIAS",
                        "REPETICIONES_OBJETIVO_A_MAS_2","DOS_SERIES_POR_SESION_Y_DIAS_DISTINTOS","CONFIGURACION_EXACTA_MAS_RECIENTE"),
                "limites",List.of("DECLARACION_NO_CERTIFICA_CAPACIDAD","RECUPERACION_NO_MEDIDA"));
    }
    private TrazabilidadJornada() {}
}
