package com.fittrack.backend.entrenamiento;

import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class CatalogoRutinaIa {
    private static final Set<String> GRUPOS = Set.of("ABDOMINALES","ANTEBRAZOS","BICEPS","CUADRICEPS",
            "ESPALDA","GLUTEOS","HOMBROS","ISQUIOTIBIALES","PANTORRILLAS","PECHO","TRICEPS");
    private static final Set<String> EQUIPOS = Set.of("BANCO","BANCO_PREDICADOR","BANDA_ELASTICA","BARRA",
            "BARRA_DOMINADAS","BARRA_EZ","CAJON_PLATAFORMA","MANCUERNAS","MAQUINA","PARALELAS",
            "PESO_CORPORAL","PLATAFORMA_ELEVACION","POLEA");

    static String objetivo(String codigo) {
        return switch (codigo) {
            case "GANAR_MASA_MUSCULAR" -> "HIPERTROFIA";
            case "AUMENTAR_FUERZA" -> "FUERZA";
            default -> "";
        };
    }

    static String grupo(String codigo) {
        String valor = "CORE".equals(codigo) ? "ABDOMINALES" : codigo;
        if (!GRUPOS.contains(valor)) throw invalido("El grupo muscular no está disponible para la generación con IA.");
        return valor;
    }

    static String equipo(String codigo) {
        String valor = switch (codigo) {
            case "BANDAS" -> "BANDA_ELASTICA";
            case "CORPORAL" -> "PESO_CORPORAL";
            default -> codigo;
        };
        if (!EQUIPOS.contains(valor)) throw invalido("El equipamiento seleccionado no está disponible para la generación con IA.");
        return valor;
    }

    private static ResponseStatusException invalido(String mensaje) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, mensaje);
    }

    private CatalogoRutinaIa() {}
}
