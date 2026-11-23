package com.fittrack.backend.entrenamiento;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.fittrack.backend.perfiles.PerfilResponse;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;
import static org.junit.jupiter.api.Assertions.*;
class DosificacionJornadaTests {
    static final ZonedDateTime NOW=ZonedDateTime.parse("2026-11-18T10:00:00-04:00[America/La_Paz]");
    PerfilResponse perfil(int edad,String genero,String peso,String talla,String experiencia) {
        return new PerfilResponse(null,null,null,null,null,edad,new BigDecimal(talla),new BigDecimal(peso),experiencia,3,List.of(),genero,false);
    }
    Contexto ctx(List<SeriePrevia> h,boolean gradual) {
        return new Contexto(NOW,perfil(25,"MUJER","70","165","INTERMEDIO"),List.of(),List.of(),h,Map.of("PECHO",1L),false,gradual,false,NOW.toOffsetDateTime());
    }
    List<SeriePrevia> historia(boolean corporal,int reps) {
        var h=new ArrayList<SeriePrevia>();
        for(int d:List.of(8,10,12)) for(int i=1;i<=3;i++)h.add(new SeriePrevia(1,NOW.minusDays(d).toLocalDate(),corporal?null:new BigDecimal("25"),reps,
            d,d*10+i,corporal?null:new BigDecimal("25"),corporal?null:"KG",NOW.minusDays(d).toOffsetDateTime(),
            corporal?"CORPORAL":"BARRA",null,"QA",corporal?"CORPORAL":"TOTAL",corporal?BigDecimal.ZERO:null,corporal?new BigDecimal("70"):null));
        return h;
    }
    DosificacionJornada.Resultado run(Contexto c,String declaracion,boolean corporal,int minutos,int n) {
        var ejercicios=new ArrayList<Map<String,Object>>();var catalogo=new HashMap<Long,Map<String,Object>>();
        for(long id=1;id<=n;id++) {
            ejercicios.add(Map.of("idEjercicio",id,"series",3,"repsMin",8,"repsMax",12,"descanso",90));
            catalogo.put(id,Map.of("principales",new String[]{"PECHO"},"secundarios",new String[]{},"corporal",corporal));
        }
        return DosificacionJornada.aplicar(c,Set.of("HIPERTROFIA"),"INTERMEDIO",minutos,ejercicios,catalogo,
            Map.of("declaraciones",List.of(Map.of("ejercicio",1L,"estado","DECLARADO_NO_CERTIFICADO","experiencia",declaracion))));
    }
    DosificacionJornada.Dosis dose(Contexto c,String d,boolean corporal) { return run(c,d,corporal,45,1).detalle().get(1L); }
    @Test void historialConsistenteModificaSeriesYRepeticiones() {
        var nueva=dose(ctx(List.of(),false),"PUEDO",false);var entrenada=dose(ctx(historia(false,10),false),"PUEDO",false);
        assertEquals(2,nueva.series());assertEquals(3,entrenada.series());assertEquals(10,entrenada.repsMax());assertEquals(12,nueva.repsMax());
        assertEquals("CONSISTENTE",entrenada.historial().estado());assertEquals(9,entrenada.historial().registros().size());
    }
    @Test void capacidadNoProbadaReduceVolumenSinCertificarPuedo() {
        var no=dose(ctx(List.of(),false),"NO_PROBADO",false);var si=dose(ctx(List.of(),false),"PUEDO",false);
        assertEquals(1,no.series());assertEquals(8,no.repsMax());assertTrue(si.repsMax()>no.repsMax());
    }
    @Test void experienciaRegistradaMenorConservaDescansoYReduceSeries() {
        var c=ctx(historia(false,10),false);
        var menor=new Contexto(NOW,perfil(25,"MUJER","70","165","PRINCIPIANTE"),c.exposiciones(),c.plan(),c.cargas(),c.grupos(),false,false,false);
        assertEquals(2,dose(menor,"PUEDO",false).series());assertEquals(120,dose(menor,"PUEDO",false).descanso());assertEquals(3,dose(c,"PUEDO",false).series());
    }
    @Test void gradualModificaCuandoHayVolumenRespaldado() {
        assertEquals(3,dose(ctx(historia(false,10),false),"PUEDO",false).series());assertEquals(2,dose(ctx(historia(false,10),true),"PUEDO",false).series());
    }
    @Test void descansoEnElPlanNoReduceLaDosisDeLaPropuesta() {
        var normal = ctx(historia(false,10),false);
        var descanso = new Contexto(normal.ahora(),normal.perfil(),normal.exposiciones(),normal.plan(),
                normal.cargas(),normal.grupos(),true,false,false);
        assertEquals(dose(normal,"PUEDO",false),dose(descanso,"PUEDO",false));
    }
    @Test void exposicionPrincipalYSecundariaModificaDosificacion() {
        var c=ctx(historia(false,10),false);
        for(boolean principal:List.of(true,false)) {
            var exp=new Exposicion(1,principal,NOW.minusHours(12).toLocalDate(),NOW.minusHours(12).toOffsetDateTime(),8);
            var reciente=new Contexto(NOW,c.perfil(),List.of(exp),List.of(),c.cargas(),c.grupos(),false,false,false);
            assertEquals(2,dose(reciente,"PUEDO",false).series());assertTrue(dose(reciente,"PUEDO",false).descanso()>=120);
        }
    }
    @Test void cambiosDeConfiguracionNoSeConviertenEnProgresion() {
        var h=new ArrayList<>(historia(false,10));var s=h.removeLast();
        h.add(new SeriePrevia(s.ejercicio(),s.fecha(),s.kg(),s.reps(),s.sesion(),s.serie(),s.cargaOriginal(),s.unidad(),s.fin(),s.equipo(),null,"OTRA","TOTAL"));
        assertEquals("CONFIGURACION_DISTINTA",dose(ctx(h,false),"PUEDO",false).historial().estado());assertEquals(2,dose(ctx(h,false),"PUEDO",false).series());
    }
    @Test void historialInsuficienteYContradictorioSeDistinguen() {
        assertEquals("INSUFICIENTE",dose(ctx(historia(false,10).subList(0,3),false),"PUEDO",false).historial().estado());
        var h=new ArrayList<>(historia(false,10));var s=h.removeLast();
        h.add(new SeriePrevia(1,s.fecha(),s.kg(),3,s.sesion(),s.serie(),s.cargaOriginal(),s.unidad(),s.fin(),s.equipo(),null,"QA","TOTAL"));
        assertEquals("CONTRADICTORIO",dose(ctx(h,false),"PUEDO",false).historial().estado());
    }
    @Test void ejecucionCorporalModificaSeriesConEvidencia() {
        assertEquals(3,dose(ctx(historia(true,10),false),"PUEDO",true).series());assertEquals(2,dose(ctx(List.of(),false),"PUEDO",true).series());
    }
    @Test void pesoFechadoDistintoImpideTrasladarDesempenoSinBorrarEjecucion() {
        var c=ctx(historia(true,10),false);
        var peso=new Contexto(NOW,perfil(25,"MUJER","80","165","INTERMEDIO"),List.of(),List.of(),c.cargas(),c.grupos(),false,false,false,NOW.toOffsetDateTime());
        var d=dose(peso,"PUEDO",true);assertEquals("PESO_ACTUAL_DISTINTO",d.historial().estado());assertEquals(2,d.series());assertEquals(9,d.historial().registros().size());
        var sinFecha=new Contexto(NOW,peso.perfil(),List.of(),List.of(),c.cargas(),c.grupos(),false,false,false);
        assertEquals(2,dose(sinFecha,"PUEDO",true).series());
        assertEquals("PESO_ACTUAL_NO_VERIFICABLE",dose(sinFecha,"PUEDO",true).historial().estado());
    }
    @Test void edadEstaturaGeneroYPesoSinEvidenciaNoFuerzanDiferencias() {
        var c=ctx(historia(false,10),false);var base=dose(c,"PUEDO",false);
        for(var p:List.of(perfil(70,"MUJER","70","165","INTERMEDIO"),perfil(25,"HOMBRE","70","165","INTERMEDIO"),perfil(25,"MUJER","90","165","INTERMEDIO"),perfil(25,"MUJER","70","190","INTERMEDIO")))
            assertEquals(base,dose(new Contexto(NOW,p,List.of(),List.of(),c.cargas(),c.grupos(),false,false,false),"PUEDO",false));
    }
    @Test void cuatroPerfilesConMismoContextoNoCambianEjerciciosPorDatosFisicos() {
        var c=ctx(historia(false,10),false);
        var base=run(c,"PUEDO",false,45,3);
        var perfiles=Map.of("Juan",perfil(18,"HOMBRE","75","162","INTERMEDIO"),
            "Karen",perfil(24,"MUJER","60","154","INTERMEDIO"),
            "Lucía",perfil(49,"MUJER","60","154","INTERMEDIO"),
            "Roberto",perfil(51,"HOMBRE","75","162","INTERMEDIO"));
        perfiles.forEach((nombre,p)->assertEquals(base,run(new Contexto(NOW,p,List.of(),List.of(),
            c.cargas(),c.grupos(),false,false,false),"PUEDO",false,45,3),nombre));
    }

    @Test void historialDeAutocargaNoMezclaNivelesDeAsistencia() {
        var historial=historia(true,10).stream().map(s->new SeriePrevia(s.ejercicio(),s.fecha(),s.kg(),s.reps(),
            s.sesion(),s.serie(),s.cargaOriginal(),s.unidad(),s.fin(),s.equipo(),s.identificacion(),s.configuracion(),
            s.convencion(),s.sesion()==12?new BigDecimal("5"):s.asistenciaKg(),s.pesoCorporalKg())).toList();
        var resultado=dose(ctx(historial,false),"PUEDO",true);
        assertEquals("CONSISTENTE",resultado.historial().estado());
        assertEquals(3,resultado.series());
        assertEquals(6,resultado.historial().registros().size());
        var alternado=historial.stream().map(s->new SeriePrevia(s.ejercicio(),s.fecha(),s.kg(),s.reps(),
            s.sesion(),s.serie(),s.cargaOriginal(),s.unidad(),s.fin(),s.equipo(),s.identificacion(),s.configuracion(),
            s.convencion(),s.sesion()==10?new BigDecimal("5"):BigDecimal.ZERO,s.pesoCorporalKg())).toList();
        assertEquals("CONFIGURACION_DISTINTA",dose(ctx(alternado,false),"PUEDO",true).historial().estado());
        var asistido=historial.stream().map(s->new SeriePrevia(s.ejercicio(),s.fecha(),s.kg(),s.reps(),
            s.sesion(),s.serie(),s.cargaOriginal(),s.unidad(),s.fin(),s.equipo(),s.identificacion(),s.configuracion(),
            s.convencion(),new BigDecimal("5"),s.pesoCorporalKg())).toList();
        var sinAjuste=dose(ctx(asistido,false),"PUEDO",true);
        assertEquals("ASISTENCIA_ACTUAL_NO_VERIFICADA",sinAjuste.historial().estado());
        assertEquals(2,sinAjuste.series());
    }

    @Test void autocargaUsaLaCohorteRecienteConElMismoPesoMedido() {
        var h=historia(true,10).stream().map(s->new SeriePrevia(s.ejercicio(),s.fecha(),s.kg(),s.reps(),
            s.sesion(),s.serie(),s.cargaOriginal(),s.unidad(),s.fin(),s.equipo(),s.identificacion(),s.configuracion(),
            s.convencion(),s.asistenciaKg(),s.sesion()==12?new BigDecimal("75"):s.pesoCorporalKg())).toList();
        var resultado=dose(ctx(h,false),"PUEDO",true);
        assertEquals("CONSISTENTE",resultado.historial().estado());
        assertEquals(3,resultado.series());
        assertEquals(6,resultado.historial().registros().size());
    }

    @Test void cuatroPerfilesCambianPorExperienciaPreferenciaYRegistros() {
        var grupos=Map.of("PECHO",1L);
        var juan=new Contexto(NOW,perfil(18,"HOMBRE","75","162","PRINCIPIANTE"),List.of(),List.of(),
            List.of(),grupos,false,false,false);
        var karen=new Contexto(NOW,perfil(24,"MUJER","60","154","INTERMEDIO"),List.of(),List.of(),
            historia(false,10),grupos,false,false,false);
        var lucia=new Contexto(NOW,perfil(49,"MUJER","60","154","INTERMEDIO"),List.of(),List.of(),
            historia(false,10),grupos,false,true,true);
        var roberto=new Contexto(NOW,perfil(51,"HOMBRE","75","162","INTERMEDIO"),List.of(),List.of(),
            List.of(),grupos,false,false,false);
        var inicio=dose(juan,"PUEDO",false);
        var comparable=dose(karen,"PUEDO",false);
        var gradual=dose(lucia,"PUEDO",false);
        var noProbado=dose(roberto,"NO_PROBADO",false);
        assertEquals(3,comparable.series());
        assertEquals(2,gradual.series());
        assertEquals(120,inicio.descanso());
        assertEquals(1,noProbado.series());
        assertEquals(4,Set.of(inicio,comparable,gradual,noProbado).size());
        assertEquals(comparable,dose(karen,"PUEDO",false));
    }
    @Test void perfilIncompletoNoInventaCapacidad() {
        var c=ctx(List.of(),false);var p=new PerfilResponse(null,null,null,null,null,null,null,null,null,null,List.of(),null,false);
        assertEquals(2,dose(new Contexto(NOW,p,List.of(),List.of(),List.of(),c.grupos(),false,false,false),"PUEDO",false).series());
    }
    @Test void minutosNuncaSeExcedenNiSeRellenanYNingunDescansoSeAcorta() {
        for(int minutos:List.of(20,30,45,90,180)) {
            var r=run(ctx(historia(false,10),false),"PUEDO",false,minutos,10);
            assertTrue(r.segundos()<=minutos*60);assertEquals(300+r.detalle().values().stream().mapToInt(DosificacionJornada.Dosis::segundos).sum(),r.segundos());
            for(var d:r.detalle().values()){assertTrue(d.series()>=1 && d.series()<=3);assertTrue(d.repsMin()>0 && d.repsMax()>=d.repsMin() && d.repsMax()<=20);assertTrue(d.descanso()>=90 && d.descanso()<=180);}
        }
        assertTrue(run(ctx(List.of(),false),"PUEDO",false,180,1).segundos()<180*60);
    }
    @Test void equipoNoEsMultiplicadorDeFuerza() {
        var c=ctx(List.of(),false);var limitado=new Contexto(NOW,c.perfil(),List.of(),List.of(),List.of(),c.grupos(),false,false,true);
        var d=dose(limitado,"PUEDO",false);assertTrue(d.seleccion().contains("EQUIPO_DISPONIBLE"));assertEquals(dose(c,"PUEDO",false).series(),d.series());
    }
    @Test void equipoActualDeclaradoDistintoImpideTrasladarHistorial() {
        var c=ctx(historia(false,10),false);
        var r=DosificacionJornada.aplicar(c,Set.of("HIPERTROFIA"),"INTERMEDIO",45,
            List.of(Map.of("idEjercicio",1L,"series",3,"repsMin",8,"repsMax",12,"descanso",90)),
            Map.of(1L,Map.of("principales",new String[]{"PECHO"},"secundarios",new String[]{},"corporal",false)),
            Map.of("declaraciones",List.of(Map.of("ejercicio",1L,"estado","DECLARADO_NO_CERTIFICADO","experiencia","PUEDO",
                "equipo","MAQUINA","identificacion","OTRA"))));
        assertEquals("CONFIGURACION_ACTUAL_DISTINTA",r.detalle().get(1L).historial().estado());assertEquals(2,r.detalle().get(1L).series());
    }
}
