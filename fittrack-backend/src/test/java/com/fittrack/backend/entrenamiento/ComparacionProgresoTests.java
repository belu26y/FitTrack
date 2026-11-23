package com.fittrack.backend.entrenamiento;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ComparacionProgresoTests {
    @Test void periodosLocalesIncluyenBisiestoYLimiteDeAnio() {
        var enero = ComparacionProgreso.ventanas(LocalDate.parse("2025-01-01"));
        assertEquals(LocalDate.parse("2024-12-29"), enero.get(0).reciente().fin());
        assertEquals(LocalDate.parse("2024-12-25"), enero.get(1).anterior().fin());
        assertEquals(LocalDate.parse("2024-12-31"), enero.get(2).reciente().fin());
        var marzo = ComparacionProgreso.ventanas(LocalDate.parse("2024-03-31"));
        assertEquals(LocalDate.parse("2024-02-29"), marzo.get(3).anterior().fin());
        assertEquals(LocalDate.parse("2024-03-29"), marzo.get(3).reciente().fin());
        assertEquals(LocalDate.parse("2025-02-28"), ComparacionProgreso.ventanas(
            LocalDate.parse("2025-03-31")).get(3).anterior().fin());
    }

    @Test void diferenciaEvidenciaInsuficienteDeMesetaSostenida() {
        var inicio = LocalDate.parse("2024-01-01");
        assertEquals("DATOS_INSUFICIENTES", ComparacionProgreso.estado(10, 12, 1, 3, inicio, inicio.plusDays(42)));
        assertEquals("PROGRESO", ComparacionProgreso.estado(10, 10.5, 2, 2, inicio, inicio.plusDays(8)));
        assertEquals("ESTABILIDAD", ComparacionProgreso.estado(10, 10, 4, 4, inicio, inicio.plusDays(41)));
        assertEquals("POSIBLE_ESTANCAMIENTO", ComparacionProgreso.estado(10, 10, 4, 4, inicio, inicio.plusDays(42)));
        assertEquals("PROGRESO", ComparacionProgreso.estado(100, 105, 2, 2, inicio, inicio.plusDays(9)));
        assertEquals("DESCENSO", ComparacionProgreso.estado(100, 95, 2, 2, inicio, inicio.plusDays(9)));
        assertEquals("DESCENSO", ComparacionProgreso.estado(10, 9, 4, 4, inicio, inicio.plusDays(42)));
    }

    @Test void cambioEnOtraSeñalDescartaEstancamientoSoloDelMismoEjercicio() {
        for (var cambio : java.util.List.of("PROGRESO", "DESCENSO")) {
            var plana = new java.util.HashMap<String,Object>(java.util.Map.of("id",1L,"estado","POSIBLE_ESTANCAMIENTO"));
            var otra = java.util.Map.<String,Object>of("id",2L,"estado","POSIBLE_ESTANCAMIENTO");
            var variable = java.util.Map.<String,Object>of("id",1L,"estado",cambio);
            ComparacionProgreso.conciliarSeñales(java.util.List.of(plana,otra,variable));
            assertEquals("ESTABILIDAD",plana.get("estado"));
            assertEquals("POSIBLE_ESTANCAMIENTO",otra.get("estado"));
            assertEquals(cambio,variable.get("estado"));
        }
    }
}
