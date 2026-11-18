package com.fittrack.backend.entrenamiento;

import java.util.*;
import java.util.stream.Collectors;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;

/** Descriptive self-reports only. Uses the existing comparability policy; never changes dosage or kg. */
final class EvidenciaRir {
    record Referencia(String estado, Integer minimo, Integer maximo, int dias, int respuestas,
                      List<Long> series, String uso) {}
    static Referencia evaluar(Contexto c,long ejercicio,DosificacionJornada.Historial h,String nivel) {
        var reportadas=c.cargas().stream().filter(s->s.ejercicio()==ejercicio && s.rir()!=null).toList();
        if(reportadas.isEmpty())return new Referencia("SIN_RIR",null,null,0,0,List.of(),"ABSTENCION");
        if(!"CONSISTENTE".equals(h.estado()))return new Referencia("NO_COMPARABLE",null,null,0,0,List.of(),"ABSTENCION");
        var porSesion=c.cargas().stream().filter(s->s.ejercicio()==ejercicio && h.registros().contains(s.serie()))
            .collect(Collectors.groupingBy(SeriePrevia::sesion)).values().stream()
            .filter(s->s.size()>=2).sorted(Comparator.comparing((List<SeriePrevia> s)->s.getFirst().fin()).reversed()).toList();
        var fechas=new HashSet<java.time.LocalDate>();
        var recientes=porSesion.stream().filter(s->fechas.add(s.getFirst().fecha())).limit(3).toList();
        var registros=recientes.stream().flatMap(List::stream).toList();
        var conRir=registros.stream().filter(s->s.rir()!=null && s.rir()>=0 && s.rir()<=10).toList();
        int dias=(int)recientes.stream().filter(s->s.stream().allMatch(x->x.rir()!=null && x.rir()>=0 && x.rir()<=10)).count();
        int necesarios="PRINCIPIANTE".equals(nivel)?3:2;
        var ids=conRir.stream().map(SeriePrevia::serie).distinct().toList();
        if(dias<necesarios || conRir.size()!=registros.size())
            return new Referencia("INSUFICIENTE",null,null,dias,conRir.size(),ids,"ABSTENCION");
        var valores=conRir.stream().mapToInt(SeriePrevia::rir).summaryStatistics();
        return new Referencia("REFERENCIA_REPETIDA",valores.getMin(),valores.getMax(),dias,conRir.size(),ids,"CONTEXTO_SIN_PROGRESION_AUTOMATICA");
    }
    private EvidenciaRir() {}
}
