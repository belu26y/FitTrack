package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.fittrack.backend.perfiles.PerfilResponse;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;
import static org.junit.jupiter.api.Assertions.*;

class ContextoFisicoJornadaTests {
    final DosificacionJornadaTests f=new DosificacionJornadaTests();
    static final ZonedDateTime NOW=DosificacionJornadaTests.NOW;
    Contexto contexto(String birth,String weight,String height,String gender,OffsetDateTime measured) {
        var p=new PerfilResponse(null,null,null,null,birth==null?null:LocalDate.parse(birth),999,
            height==null?null:new BigDecimal(height),weight==null?null:new BigDecimal(weight),"INTERMEDIO",3,List.of(),gender,false);
        return new Contexto(NOW,p,List.of(),List.of(),f.historia(true,10),Map.of("PECHO",1L),false,false,false,measured);
    }
    ContextoFisicoJornada.Evaluacion evaluate(Contexto c){return ContextoFisicoJornada.evaluar(c,Map.of(),"INTERMEDIO");}
    @SuppressWarnings("unchecked") Map<String,Object> attribute(Map<String,Object> r,String name){return (Map<String,Object>)((Map<String,Object>)r.get("atributos")).get(name);}
    @Test void edadSeRecalculaEnFechaLocalSinConfiarEnEdadDerivadaAnterior() {
        var e=evaluate(contexto("2000-11-19","70","165","MUJER",NOW.toOffsetDateTime()));
        assertEquals(25,e.contexto().perfil().edad());assertEquals("ANTES_SELECCION_Y_DOSIFICACION",e.respuesta(null).get("fase"));
        var cumpleHoy=NOW.toLocalDate().minusYears(26);
        assertEquals(26,evaluate(contexto(cumpleHoy.toString(),"70","165","MUJER",NOW.toOffsetDateTime())).contexto().perfil().edad());
        assertEquals(25,evaluate(contexto(cumpleHoy.plusDays(1).toString(),"70","165","MUJER",NOW.toOffsetDateTime())).contexto().perfil().edad());
    }
    @Test void datosInvalidosSeOmitenEnMemoriaSinBloquearLaGeneracionNiInventarValores(){
        var original=contexto("2027-01-01","900","400","DESCONOCIDO",NOW.plusDays(1).toOffsetDateTime());var e=evaluate(original);
        assertNull(e.contexto().perfil().edad());assertNull(e.contexto().perfil().pesoKg());assertNull(e.contexto().perfil().estaturaCm());assertNull(e.contexto().perfil().genero());
        for(String n:List.of("edad","peso","estatura","genero"))assertEquals("INVALIDO",attribute(e.respuesta(null),n).get("estado"));
        assertEquals(new BigDecimal("900"),original.perfil().pesoKg(),"Stored source is never rewritten");
    }
    @Test void pesoSinFechaAntiguoFuturoOAusenteNoTrasladaLaDosisCorporal(){
        var fresh=evaluate(contexto("1995-01-01","70","165","MUJER",NOW.toOffsetDateTime()));
        var withReference=f.run(fresh.contexto(),"PUEDO",true,45,1);
        assertEquals(3,withReference.detalle().get(1L).series());
        assertEquals("PESO_CORPORAL_COMPATIBLE",attribute(fresh.respuesta(withReference),"peso").get("regla"));
        for(var c:List.of(contexto("1995-01-01","70","165","MUJER",null),contexto("1995-01-01","70","165","MUJER",NOW.minusDays(43).toOffsetDateTime()),contexto("1995-01-01","70","165","MUJER",NOW.plusSeconds(1).toOffsetDateTime()),contexto("1995-01-01",null,"165","MUJER",NOW.toOffsetDateTime()))){
            var e=evaluate(c);var r=f.run(e.contexto(),"PUEDO",true,45,1);var d=r.detalle().get(1L);
            assertEquals(2,d.series());assertEquals("PESO_ACTUAL_NO_VERIFICABLE",d.historial().estado());assertEquals(9,d.historial().registros().size());
            assertEquals(true,attribute(e.respuesta(r),"peso").get("decisionModificada"));
        }
    }
    @Test void edadEstaturaGeneroNoSustituyenLaCapacidadNiLaExperiencia(){
        var c=contexto("1995-01-01","70","165","MUJER",NOW.toOffsetDateTime());var base=f.dose(evaluate(c).contexto(),"PUEDO",true);
        for(var changed:List.of(contexto("1960-01-01","70","165","MUJER",NOW.toOffsetDateTime()),contexto("1995-01-01","70","190","MUJER",NOW.toOffsetDateTime()),contexto("1995-01-01","70","165","HOMBRE",NOW.toOffsetDateTime()))){
            var e=evaluate(changed);assertEquals(base,f.dose(e.contexto(),"PUEDO",true));
            for(String n:List.of("edad","estatura","genero"))assertEquals(false,attribute(e.respuesta(null),n).get("decisionModificada"));
        }
    }
    @Test void laRespuestaPropiaIncluyeValoresPeroLaTrazaNoLosDuplica(){
        var e=evaluate(contexto("1995-01-01","70","165","MUJER",NOW.toOffsetDateTime()));
        for(String n:List.of("edad","peso","estatura","genero")){assertTrue(attribute(e.respuesta(null),n).containsKey("valor"));assertFalse(attribute(e.traza(null),n).containsKey("valor"));}
    }
}
