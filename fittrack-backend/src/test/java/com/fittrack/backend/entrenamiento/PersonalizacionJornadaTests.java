package com.fittrack.backend.entrenamiento;

import com.fittrack.backend.perfiles.PerfilResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PersonalizacionJornadaTests {
    private static final ZonedDateTime AHORA = ZonedDateTime.parse("2026-11-17T08:00:00-04:00[America/La_Paz]");
    private static final Map<String,Long> GRUPOS = Map.of("ESPALDA",1L,"CUADRICEPS",2L,"PECHO",3L,"GLUTEOS",4L);
    private static final List<Map<String,Object>> CATALOGO = List.of(
            ejercicio(1,"PRINCIPIANTE","ESPALDA"), ejercicio(2,"PRINCIPIANTE","CUADRICEPS"),
            ejercicio(3,"PRINCIPIANTE","PECHO"), ejercicio(4,"PRINCIPIANTE","GLUTEOS"),
            ejercicio(5,"AVANZADO","CUADRICEPS"), ejercicio(6,"PRINCIPIANTE","CUADRICEPS","ESPALDA"));

    private static Map<String,Object> ejercicio(long id, String nivel, String principal, String... secundarios) {
        return Map.of("id",id,"dificultad",nivel,"principales",new String[]{principal},"secundarios",secundarios);
    }

    private static PerfilResponse perfil(Integer edad, String genero, String kg, String cm, Integer dias) {
        return new PerfilResponse(null,null,null,null,null,edad,cm == null ? null : new BigDecimal(cm),
                kg == null ? null : new BigDecimal(kg),null,dias,List.of(),genero,false);
    }

    private PersonalizacionJornada.Contexto contexto(PerfilResponse p, List<PersonalizacionJornada.Exposicion> trabajo,
            List<PersonalizacionJornada.Planificado> plan, List<PersonalizacionJornada.SeriePrevia> cargas) {
        return new PersonalizacionJornada.Contexto(AHORA,p,trabajo,plan,cargas,GRUPOS,false,false,false);
    }

    @Test void inicioSinHistorialNoInventaCargaNiAdmiteDificultadAvanzada() {
        var ctx = contexto(perfil(null,null,null,null,null),List.of(),List.of(),List.of());
        var corta = PersonalizacionJornada.seleccionar(ctx,CATALOGO,"PRINCIPIANTE",30);
        var larga = PersonalizacionJornada.seleccionar(ctx,CATALOGO,"PRINCIPIANTE",90);
        assertEquals(List.of(2L,1L),corta.grupos());
        assertEquals(3,larga.grupos().size());
        assertTrue(corta.candidatos().stream().allMatch(e -> e.get("dificultad").equals("PRINCIPIANTE")));
        assertTrue(corta.motivos().contains("PUNTO_DE_PARTIDA"));
        assertNull(PersonalizacionJornada.referencia(ctx,2,12,"PRINCIPIANTE"));
    }

    @Test void datosDemograficosNoSustituyenCapacidadObservada() {
        var base = contexto(perfil(20,"MUJER","50","155",3),List.of(),List.of(),List.of());
        var esperado = PersonalizacionJornada.seleccionar(base,CATALOGO,"INTERMEDIO",60);
        for (var p : List.of(perfil(45,"MUJER","50","155",3),perfil(70,"MUJER","50","155",3),
                perfil(20,"HOMBRE","50","155",3),perfil(20,"MUJER","80","155",3),perfil(20,"MUJER","50","181",3))) {
            var ctx = contexto(p,List.of(),List.of(),List.of());
            assertEquals(esperado,PersonalizacionJornada.seleccionar(ctx,CATALOGO,"INTERMEDIO",60));
            assertNull(PersonalizacionJornada.referencia(ctx,1,12,"INTERMEDIO"));
        }
    }

    @Test void tresDiasDeTrabajoYPlanCambianLaSeleccionYFiltranSolapamientoSecundario() {
        var trabajo = List.of(exposicion(1,16,1), exposicion(1,10,2), exposicion(1,8,3));
        var ctx = contexto(perfil(45,"MUJER","70","160",5),trabajo,
                List.of(new PersonalizacionJornada.Planificado(1,Set.of(3L))),List.of());
        var resultado = PersonalizacionJornada.seleccionar(ctx,CATALOGO,"AVANZADO",90);
        assertEquals(List.of(2L,4L),resultado.grupos());
        assertTrue(resultado.motivos().containsAll(List.of("TRABAJO_RECIENTE","PLAN_PROXIMO","FOCO_SEMANAL")));
        assertTrue(resultado.candidatos().stream().anyMatch(e -> e.get("id").equals(5L)));
        assertFalse(resultado.candidatos().stream().anyMatch(e -> e.get("id").equals(6L)));
    }

    private PersonalizacionJornada.Exposicion exposicion(long grupo, int series, int dias) {
        var fin = AHORA.minusDays(dias).plusHours(4);
        return new PersonalizacionJornada.Exposicion(grupo,true,fin.toLocalDate(),fin.toOffsetDateTime(),series);
    }

    @Test void inicioGradualCambiaSeriesYEdadSoloCambiaOrientacionConIgualPreferencia() {
        var anterior = contexto(perfil(70,"MUJER","70","160",3),List.of(),List.of(),List.of());
        var mayor = new PersonalizacionJornada.Contexto(AHORA,anterior.perfil(),List.of(),List.of(),
                List.of(),GRUPOS,false,true,false);
        var joven = new PersonalizacionJornada.Contexto(AHORA,perfil(20,"MUJER","70","160",3),
                List.of(),List.of(),List.of(),GRUPOS,false,true,false);
        assertEquals(3,PersonalizacionJornada.seriesOrientativas(anterior,3));
        assertEquals(2,PersonalizacionJornada.seriesOrientativas(mayor,3));
        assertEquals(2,PersonalizacionJornada.seriesOrientativas(joven,3));
        var propuestaMayor = PersonalizacionJornada.seleccionar(mayor,CATALOGO,"AVANZADO",60);
        var propuestaJoven = PersonalizacionJornada.seleccionar(joven,CATALOGO,"AVANZADO",60);
        assertEquals(propuestaJoven.candidatos(),propuestaMayor.candidatos());
        assertTrue(propuestaMayor.motivos().contains("PROGRESION_MAYORES"));
        assertFalse(propuestaJoven.motivos().contains("PROGRESION_MAYORES"));
    }

    @Test void descansoPlanificadoGeneraAlternativaFocalizada() {
        var ctx = new PersonalizacionJornada.Contexto(AHORA,perfil(null,null,null,null,3),
                List.of(),List.of(),List.of(),GRUPOS,true,false,false);
        var resultado = PersonalizacionJornada.seleccionar(ctx,CATALOGO,"INTERMEDIO",60);
        assertEquals(1,resultado.grupos().size());
        assertTrue(resultado.motivos().contains("DESCANSO_PLANIFICADO"));
    }

    @Test void laReferenciaUsaDiasSeriesRepeticionesYEvolucionDelMismoEjercicio() {
        var anteriores = List.of(serie(1,1,"45",12),serie(1,1,"42",12),serie(1,2,"50",13),
                serie(1,2,"48",12),serie(1,1,"90",4),serie(2,1,"100",12));
        var ctx = contexto(perfil(null,null,null,null,null),List.of(),List.of(),anteriores);
        assertEquals(new PersonalizacionJornada.Carga(new BigDecimal("42"),2,"MENOR",AHORA.toLocalDate().minusDays(1),12),
                PersonalizacionJornada.referencia(ctx,1,12,"AVANZADO"));
        assertNull(PersonalizacionJornada.referencia(ctx,1,12,"PRINCIPIANTE"));
        assertNull(PersonalizacionJornada.referencia(ctx,2,12,"AVANZADO"));
        assertNull(PersonalizacionJornada.referencia(ctx,1,20,"AVANZADO"));
    }

    private PersonalizacionJornada.SeriePrevia serie(long ejercicio, int dias, String kg, int reps) {
        return new PersonalizacionJornada.SeriePrevia(ejercicio,AHORA.toLocalDate().minusDays(dias),new BigDecimal(kg),reps);
    }
}
