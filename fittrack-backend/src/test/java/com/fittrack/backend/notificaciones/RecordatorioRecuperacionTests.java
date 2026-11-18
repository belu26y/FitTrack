package com.fittrack.backend.notificaciones;

import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RecordatorioRecuperacionTests {
    @Test void laZonaPersistidaDistingueMedianocheYCierresRetroactivos() {
        var fecha=LocalDate.parse("2026-06-03");
        var inicio=Instant.parse("2026-06-04T03:55:00Z");
        var cierre=Instant.parse("2026-06-04T04:10:00Z");
        assertTrue(RecordatorioRecuperacion.vigente(fecha,"America/La_Paz",inicio,cierre));
        assertFalse(RecordatorioRecuperacion.vigente(fecha,"Europe/Madrid",inicio,cierre));
        assertFalse(RecordatorioRecuperacion.vigente(fecha,"America/La_Paz",inicio,cierre.plus(Duration.ofDays(1))));
        assertFalse(RecordatorioRecuperacion.vigente(fecha,null,inicio,cierre));
    }
}
