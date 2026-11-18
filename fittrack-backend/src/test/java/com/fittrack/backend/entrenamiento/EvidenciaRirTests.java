package com.fittrack.backend.entrenamiento;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;
class EvidenciaRirTests {
    final DosificacionJornadaTests fixture=new DosificacionJornadaTests();
    List<SeriePrevia> datos(Integer rir,boolean soloUna) {
        var base=fixture.historia(false,10);var result=new ArrayList<SeriePrevia>();
        for(var x:base)result.add(new SeriePrevia(x.ejercicio(),x.fecha(),x.kg(),x.reps(),x.sesion(),x.serie(),x.cargaOriginal(),x.unidad(),x.fin(),x.equipo(),x.identificacion(),x.configuracion(),x.convencion(),x.asistenciaKg(),x.pesoCorporalKg(),soloUna && !result.isEmpty()?null:rir));
        return result;
    }
    DosificacionJornada.Dosis dosis(Integer rir,boolean unica) { return fixture.dose(fixture.ctx(datos(rir,unica),false),"PUEDO",false); }
    @Test void ceroNoEsAusenciaYUnaRespuestaNoPermiteOrientacion() {
        assertEquals("SIN_RIR",dosis(null,false).rir().estado());assertNull(dosis(null,false).rir().minimo());
        var unica=dosis(0,true).rir();assertEquals("INSUFICIENTE",unica.estado());assertEquals(1,unica.respuestas());assertNull(unica.minimo());
        var cero=dosis(0,false).rir();assertEquals("REFERENCIA_REPETIDA",cero.estado());assertEquals(0,cero.minimo());assertEquals(0,cero.maximo());assertEquals(3,cero.dias());assertEquals(9,cero.respuestas());
    }
    @Test void rirSoloCambiaContextoNoNumerosNiCargas() {
        var sin=dosis(null,false);var cero=dosis(0,false);var cuatro=dosis(4,false);
        assertEquals(4,cuatro.rir().minimo());assertNotEquals(cero.rir(),cuatro.rir());
        for(var d:List.of(cero,cuatro)){assertEquals(sin.series(),d.series());assertEquals(sin.repsMin(),d.repsMin());assertEquals(sin.repsMax(),d.repsMax());assertEquals(sin.descanso(),d.descanso());assertEquals(sin.segundos(),d.segundos());}
        assertEquals("RIR_AUTODECLARADO_REPETIDO",cero.esfuerzo());
    }
    @Test void noSustituyeHistorialComparableNiAdmiteValoresInvalidos() {
        var c=fixture.ctx(datos(0,false),false);
        var no=new DosificacionJornada.Historial("CONFIGURACION_DISTINTA",0,0,0,List.of());
        assertEquals("NO_COMPARABLE",EvidenciaRir.evaluar(c,1,no,"INTERMEDIO").estado());
        assertEquals("SIN_RIR",EvidenciaRir.evaluar(c,2,no,"INTERMEDIO").estado());
        assertEquals("INSUFICIENTE",dosis(11,false).rir().estado());
    }
}
