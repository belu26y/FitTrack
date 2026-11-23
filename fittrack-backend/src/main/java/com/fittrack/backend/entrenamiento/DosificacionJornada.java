package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;

/** Versioned product heuristics, not load prescriptions. See DOSIFICACION.md for provenance. */
final class DosificacionJornada {
    static final String VERSION = "dosificacion-v2";
    record Historial(String estado, int dias, int series, int reps, List<Long> registros) {}
    record Dosis(int orden, int series, int repsMin, int repsMax, int descanso, int segundos,
                 List<String> motivos, List<String> seleccion, Historial historial, String esfuerzo, EvidenciaRir.Referencia rir) {}
    record Resultado(List<Map<String,Object>> ejercicios, Map<Long,Dosis> detalle, int segundos, List<Long> omitidos) {}

    static Resultado aplicar(Contexto c, Set<String> objetivos, String nivel, int minutos,
            List<Map<String,Object>> ejercicios, Map<Long,Map<String,Object>> catalogo,
            Map<String,Object> evaluacion) {
        String nivelAplicado = ContextoFisicoJornada.nivelAplicado(c.perfil().nivelExperiencia(), nivel);
        boolean inicial = "PRINCIPIANTE".equals(nivelAplicado);
        var detalle=new LinkedHashMap<Long,Dosis>();
        var finales=new ArrayList<Map<String,Object>>();
        for(var e:ejercicios) {
            long id=((Number)e.get("idEjercicio")).longValue();
            var item=catalogo.get(id);
            boolean corporal=Boolean.TRUE.equals(item.get("corporal"));
            var h=historial(c,id,nivelAplicado,corporal);
            // The proposal has no verified assistance setting to match an assisted session.
            if (corporal && "CONSISTENTE".equals(h.estado())) {
                var referencias = new HashSet<>(h.registros());
                if (c.cargas().stream().anyMatch(s -> referencias.contains(s.serie())
                    && s.asistenciaKg()!=null && s.asistenciaKg().signum()>0))
                    h=new Historial("ASISTENCIA_ACTUAL_NO_VERIFICADA",h.dias(),0,0,h.registros());
            }
            boolean conocido=false, nuevo=false;
            if(evaluacion.get("declaraciones") instanceof List<?> declaraciones) for(var d:declaraciones) {
                if(d instanceof Map<?,?> m && Objects.equals(m.get("ejercicio"),id)
                        && "DECLARADO_NO_CERTIFICADO".equals(m.get("estado"))) {
                    conocido="PUEDO".equals(m.get("experiencia"));
                    nuevo="NO_PROBADO".equals(m.get("experiencia"));
                    if(m.get("equipo") instanceof String equipo && !equipo.isBlank()
                            && c.cargas().stream().filter(x->x.ejercicio()==id).anyMatch(x->!equipo.equals(x.equipo())
                                || !Objects.toString(m.get("identificacion"),"").equals(Objects.toString(x.identificacion(),""))))
                        h=new Historial("CONFIGURACION_ACTUAL_DISTINTA",h.dias(),0,0,h.registros());
                }
            }
            var motivos=new ArrayList<String>();
            motivos.add("OBJETIVO_NIVEL");
            if (!Objects.equals(c.perfil().nivelExperiencia(), nivel)) motivos.add("EXPERIENCIA_REGISTRADA_PRUDENTE");
            boolean fuerza=objetivos.contains("FUERZA") && !inicial;
            int min=fuerza?6:objetivos.contains("FUERZA") || objetivos.contains("HIPERTROFIA")?8:10;
            int max=fuerza?8:objetivos.contains("FUERZA") || objetivos.contains("HIPERTROFIA")?12:15;
            int series=inicial?2:3;
            int descanso=fuerza?180:inicial?120:90;
            if("CONSISTENTE".equals(h.estado())) {
                series=Math.min(series,Math.max(1,Math.min(3,h.series())));
                max=Math.min(max,h.reps()); min=Math.min(min,Math.max(1,max-2));
                motivos.add("DESEMPENO_COMPARABLE_SIN_SUBIR_KG");
                if(corporal) motivos.add("PESO_CORPORAL_COMPATIBLE");
            } else {
                series=Math.min(series,2); motivos.add("PUNTO_INICIAL_SIN_EVIDENCIA_SUFICIENTE");
            }
            if("PESO_ACTUAL_NO_VERIFICABLE".equals(h.estado()))motivos.add("PESO_ACTUAL_NO_VERIFICABLE");
            if(nuevo) { series=1; max=Math.min(max,8);min=Math.min(min,6);motivos.add("EJERCICIO_NO_PROBADO"); }
            else if(!conocido && !"CONSISTENTE".equals(h.estado())) {
                max=Math.min(max,10);min=Math.min(min,8);motivos.add("CAPACIDAD_NO_CONFIRMADA");
            } else if(conocido) motivos.add("CAPACIDAD_AUTODECLARADA_NO_CERTIFICADA");
            if(c.inicioGradual()) { series=Math.min(series,2);motivos.add("INICIO_GRADUAL"); }
            var grupos=new HashSet<Long>();
            for(String campo:List.of("principales","secundarios"))
                for(Object g:(Object[])item.get(campo)) if(c.grupos().containsKey(g)) grupos.add(c.grupos().get(g));
            double trabajo=c.exposiciones().stream().filter(x->exposicionValida(c,x) && grupos.contains(x.grupo()))
                .filter(x->x.fin()!=null && Duration.between(x.fin().toInstant(),c.ahora().toInstant()).toHours()<48)
                .mapToDouble(x->x.series()*(x.principal()?1:.5)).sum();
            if(trabajo>=4) { series=Math.max(1,series-1);descanso=Math.min(180,Math.max(120,descanso+30));motivos.add("EXPOSICION_RECIENTE"); }
            var seleccion=new ArrayList<String>(List.of("ORDEN_RANKING_HIBRIDO","NIVEL_GRUPOS_COMPATIBLES"));
            if(c.limitarEquipo()) seleccion.add("EQUIPO_DISPONIBLE");
            if(item.containsKey("preferencia")) seleccion.add("DECLARACION_O_VARIANTE");
            var referenciaRir=EvidenciaRir.evaluar(c,id,h,nivelAplicado);
            var dosis=new Dosis(finales.size()+1,series,min,max,descanso,coste(series,max,descanso),
                List.copyOf(motivos),List.copyOf(seleccion),h,referenciaRir.estado().equals("REFERENCIA_REPETIDA")?"RIR_AUTODECLARADO_REPETIDO":"SIN_AJUSTE_POR_RIR",referenciaRir);
            detalle.put(id,dosis);finales.add(new LinkedHashMap<>(e));
        }
        // Keep ranking order; reduce volume from the end, never shorten rest to fill a budget.
        int limite=minutos*60;
        while(total(detalle)>limite && detalle.values().stream().anyMatch(d->d.series()>1)) {
            var ids=new ArrayList<>(detalle.keySet());Collections.reverse(ids);
            for(long id:ids) {
                var d=detalle.get(id);
                if(d.series()>1) {detalle.put(id,recortar(d));break;}
            }
        }
        var omitidos=new ArrayList<Long>();
        while(total(detalle)>limite && !finales.isEmpty()) {
            long id=((Number)finales.removeLast().get("idEjercicio")).longValue();detalle.remove(id);omitidos.add(id);
        }
        for(var e:finales) {
            var d=detalle.get(((Number)e.get("idEjercicio")).longValue());
            e.put("series",d.series());e.put("repsMin",d.repsMin());e.put("repsMax",d.repsMax());e.put("descanso",d.descanso());
        }
        return new Resultado(finales,detalle,finales.isEmpty()?0:total(detalle),List.copyOf(omitidos));
    }
    private static Dosis recortar(Dosis d) {
        var razones=new ArrayList<>(d.motivos());if(!razones.contains("PRESUPUESTO_TIEMPO"))razones.add("PRESUPUESTO_TIEMPO");
        return new Dosis(d.orden(),d.series()-1,d.repsMin(),d.repsMax(),d.descanso(),coste(d.series()-1,d.repsMax(),d.descanso()),
            List.copyOf(razones),d.seleccion(),d.historial(),d.esfuerzo(),d.rir());
    }
    static int coste(int series,int reps,int descanso) { return series*reps*4+(series-1)*descanso+90; }
    private static int total(Map<Long,Dosis> dosis) { return 300+dosis.values().stream().mapToInt(Dosis::segundos).sum(); }

    static Historial historial(Contexto c,long id,String nivel,boolean corporal) {
        var previas=c.cargas().stream().filter(s->s.ejercicio()==id).toList();
        if(previas.isEmpty())return new Historial("SIN_HISTORIAL",0,0,0,List.of());
        var validas=previas.stream().filter(s->s.fecha()!=null && s.fin()!=null && s.sesion()>0 && s.serie()>0 && s.reps()>0 && s.reps()<=20)
            .filter(s->!s.fecha().isBefore(c.ahora().toLocalDate().minusDays(41)) && !s.fecha().isAfter(c.ahora().toLocalDate())
                && !s.fin().toInstant().isAfter(c.ahora().toInstant()))
            .filter(s->configuracion(s,corporal)!=null).toList();
        int necesarios="PRINCIPIANTE".equals(nivel)?3:2;
        if (corporal && !validas.isEmpty() && validas.size()==previas.size() && ContextoFisicoJornada.pesoVerificable(c)) {
            var ultima=validas.stream().max(Comparator.comparing(SeriePrevia::fin).thenComparingLong(SeriePrevia::serie)).orElseThrow();
            var configuracionActual=configuracion(ultima,true);
            var cohorte=validas.stream().collect(Collectors.groupingBy(SeriePrevia::sesion)).values().stream()
                .sorted(Comparator.comparing((List<SeriePrevia> s)->s.getFirst().fin()).reversed())
                .takeWhile(s->s.stream().allMatch(r->r.pesoCorporalKg().compareTo(c.perfil().pesoKg())==0
                    && configuracionActual.equals(configuracion(r,true)))).toList();
            long diasComparables=cohorte.stream()
                .filter(s->s.stream().map(SeriePrevia::serie).distinct().count()>=2)
                .map(s->s.getFirst().fecha()).distinct().count();
            if (diasComparables>=necesarios) {
                validas=cohorte.stream().flatMap(List::stream).toList();
                previas=validas;
            }
        }
        var ids=validas.stream().map(SeriePrevia::serie).distinct().toList();
        if(validas.isEmpty())return new Historial("INSUFICIENTE",0,0,0,ids);
        if(validas.stream().map(s->configuracion(s,corporal)).distinct().count()>1)
            return new Historial("CONFIGURACION_DISTINTA",0,0,0,ids);
        var sesiones=validas.stream().collect(Collectors.groupingBy(SeriePrevia::sesion)).values().stream()
            .filter(s->s.stream().map(SeriePrevia::serie).distinct().count()>=2)
            .sorted(Comparator.comparing((List<SeriePrevia> s)->s.getFirst().fin()).reversed()).toList();
        var fechas=new HashSet<java.time.LocalDate>();
        var recientes=sesiones.stream().filter(s->fechas.add(s.getFirst().fecha())).limit(3).toList();
        int dias=recientes.size();
        if(dias<necesarios || validas.size()!=previas.size())return new Historial("INSUFICIENTE",dias,0,0,ids);
        var series=recientes.stream().flatMap(List::stream).toList();
        var rep=series.stream().mapToInt(SeriePrevia::reps).summaryStatistics();
        if(rep.getMax()-rep.getMin()>4 || !corporal && series.stream().map(s->s.kg().stripTrailingZeros()).distinct().count()>1)
            return new Historial("CONTRADICTORIO",dias,0,0,ids);
        if(corporal && !ContextoFisicoJornada.pesoVerificable(c))
            return new Historial("PESO_ACTUAL_NO_VERIFICABLE",dias,0,0,ids);
        if(corporal && validas.stream().anyMatch(s->s.pesoCorporalKg().compareTo(c.perfil().pesoKg())!=0))
            return new Historial("PESO_ACTUAL_DISTINTO",dias,0,0,ids);
        return new Historial("CONSISTENTE",dias,recientes.stream().mapToInt(List::size).min().orElse(1),rep.getMin(),ids);
    }
    private static String configuracion(SeriePrevia s,boolean corporal) {
        if(s.equipo()==null || s.configuracion()==null || s.configuracion().isBlank() || s.convencion()==null)return null;
        if(corporal) {
            if(!"CORPORAL".equals(s.equipo()) || !"CORPORAL".equals(s.convencion()) || s.pesoCorporalKg()==null
                    || s.pesoCorporalKg().signum()<=0 || s.asistenciaKg()==null || s.asistenciaKg().signum()<0
                    || s.kg()!=null && s.kg().signum()>0 || s.cargaOriginal()!=null && s.cargaOriginal().signum()>0)return null;
        } else {
            if(s.kg()==null || s.kg().signum()<=0 || s.cargaOriginal()==null || !Set.of("KG","LB").contains(Objects.toString(s.unidad(),""))
                    || !Set.of("TOTAL","POR_LADO","POR_MANCUERNA").contains(s.convencion())
                    || "POR_MANCUERNA".equals(s.convencion()) && !"MANCUERNAS".equals(s.equipo())
                    || !Set.of("BARRA","MANCUERNAS","KETTLEBELL").contains(s.equipo()) && (s.identificacion()==null || s.identificacion().isBlank()))return null;
            var kg=s.cargaOriginal().multiply("LB".equals(s.unidad())?new BigDecimal("0.45359237"):BigDecimal.ONE).setScale(2,java.math.RoundingMode.HALF_UP);
            if(kg.compareTo(s.kg())!=0)return null;
        }
        return s.equipo()+"|"+Objects.toString(s.identificacion(),"")+"|"+s.configuracion()+"|"+s.convencion()
            +(corporal?"|"+s.pesoCorporalKg().stripTrailingZeros()+"|"+s.asistenciaKg().stripTrailingZeros():"");
    }
    private DosificacionJornada() {}
}
