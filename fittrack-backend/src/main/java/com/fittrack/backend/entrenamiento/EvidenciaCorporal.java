package com.fittrack.backend.entrenamiento;

import java.util.*;
import java.util.stream.Collectors;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;
import static com.fittrack.backend.entrenamiento.TrazabilidadJornada.RevisionCarga;

final class EvidenciaCorporal {
    private EvidenciaCorporal() {}

    // Exact reported mass and assistance are evidence conditions, not estimates of force.
    static RevisionCarga evaluar(Contexto contexto,long ejercicio,int reps,String nivel) {
        int necesarios = "PRINCIPIANTE".equals(nivel) ? 3 : 2;
        var motivos = new LinkedHashSet<String>();
        var evaluadas = new ArrayList<Map<String,Object>>();
        var orden = Comparator.comparing(SeriePrevia::fecha).thenComparing(SeriePrevia::fin)
                .thenComparingLong(SeriePrevia::sesion).thenComparingLong(SeriePrevia::serie);
        var fechasValidas = contexto.cargas().stream().filter(s -> s.ejercicio()==ejercicio)
                .filter(s -> fechaValida(contexto,s)).toList();
        var reciente = fechasValidas.stream().max(orden).orElse(null);
        var compatibles = new ArrayList<SeriePrevia>();
        var diasEjecucion = new HashSet<java.time.LocalDate>();
        boolean contextoDistinto = false;
        for(var serie : contexto.cargas()) {
            if(serie.ejercicio()!=ejercicio) continue;
            boolean ejecucion = fechaValida(contexto,serie) && serie.reps()>0 && serie.sesion()>0 && serie.serie()>0;
            if(ejecucion) diasEjecucion.add(serie.fecha());
            var razones = calidad(contexto,serie,reps);
            if(razones.isEmpty() && reciente!=null && calidad(contexto,reciente,reps).isEmpty()) {
                if(serie.pesoCorporalKg().compareTo(reciente.pesoCorporalKg())!=0) razones.add("CORPORAL_PESO_DISTINTO");
                if(serie.asistenciaKg().compareTo(reciente.asistenciaKg())!=0) razones.add("CORPORAL_ASISTENCIA_DISTINTA");
                if(!Objects.equals(serie.configuracion(),reciente.configuracion())) razones.add("CORPORAL_CONFIG_DISTINTA");
                if(razones.isEmpty()) compatibles.add(serie);
            }
            boolean distinto = razones.stream().anyMatch(r -> Set.of("CORPORAL_PESO_DISTINTO",
                    "CORPORAL_ASISTENCIA_DISTINTA","CORPORAL_CONFIG_DISTINTA").contains(r));
            contextoDistinto |= distinto;
            motivos.addAll(razones);
            evaluadas.add(Map.of("sesion",serie.sesion(),"serie",serie.serie(),"ejercicio",serie.ejercicio(),
                    "fecha",Objects.toString(serie.fecha(),""),"repeticiones",serie.reps(),"ejecucionRegistrada",ejecucion,
                    "comparacion",razones.isEmpty() && compatibles.contains(serie) ? "ESTRICTA" : distinto ? "CONTEXTO_DISTINTO" : "INSUFICIENTE",
                    "problemas",razones));
        }
        var porSesion = compatibles.stream().collect(Collectors.groupingBy(SeriePrevia::sesion));
        int dias = (int) porSesion.values().stream().filter(series -> series.size()>=2)
                .map(series -> series.getFirst().fecha()).distinct().count();
        boolean recienteRespaldada = reciente!=null && porSesion.getOrDefault(reciente.sesion(),List.of()).size()>=2;
        boolean suficiente = recienteRespaldada && dias>=necesarios;
        if(suficiente) motivos.add("CORPORAL_HISTORIAL_COMPARABLE");
        else motivos.add(evaluadas.isEmpty()?"SIN_HISTORIAL":"CORPORAL_HISTORIAL_INSUFICIENTE");
        String estado = suficiente ? "EVIDENCIA_CORPORAL" : contextoDistinto ? "CONTEXTO_CORPORAL_DISTINTO" : "ABSTENCION";
        return new RevisionCarga(estado,List.copyOf(motivos),evaluadas,dias,necesarios,null,diasEjecucion.size());
    }

    private static List<String> calidad(Contexto contexto,SeriePrevia serie,int reps) {
        var razones = new ArrayList<String>();
        if(!fechaValida(contexto,serie)) razones.add("FECHA_NO_COMPARABLE");
        if(serie.pesoCorporalKg()==null || serie.pesoCorporalKg().signum()<=0) razones.add("CORPORAL_PESO_INSUFICIENTE");
        if(serie.asistenciaKg()==null || serie.asistenciaKg().signum()<0) razones.add("CORPORAL_ASISTENCIA_DESCONOCIDA");
        if(!"CORPORAL".equals(serie.equipo()) || !"CORPORAL".equals(serie.convencion())
                || serie.configuracion()==null || serie.configuracion().isBlank()) razones.add("CONFIGURACION_NO_REGISTRADA");
        if(serie.cargaOriginal()!=null && serie.cargaOriginal().signum()>0
                || serie.kg()!=null && serie.kg().signum()>0) razones.add("CORPORAL_CARGA_EXTERNA");
        if(serie.reps()<reps || serie.reps()>reps+2) razones.add("REPETICIONES_NO_COMPARABLES");
        if(serie.sesion()<=0 || serie.serie()<=0) razones.add("REGISTRO_SIN_IDENTIFICAR");
        return razones;
    }

    private static boolean fechaValida(Contexto contexto,SeriePrevia serie) {
        return serie.fecha()!=null && serie.fin()!=null && !serie.fecha().isAfter(contexto.ahora().toLocalDate())
                && !serie.fecha().isBefore(contexto.ahora().toLocalDate().minusDays(41))
                && !serie.fin().toInstant().isAfter(contexto.ahora().toInstant());
    }
}
