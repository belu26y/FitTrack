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
        assertEquals("ABSTENCION",TrazabilidadJornada.carga(ctx,2,12,"PRINCIPIANTE",false).estado());
    }

    @Test void disponibilidadSemanalConcentraLaMismaJornada() {
        var tres = contexto(perfil(30,"MUJER","70","160",3),List.of(),List.of(),List.of());
        var cinco = contexto(perfil(30,"MUJER","70","160",5),List.of(),List.of(),List.of());
        assertEquals(3, PersonalizacionJornada.seleccionar(tres,CATALOGO,"INTERMEDIO",60).grupos().size());
        var concentrada = PersonalizacionJornada.seleccionar(cinco,CATALOGO,"INTERMEDIO",60);
        assertEquals(2, concentrada.grupos().size());
        assertTrue(concentrada.motivos().contains("FOCO_SEMANAL"));
    }

    @Test void datosDemograficosNoSustituyenCapacidadObservada() {
        var base = contexto(perfil(20,"MUJER","50","155",3),List.of(),List.of(),List.of());
        var esperado = PersonalizacionJornada.seleccionar(base,CATALOGO,"INTERMEDIO",60);
        for (var p : List.of(perfil(45,"MUJER","50","155",3),perfil(70,"MUJER","50","155",3),
                perfil(20,"HOMBRE","50","155",3),perfil(20,"MUJER","80","155",3),perfil(20,"MUJER","50","181",3))) {
            var ctx = contexto(p,List.of(),List.of(),List.of());
            assertEquals(esperado,PersonalizacionJornada.seleccionar(ctx,CATALOGO,"INTERMEDIO",60));
            assertEquals("ABSTENCION",TrazabilidadJornada.carga(ctx,1,12,"INTERMEDIO",false).estado());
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
        assertFalse(propuestaMayor.motivos().contains("PROGRESION_MAYORES"));
        assertEquals(propuestaJoven.motivos(),propuestaMayor.motivos());
        assertFalse(propuestaJoven.motivos().contains("PROGRESION_MAYORES"));
    }

    @Test void descansoPlanificadoInformaSinReducirGrupos() {
        var ctx = new PersonalizacionJornada.Contexto(AHORA,perfil(null,null,null,null,3),
                List.of(),List.of(),List.of(),GRUPOS,true,false,false);
        var resultado = PersonalizacionJornada.seleccionar(ctx,CATALOGO,"INTERMEDIO",60);
        var diaNormal = new PersonalizacionJornada.Contexto(AHORA,ctx.perfil(),List.of(),List.of(),List.of(),GRUPOS,false,false,false);
        assertEquals(PersonalizacionJornada.seleccionar(diaNormal,CATALOGO,"INTERMEDIO",60).grupos(),resultado.grupos());
        assertTrue(resultado.motivos().contains("DESCANSO_PLANIFICADO"));
    }

    @Test void comparacionEjecutable2CContra2DNoConfundeMismoEjercicioConConfiguracion() {
        var anteriores = List.of(serie(1,1,"45",12),serie(1,1,"42",12),serie(1,2,"50",13),
                serie(1,2,"48",12),serie(1,1,"90",4),serie(2,1,"100",12));
        var ctx = contexto(perfil(20,"MUJER","50","155",3),List.of(exposicion(1,8,1)),
                List.of(new PersonalizacionJornada.Planificado(1,Set.of(3L))),anteriores);
        var antes = new Fase2CBaseline.Contexto(AHORA,ctx.perfil(),
            ctx.exposiciones().stream().map(e->new Fase2CBaseline.Exposicion(e.grupo(),e.principal(),e.fecha(),e.fin(),e.series())).toList(),
            ctx.plan().stream().map(p->new Fase2CBaseline.Planificado(p.dias(),p.grupos())).toList(),
            anteriores.stream().map(s->new Fase2CBaseline.SeriePrevia(s.ejercicio(),s.fecha(),s.kg(),s.reps())).toList(),
            GRUPOS,false,false,false);
        assertEquals(new BigDecimal("42"),Fase2CBaseline.referencia(antes,1,12,"AVANZADO").kg());
        var despues=TrazabilidadJornada.carga(ctx,1,12,"AVANZADO",false);
        assertEquals("ABSTENCION",despues.estado());
        assertEquals(2,despues.diasConRepeticiones());
        assertTrue(despues.motivos().contains("CONFIGURACION_NO_REGISTRADA"));
        assertEquals(5,despues.registrosEvaluados().size());
        var a=Fase2CBaseline.seleccionar(antes,CATALOGO,"INTERMEDIO",60);
        var b=PersonalizacionJornada.seleccionar(ctx,CATALOGO,"INTERMEDIO",60);
        assertEquals(a.grupos(),b.grupos());
        assertEquals(a.candidatos(),b.candidatos());
        assertEquals(a.motivos(),b.motivos());
        assertEquals(Fase2CBaseline.seriesOrientativas(antes,3),PersonalizacionJornada.seriesOrientativas(ctx,3));
    }

    @Test void noConfundeCorporalConCargaExternaNiVariantes() {
        var ctx=contexto(perfil(30,"HOMBRE","80","180",3),List.of(),List.of(),List.of(serie(2,1,"40",12)));
        var carga=TrazabilidadJornada.carga(ctx,1,12,"INTERMEDIO",true);
        assertTrue(carga.motivos().contains("SIN_HISTORIAL"));
        assertTrue(carga.registrosEvaluados().isEmpty());
    }

    @Test void fechasUnidadesYNormalizacionSeValidanSinInferirConfiguracion() {
        var lb=new PersonalizacionJornada.SeriePrevia(1,AHORA.toLocalDate().minusDays(1),
            new BigDecimal("45.36"),12,10,20,new BigDecimal("100"),"LB",AHORA.minusDays(1).toOffsetDateTime());
        var ctx=contexto(perfil(null,null,null,null,null),List.of(),List.of(),List.of(lb));
        assertFalse(TrazabilidadJornada.carga(ctx,1,12,"AVANZADO",false).motivos().contains("UNIDAD_NO_COMPARABLE"));
        var invalida=new PersonalizacionJornada.SeriePrevia(1,AHORA.toLocalDate().plusDays(1),
            new BigDecimal("100"),4,10,21,new BigDecimal("100"),"LB",AHORA.plusDays(1).toOffsetDateTime());
        ctx=contexto(ctx.perfil(),List.of(),List.of(),List.of(invalida));
        assertTrue(TrazabilidadJornada.carga(ctx,1,12,"AVANZADO",false).motivos().containsAll(
            List.of("UNIDAD_NO_COMPARABLE","FECHA_NO_COMPARABLE","REPETICIONES_NO_COMPARABLES","HISTORIAL_INSUFICIENTE")));
    }

    @Test void exposicionFuturaNoInfluyeNiSeExplicaComoHistorialValido() {
        var futuro=new PersonalizacionJornada.Exposicion(2,true,AHORA.toLocalDate(),AHORA.plusHours(1).toOffsetDateTime(),50);
        var ctx=contexto(perfil(null,null,null,null,null),List.of(futuro),List.of(),List.of());
        var seleccion=PersonalizacionJornada.seleccionar(ctx,CATALOGO,"INTERMEDIO",60);
        assertFalse(seleccion.motivos().contains("TRABAJO_RECIENTE"));
        assertEquals(1L,TrazabilidadJornada.contexto(ctx).get("exposicionesDescartadas"));
    }

    @Test void distingueConvencionEquipoIdentidadYAsistencia() {
        var anteriores=sesionCarga(1,8,"20","MANCUERNAS",null,"par fijo","POR_MANCUERNA",12);
        var recientes=sesionCarga(1,4,"18","MANCUERNAS",null,"par fijo","POR_MANCUERNA",12);
        var validas=new ArrayList<>(anteriores);
        validas.addAll(recientes);
        var perfil=perfil(40,"MUJER","60","160",3);
        var ctx=contexto(perfil,List.of(),List.of(),validas);
        var ref=TrazabilidadJornada.carga(ctx,1,12,"INTERMEDIO",false).referencia();
        assertEquals(new BigDecimal("18"),ref.kg());
        assertEquals("POR_MANCUERNA",ref.convencion());
        assertEquals(List.of(40L,41L,80L,81L),ref.series());
        assertNull(TrazabilidadJornada.carga(ctx,1,12,"PRINCIPIANTE",false).referencia());
        assertNull(TrazabilidadJornada.carga(ctx,1,12,"INTERMEDIO",true).referencia());
        assertNull(TrazabilidadJornada.carga(ctx,2,12,"INTERMEDIO",false).referencia());
        for(var cambio : List.of(
                sesionCarga(1,4,"36","MANCUERNAS",null,"par fijo","TOTAL",12),
                sesionCarga(1,4,"18","MANCUERNAS",null,"par ajustable","POR_MANCUERNA",12),
                sesionCarga(1,4,"18","MANCUERNAS",null,"par fijo","POR_MANCUERNA",8))) {
            var mezcladas=new ArrayList<>(anteriores);
            mezcladas.addAll(cambio);
            assertNull(TrazabilidadJornada.carga(contexto(perfil,List.of(),List.of(),mezcladas),
                1,12,"INTERMEDIO",false).referencia());
        }
        var maquinas=new ArrayList<>(sesionCarga(1,8,"25","MAQUINA","prensa 01","asiento 4","TOTAL",12));
        maquinas.addAll(sesionCarga(1,4,"20","MAQUINA","prensa 02","asiento 4","TOTAL",12));
        assertNull(TrazabilidadJornada.carga(contexto(perfil,List.of(),List.of(),maquinas),1,12,"INTERMEDIO",false).referencia());
        maquinas.subList(2,4).clear();
        maquinas.addAll(sesionCarga(1,4,"20","MAQUINA","prensa 01","asiento 4","TOTAL",12));
        assertEquals(new BigDecimal("20"),TrazabilidadJornada.carga(
            contexto(perfil,List.of(),List.of(),maquinas),1,12,"INTERMEDIO",false).referencia().kg());
    }

    private List<PersonalizacionJornada.SeriePrevia> sesionCarga(long ejercicio,int dias,String kg,
            String equipo,String identificacion,String ajuste,String convencion,int reps) {
        return java.util.stream.LongStream.range(0,2).mapToObj(i->new PersonalizacionJornada.SeriePrevia(
            ejercicio,AHORA.toLocalDate().minusDays(dias),new BigDecimal(kg),reps,dias,dias*10L+i,
            new BigDecimal(kg),"KG",AHORA.minusDays(dias).toOffsetDateTime(),equipo,identificacion,ajuste,convencion)).toList();
    }

    @Test void pesoMedidoCambiaLaDecisionDeComparabilidadSinCrearKg() {
        var perfil=perfil(44,"HOMBRE","88","172",3);
        var base=corporales(10,"65.00","0","suelo",null,12);
        for(var cambio : List.of(
                new String[]{"65","0","suelo","","12","CORPORAL_HISTORIAL_COMPARABLE"},
                new String[]{"66","0","suelo","","12","CORPORAL_PESO_DISTINTO"},
                new String[]{"","0","suelo","","12","CORPORAL_PESO_INSUFICIENTE"},
                new String[]{"65","","suelo","","12","CORPORAL_ASISTENCIA_DESCONOCIDA"},
                new String[]{"65","2","suelo","","12","CORPORAL_ASISTENCIA_DISTINTA"},
                new String[]{"65","0","rodillas","","12","CORPORAL_CONFIG_DISTINTA"},
                new String[]{"65","0","suelo","5","12","CORPORAL_CARGA_EXTERNA"},
                new String[]{"65","0","suelo","","8","REPETICIONES_NO_COMPARABLES"})) {
            var series=new ArrayList<>(base);
            series.addAll(corporales(5,cambio[0],cambio[1],cambio[2],cambio[3].isEmpty()?null:cambio[3],Integer.parseInt(cambio[4])));
            var resultado=TrazabilidadJornada.carga(contexto(perfil,List.of(),List.of(),series),1,12,"INTERMEDIO",true);
            assertTrue(resultado.motivos().contains(cambio[5]),resultado.toString());
            String esperado = switch(cambio[5]) {
                case "CORPORAL_HISTORIAL_COMPARABLE" -> "EVIDENCIA_CORPORAL";
                case "CORPORAL_PESO_DISTINTO","CORPORAL_ASISTENCIA_DISTINTA","CORPORAL_CONFIG_DISTINTA" -> "CONTEXTO_CORPORAL_DISTINTO";
                default -> "ABSTENCION";
            };
            assertEquals(esperado,resultado.estado());
            assertEquals(2,resultado.diasEjecucion());
            assertNull(resultado.referencia());
        }
        var series=new ArrayList<>(corporales(50,"65","0","suelo",null,12));
        series.addAll(corporales(5,"65","0","suelo",null,12));
        var sinFecha=new PersonalizacionJornada.SeriePrevia(1,null,null,12,60,601,null,null,null,
                "CORPORAL",null,"suelo","CORPORAL",BigDecimal.ZERO,new BigDecimal("65"));
        series.add(sinFecha);
        var antigua=TrazabilidadJornada.carga(contexto(perfil,List.of(),List.of(),series),1,12,"INTERMEDIO",true);
        assertEquals("ABSTENCION",antigua.estado());
        assertTrue(antigua.motivos().contains("FECHA_NO_COMPARABLE"));
    }

    private List<PersonalizacionJornada.SeriePrevia> corporales(int dias,String peso,String asistencia,String variante,String externa,int reps) {
        return java.util.stream.LongStream.range(0,2).mapToObj(i->new PersonalizacionJornada.SeriePrevia(
                1,AHORA.toLocalDate().minusDays(dias),decimal(Objects.toString(externa,"")),reps,dias,dias*10L+i,
                decimal(Objects.toString(externa,"")),externa==null?null:"KG",AHORA.minusDays(dias).toOffsetDateTime(),
                "CORPORAL",null,variante,"CORPORAL",decimal(asistencia),decimal(peso))).toList();
    }

    private BigDecimal decimal(String value) { return value.isEmpty()?null:new BigDecimal(value); }

    private PersonalizacionJornada.SeriePrevia serie(long ejercicio, int dias, String kg, int reps) {
        return new PersonalizacionJornada.SeriePrevia(ejercicio,AHORA.toLocalDate().minusDays(dias),
            new BigDecimal(kg),reps,dias,dias*100L+reps,new BigDecimal(kg),"KG",AHORA.minusDays(dias).toOffsetDateTime());
    }
}
