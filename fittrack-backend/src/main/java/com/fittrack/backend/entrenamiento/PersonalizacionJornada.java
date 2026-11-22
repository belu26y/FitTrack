package com.fittrack.backend.entrenamiento;

import com.fittrack.backend.perfiles.PerfilResponse;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

final class PersonalizacionJornada {
    static final String VERSION = "personalizacion-v6";
    private static final List<String> NIVELES = List.of("PRINCIPIANTE", "INTERMEDIO", "AVANZADO");
    private static final Set<String> TREN_INFERIOR = Set.of("CUADRICEPS", "ISQUIOTIBIALES", "GLUTEOS",
            "PANTORRILLAS", "ABDUCTORES", "ADUCTORES");
    private static final List<String> BASE = List.of("CUADRICEPS", "ESPALDA", "PECHO", "GLUTEOS", "ABDOMINALES");

    record Exposicion(long grupo, boolean principal, LocalDate fecha, OffsetDateTime fin, int series) {}
    record Planificado(int dias, Set<Long> grupos) {}
    record SeriePrevia(long ejercicio, LocalDate fecha, BigDecimal kg, int reps,
                       long sesion, long serie, BigDecimal cargaOriginal, String unidad, OffsetDateTime fin,
                       String equipo, String identificacion, String configuracion, String convencion,
                       BigDecimal asistenciaKg, BigDecimal pesoCorporalKg, Integer rir) {
        SeriePrevia(long ejercicio, LocalDate fecha, BigDecimal kg, int reps, long sesion, long serie,
                BigDecimal cargaOriginal, String unidad, OffsetDateTime fin, String equipo, String identificacion,
                String configuracion, String convencion, BigDecimal asistenciaKg, BigDecimal pesoCorporalKg) {
            this(ejercicio,fecha,kg,reps,sesion,serie,cargaOriginal,unidad,fin,equipo,identificacion,configuracion,convencion,asistenciaKg,pesoCorporalKg,null);
        }
        SeriePrevia(long ejercicio, LocalDate fecha, BigDecimal kg, int reps, long sesion, long serie,
                   BigDecimal cargaOriginal, String unidad, OffsetDateTime fin,
                   String equipo, String identificacion, String configuracion, String convencion) {
            this(ejercicio,fecha,kg,reps,sesion,serie,cargaOriginal,unidad,fin,equipo,identificacion,configuracion,convencion,null,null);
        }
        SeriePrevia(long ejercicio, LocalDate fecha, BigDecimal kg, int reps, long sesion, long serie,
                   BigDecimal cargaOriginal, String unidad, OffsetDateTime fin) {
            this(ejercicio,fecha,kg,reps,sesion,serie,cargaOriginal,unidad,fin,null,null,null,null);
        }
    }
    record Contexto(ZonedDateTime ahora, PerfilResponse perfil, List<Exposicion> exposiciones,
                    List<Planificado> plan, List<SeriePrevia> cargas, Map<String,Long> grupos, boolean descansoHoy,
                    boolean inicioGradual, boolean limitarEquipo, OffsetDateTime fechaPeso) {
        Contexto(ZonedDateTime ahora, PerfilResponse perfil, List<Exposicion> exposiciones,
                List<Planificado> plan, List<SeriePrevia> cargas, Map<String,Long> grupos, boolean descansoHoy,
                boolean inicioGradual, boolean limitarEquipo) {
            this(ahora,perfil,exposiciones,plan,cargas,grupos,descansoHoy,inicioGradual,limitarEquipo,null);
        }
    }
    record Seleccion(List<Long> grupos, List<Map<String,Object>> candidatos, List<String> motivos) {}

    static int seriesOrientativas(Contexto contexto, int series) {
        return contexto.inicioGradual() ? Math.min(series, 2) : series;
    }

    static Seleccion seleccionar(Contexto contexto, List<Map<String,Object>> catalogo, String nivel, int minutos) {
        return seleccionar(contexto,catalogo,nivel,minutos,List.of());
    }

    static Seleccion seleccionar(Contexto contexto, List<Map<String,Object>> catalogo, String nivel, int minutos, List<Long> solicitados) {
        var elegibles = catalogo.stream()
                .filter(e -> NIVELES.contains(e.get("dificultad")) && NIVELES.indexOf(e.get("dificultad")) <= NIVELES.indexOf(nivel))
                .filter(e -> !grupos(e,"principales",contexto).isEmpty()).toList();
        var riesgo = new HashMap<Long,Double>();
        for (var exposicion : contexto.exposiciones()) {
            if (!exposicionValida(contexto, exposicion)) continue;
            long horas = exposicion.fin() == null
                    ? Duration.between(exposicion.fecha().atStartOfDay(), contexto.ahora().toLocalDate().atStartOfDay()).toHours()
                    : Duration.between(exposicion.fin().toInstant(), contexto.ahora().toInstant()).toHours();
            double recencia = horas < 24 ? 1 : horas < 48 ? .5 : .15;
            riesgo.merge(exposicion.grupo(), exposicion.series() * recencia * (exposicion.principal() ? 1 : .5), Double::sum);
        }
        var hoy = contexto.plan().stream().filter(p -> p.dias() == 0).findFirst()
                .map(Planificado::grupos).orElse(Set.of());
        var proximos = new HashSet<Long>();
        contexto.plan().stream().filter(p -> p.dias() == 1 || p.dias() == 2).forEach(p -> proximos.addAll(p.grupos()));
        var codigos = new HashMap<Long,String>();
        contexto.grupos().forEach((codigo,id) -> codigos.put(id,codigo));
        var posibles = elegibles.stream().flatMap(e -> grupos(e,"principales",contexto).stream()).distinct()
                .sorted(Comparator.comparingDouble((Long g) -> riesgo.getOrDefault(g,0.0)
                        + (proximos.contains(g) ? 3 : 0) - (hoy.contains(g) ? 4 : 0))
                        .thenComparingInt(g -> BASE.contains(codigos.get(g)) ? BASE.indexOf(codigos.get(g)) : BASE.size())
                        .thenComparingLong(Long::longValue)).toList();
        Integer dias = contexto.perfil().disponibilidadSemanal();
        int limite = minutos <= 30 || (dias != null && dias >= 4) ? 2 : 3;
        var elegidos = new LinkedHashSet<Long>();
        if (!solicitados.isEmpty()) {
            elegidos.addAll(solicitados);
        } else if (!posibles.isEmpty()) {
            long primero = posibles.getFirst();
            elegidos.add(primero);
            if (limite > 1 && (dias == null || dias <= 3) && hoy.isEmpty()) {
                boolean inferior = TREN_INFERIOR.contains(codigos.get(primero));
                posibles.stream().filter(g -> !g.equals(primero) && !proximos.contains(g)
                        && riesgo.getOrDefault(g,0.0) < 4
                        && TREN_INFERIOR.contains(codigos.get(g)) != inferior).findFirst().ifPresent(elegidos::add);
            }
            posibles.stream().filter(g -> riesgo.getOrDefault(g,0.0) < 4 || hoy.contains(g))
                    .filter(g -> hoy.contains(g) || !proximos.contains(g))
                    .filter(g -> hoy.isEmpty() || !hoy.contains(primero) || hoy.contains(g))
                    .filter(g -> !elegidos.contains(g)).limit(limite-elegidos.size()).forEach(elegidos::add);
        }
        var compatibles = elegibles.stream().filter(e -> grupos(e,"principales",contexto).stream().anyMatch(elegidos::contains)).toList();
        var preferidos = compatibles.stream().filter(e -> grupos(e,"principales",contexto).stream()
                        .noneMatch(g -> !elegidos.contains(g) && (proximos.contains(g) || riesgo.getOrDefault(g,0.0) >= 4)))
                .filter(e -> grupos(e,"secundarios",contexto).stream()
                        .noneMatch(g -> !elegidos.contains(g) && riesgo.getOrDefault(g,0.0) >= 6)).toList();
        var motivos = new ArrayList<String>();
        if (contexto.limitarEquipo()) motivos.add("EQUIPO_DISPONIBLE");
        if (contexto.inicioGradual()) motivos.add("INICIO_GRADUAL");
        if (elegidos.stream().anyMatch(hoy::contains)) motivos.add("PLAN_HOY");
        if (!proximos.isEmpty()) motivos.add("PLAN_PROXIMO");
        if (!riesgo.isEmpty()) motivos.add("TRABAJO_RECIENTE");
        if (riesgo.isEmpty() && hoy.isEmpty() && proximos.isEmpty()) motivos.add("PUNTO_DE_PARTIDA");
        if (contexto.descansoHoy()) motivos.add("DESCANSO_PLANIFICADO");
        if (solicitados.isEmpty() && dias != null && minutos > 30 && hoy.isEmpty()) motivos.add(dias >= 4 ? "FOCO_SEMANAL" : "DISTRIBUCION_SEMANAL");
        if (elegidos.stream().anyMatch(g -> riesgo.getOrDefault(g,0.0) >= 4 || proximos.contains(g))
                || (preferidos.isEmpty() && !compatibles.isEmpty())) motivos.add("SOLAPAMIENTO");
        motivos.add("NIVEL_TIEMPO");
        return new Seleccion(List.copyOf(elegidos), preferidos.isEmpty() ? compatibles : preferidos, List.copyOf(motivos));
    }

    private static List<Long> grupos(Map<String,Object> candidato, String campo, Contexto contexto) {
        return Arrays.stream((Object[]) candidato.get(campo)).map(contexto.grupos()::get)
                .filter(Objects::nonNull).toList();
    }

    static boolean exposicionValida(Contexto contexto, Exposicion e) {
        return e.fecha()!=null && !e.fecha().isAfter(contexto.ahora().toLocalDate())
                && !e.fecha().isBefore(contexto.ahora().toLocalDate().minusDays(6))
                && e.series()>0 && (e.fin()==null || !e.fin().toInstant().isAfter(contexto.ahora().toInstant()));
    }

    private PersonalizacionJornada() {}
}
