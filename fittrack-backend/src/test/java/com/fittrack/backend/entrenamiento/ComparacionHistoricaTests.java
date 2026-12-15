package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.fittrack.backend.entrenamiento.ComparacionHistorica.Metrica.*;
import static org.junit.jupiter.api.Assertions.*;

class ComparacionHistoricaTests {
    private static ComparacionHistorica.Registro registro(int dia, int series, String kg, Integer reps, Integer segundos) {
        var carga = kg == null ? null : new BigDecimal(kg);
        var modalidad = (kg == null ? "sin carga" : "kg") + (segundos == null ? " reps" : " tiempo");
        return new ComparacionHistorica.Registro(new ComparacionHistorica.Punto(LocalDate.of(2026, 1, dia),
            series, reps, carga, null, segundos == null ? null : segundos.longValue()), true, modalidad, "equipo",
            String.valueOf(carga), String.valueOf(reps), String.valueOf(segundos), false);
    }

    private static ComparacionHistorica.Medida medida(ComparacionHistorica.Metrica metrica,
            ComparacionHistorica.Registro... registros) {
        return ((List<?>) ComparacionHistorica.resumir(List.of(registros)).get("medidas")).stream()
            .map(ComparacionHistorica.Medida.class::cast).filter(m -> m.metrica() == metrica).findFirst().orElseThrow();
    }

    @ParameterizedTest
    @CsvSource({"60,80,AUMENTO,20", "60,60,ESTABLE,0", "60,50,DISMINUCION,-10"})
    void comparaCargaSinUsarRecordIntermedio(String antes, String ahora, String estado, String delta) {
        var m = medida(CARGA, registro(1, 2, antes, 10, null), registro(2, 2, "100", 10, null),
            registro(3, 2, ahora, 10, null));
        assertEquals(estado, m.estado());
        assertEquals(new BigDecimal(delta), m.diferencia());
    }

    @Test void repeticionesRequierenLaMismaCargaYSeries() {
        var antes = registro(1, 2, "30.00", 10, null);
        assertEquals("AUMENTO", medida(REPETICIONES, antes, registro(2, 2, "30.00", 12, null)).estado());
        assertEquals("NO_COMPARABLE", medida(REPETICIONES, antes, registro(2, 3, "30.00", 12, null)).estado());
        assertEquals("NO_COMPARABLE", medida(REPETICIONES, antes, registro(2, 2, "31.00", 12, null)).estado());
    }

    @Test void admiteRepeticionesSinCargaYDuracion() {
        assertEquals("AUMENTO", medida(REPETICIONES, registro(1, 2, null, 10, null),
            registro(2, 2, null, 12, null)).estado());
        assertEquals(new BigDecimal("30"), medida(DURACION, registro(1, 2, null, null, 30),
            registro(2, 2, null, null, 60)).diferencia());
    }

    @Test void diferenciaConBaseCeroSinPorcentajeYUnaSesionSinEvolucion() {
        var antes = registro(1, 2, "0", 10, null);
        assertEquals("UNICA", medida(CARGA, antes).estado());
        var cambio = medida(CARGA, antes, registro(2, 2, "10", 10, null));
        assertEquals("AUMENTO", cambio.estado());
        assertNull(cambio.porcentaje());
        assertEquals(0, ComparacionHistorica.resumir(List.of()).get("registros"));
    }
}
