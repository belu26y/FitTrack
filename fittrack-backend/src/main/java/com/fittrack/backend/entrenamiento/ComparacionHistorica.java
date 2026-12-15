package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

final class ComparacionHistorica {
    enum Metrica { CARGA, REPETICIONES, VOLUMEN, DURACION }

    record Punto(LocalDate fecha, int series, Integer repeticiones, BigDecimal carga,
                 BigDecimal volumen, Long duracion) {
        BigDecimal valor(Metrica metrica) {
            return switch (metrica) {
                case CARGA -> carga;
                case REPETICIONES -> repeticiones == null ? null : BigDecimal.valueOf(repeticiones);
                case VOLUMEN -> volumen;
                case DURACION -> duracion == null ? null : BigDecimal.valueOf(duracion);
            };
        }
    }

    record Registro(Punto punto, boolean uniforme, String modalidad, String configuracion,
                    String cargas, String repeticiones, String tiempos, boolean segmentos) {}
    record Medida(Metrica metrica, String estado, BigDecimal diferencia, BigDecimal porcentaje) {}

    static Map<String, Object> resumir(List<Registro> registros) {
        if (registros.isEmpty()) return Map.of("registros", 0, "medidas", List.of());
        var inicial = registros.getFirst();
        var actual = registros.getLast();
        var medidas = Arrays.stream(Metrica.values())
            .filter(m -> inicial.punto().valor(m) != null || actual.punto().valor(m) != null)
            .map(m -> medir(m, inicial, actual, registros.size() == 1)).toList();
        return Map.of("registros", registros.size(), "inicial", inicial.punto(),
            "actual", actual.punto(), "medidas", medidas);
    }

    private static Medida medir(Metrica metrica, Registro inicial, Registro actual, boolean unica) {
        var antes = inicial.punto().valor(metrica);
        var despues = actual.punto().valor(metrica);
        if (unica) return new Medida(metrica, "UNICA", null, null);
        if (antes == null || despues == null || !comparables(metrica, inicial, actual))
            return new Medida(metrica, "NO_COMPARABLE", null, null);
        var diferencia = despues.subtract(antes);
        var porcentaje = antes.signum() == 0 ? null
            : diferencia.movePointRight(2).divide(antes, 2, RoundingMode.HALF_UP);
        var estado = switch (diferencia.signum()) {
            case 1 -> "AUMENTO";
            case -1 -> "DISMINUCION";
            default -> "ESTABLE";
        };
        return new Medida(metrica, estado, diferencia, porcentaje);
    }

    private static boolean comparables(Metrica metrica, Registro a, Registro b) {
        if (!a.uniforme() || !b.uniforme() || a.segmentos() || b.segmentos()
                || a.punto().series() != b.punto().series()
                || !a.modalidad().equals(b.modalidad()) || !a.configuracion().equals(b.configuracion()))
            return false;
        return switch (metrica) {
            case CARGA, VOLUMEN -> a.repeticiones().equals(b.repeticiones()) && a.tiempos().equals(b.tiempos());
            case REPETICIONES -> a.cargas().equals(b.cargas()) && a.tiempos().equals(b.tiempos());
            case DURACION -> a.cargas().equals(b.cargas()) && a.repeticiones().equals(b.repeticiones());
        };
    }
}
