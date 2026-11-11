package com.fittrack.backend.entrenamiento;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class CatalogoRutinaIaTests {
    @Test void convierteCodigosDelPerfilSinInferirObjetivos() {
        assertEquals("HIPERTROFIA", CatalogoRutinaIa.objetivo("GANAR_MASA_MUSCULAR"));
        assertEquals("FUERZA", CatalogoRutinaIa.objetivo("AUMENTAR_FUERZA"));
        for (var codigo : List.of("PERDER_PESO","MEJORAR_CONDICION","MANTENER_ACTIVIDAD"))
            assertEquals("", CatalogoRutinaIa.objetivo(codigo));
    }

    @Test void convierteGruposSinUsarEtiquetasVisuales() {
        assertEquals("ABDOMINALES", CatalogoRutinaIa.grupo("CORE"));
        for (var codigo : List.of("GLUTEOS","PECHO","ESPALDA","BICEPS"))
            assertEquals(codigo, CatalogoRutinaIa.grupo(codigo));
        assertThrows(ResponseStatusException.class, () -> CatalogoRutinaIa.grupo("ABDUCTORES"));
    }

    @Test void conservaEquiposCompatiblesYRechazaLosDemas() {
        for (var codigo : List.of("BANCO_PREDICADOR","MANCUERNAS","BARRA","MAQUINA"))
            assertEquals(codigo, CatalogoRutinaIa.equipo(codigo));
        assertEquals("PESO_CORPORAL", CatalogoRutinaIa.equipo("CORPORAL"));
        assertEquals("BANDA_ELASTICA", CatalogoRutinaIa.equipo("BANDAS"));
        assertThrows(ResponseStatusException.class, () -> CatalogoRutinaIa.equipo("OTRO"));
    }
}
