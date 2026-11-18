package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;

/** Evidence quality, not physiological estimates. No demographic values are copied to the audit. */
final class TrazabilidadJornada {
    record RevisionCarga(String estado, List<String> motivos, List<Map<String,Object>> registrosEvaluados,
                         int diasConRepeticiones, int diasNecesarios) {}

    static RevisionCarga carga(Contexto ctx, long ejercicio, int reps, String nivel, boolean corporal) {
        var motivos=new LinkedHashSet<String>();
        var registros=new ArrayList<Map<String,Object>>();
        var dias=new HashMap<java.time.LocalDate,Integer>();
        if(corporal) motivos.add("PESO_CORPORAL_SIN_CONTEXTO");
        for(var s:ctx.cargas()) {
            if(s.ejercicio()!=ejercicio) continue; // Never borrow history from a variant.
            var problemas=new ArrayList<String>();
            if(s.fecha()==null || s.fecha().isAfter(ctx.ahora().toLocalDate())
                    || s.fecha().isBefore(ctx.ahora().toLocalDate().minusDays(41))
                    || s.fin()==null || s.fin().toInstant().isAfter(ctx.ahora().toInstant()))
                problemas.add("FECHA_NO_COMPARABLE");
            if(s.kg()==null || s.kg().signum()<=0 || s.cargaOriginal()==null
                    || !Set.of("KG","LB").contains(Objects.toString(s.unidad(),""))
                    || !normalizacionValida(s)) problemas.add("UNIDAD_NO_COMPARABLE");
            if(s.reps()<reps || s.reps()>reps+2) problemas.add("REPETICIONES_NO_COMPARABLES");
            if(s.sesion()<=0 || s.serie()<=0) problemas.add("REGISTRO_SIN_IDENTIFICAR");
            if(problemas.isEmpty()) dias.merge(s.fecha(),1,Integer::sum);
            motivos.addAll(problemas);
            // IDs, date and validation outcome suffice; no notes, free text or another account's data.
            registros.add(Map.of("sesion",s.sesion(),"serie",s.serie(),"ejercicio",s.ejercicio(),
                    "fecha",Objects.toString(s.fecha(),""),"repeticiones",s.reps(),"problemas",problemas));
        }
        int necesarios="PRINCIPIANTE".equals(nivel)?3:2;
        int comparables=(int)dias.values().stream().filter(n->n>=2).count();
        if(registros.isEmpty()) motivos.add("SIN_HISTORIAL");
        else {
            if(comparables<necesarios) motivos.add("HISTORIAL_INSUFICIENTE");
            // Existing sessions do not capture device identity, assistance or load convention.
            // A current equipment declaration cannot certify a past session's configuration.
            motivos.add("CONFIGURACION_NO_REGISTRADA");
        }
        return new RevisionCarga("ABSTENCION",List.copyOf(motivos),registros,comparables,necesarios);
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
        fisicos.put("peso",Map.of("presente",p.pesoKg()!=null,"uso","SIN_MEDICION_FECHADA_VARIANTE_ASISTENCIA"));
        fisicos.put("estatura",Map.of("presente",p.estaturaCm()!=null,"uso","SIN_DIMENSIONES_VERIFICADAS_EQUIPO"));
        fisicos.put("genero",Map.of("presente",p.genero()!=null,"uso","FUERA_DEL_MODELO_NO_INFIERE_CAPACIDAD"));
        return Map.of("version",VERSION,"instante",c.ahora().toOffsetDateTime().toString(),
                "atributosFisicos",fisicos,"procedencia","REGLAS_SOBRE_DECLARACIONES_Y_REGISTROS",
                "exposicionesConsideradas",c.exposiciones().stream().filter(e->exposicionValida(c,e)).toList(),
                "exposicionesDescartadas",c.exposiciones().stream().filter(e->!exposicionValida(c,e)).count(),
                "planConsiderado",c.plan(),"reglas",List.of("EXPOSICION_7_DIAS_ORIENTATIVA","CARGAS_42_DIAS",
                        "REPETICIONES_OBJETIVO_A_MAS_2","DOS_SERIES_POR_DIA","CONFIGURACION_REQUERIDA"),
                "limites",List.of("DECLARACION_NO_CERTIFICA_CAPACIDAD","RECUPERACION_NO_MEDIDA"));
    }
    private TrazabilidadJornada() {}
}
