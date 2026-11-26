package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static java.time.DayOfWeek.MONDAY;
import static java.time.temporal.TemporalAdjusters.previousOrSame;

final class ComparacionProgreso {
    record Periodo(LocalDate inicio, LocalDate fin) {}
    record Ventana(String tipo, Periodo anterior, Periodo reciente) {}

    static List<Ventana> ventanas(LocalDate hoy) {
        var lunes = hoy.with(previousOrSame(MONDAY));
        var mes = hoy.withDayOfMonth(1);
        var mesAnterior = mes.minusMonths(1);
        int diaComparable = Math.min(hoy.getDayOfMonth(), mesAnterior.lengthOfMonth());
        return List.of(
            new Ventana("semanaCerrada", new Periodo(lunes.minusWeeks(2), lunes.minusDays(8)),
                new Periodo(lunes.minusWeeks(1), lunes.minusDays(1))),
            new Ventana("semanaActual", new Periodo(lunes.minusWeeks(1), hoy.minusWeeks(1)), new Periodo(lunes, hoy)),
            new Ventana("mesCerrado", new Periodo(mes.minusMonths(2), mesAnterior.minusDays(1)),
                new Periodo(mesAnterior, mes.minusDays(1))),
            new Ventana("mesActual", new Periodo(mesAnterior, mesAnterior.withDayOfMonth(diaComparable)),
                new Periodo(mes, mes.withDayOfMonth(diaComparable))));
    }

    static Ventana meses(LocalDate fecha, LocalDate hoy) {
        var mes = fecha.withDayOfMonth(1);
        var anterior = mes.minusMonths(1);
        boolean abierto = mes.equals(hoy.withDayOfMonth(1)) && hoy.getDayOfMonth() < hoy.lengthOfMonth();
        int dia = Math.min(hoy.getDayOfMonth(), anterior.lengthOfMonth());
        return new Ventana("mes", new Periodo(anterior, anterior.withDayOfMonth(abierto ? dia : anterior.lengthOfMonth())),
            new Periodo(mes, mes.withDayOfMonth(abierto ? dia : mes.lengthOfMonth())));
    }

    static String estado(double anterior, double reciente, int diasAnteriores, int diasRecientes,
                         LocalDate primera, LocalDate ultima) {
        long amplitud = ChronoUnit.DAYS.between(primera, ultima);
        // A weekly comparison can support change, while a plateau needs the longer historical span.
        if (diasAnteriores < 2 || diasRecientes < 2) return "DATOS_INSUFICIENTES";
        var base = BigDecimal.valueOf(anterior);
        var actual = BigDecimal.valueOf(reciente);
        if (actual.compareTo(base.multiply(new BigDecimal("1.05"))) >= 0) return "PROGRESO";
        if (actual.compareTo(base.multiply(new BigDecimal("0.95"))) > 0)
            return diasAnteriores + diasRecientes >= 8 && amplitud >= 42 ? "POSIBLE_ESTANCAMIENTO" : "ESTABILIDAD";
        return "DESCENSO";
    }

    static void conciliarSeñales(List<Map<String,Object>> señales) {
        var conCambio = señales.stream()
            .filter(s -> Set.of("PROGRESO", "DESCENSO").contains(s.get("estado")))
            .map(s -> s.get("id")).collect(java.util.stream.Collectors.toSet());
        señales.stream().filter(s -> conCambio.contains(s.get("id"))
            && "POSIBLE_ESTANCAMIENTO".equals(s.get("estado")))
            .forEach(s -> s.put("estado", "ESTABILIDAD"));
    }
}
