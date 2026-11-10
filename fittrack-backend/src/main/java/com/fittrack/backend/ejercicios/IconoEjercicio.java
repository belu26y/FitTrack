package com.fittrack.backend.ejercicios;

import java.util.List;

public enum IconoEjercicio {
    PECHO, ESPALDA, HOMBROS, BICEPS, TRICEPS, PIERNAS, CUADRICEPS,
    ISQUIOTIBIALES, GLUTEOS, PANTORRILLAS, CORE, CORPORAL, MANCUERNAS, BARRA, POLEA, MAQUINA, GENERAL;
    public static String resolver(String elegido,List<String> musculos,List<String> equipos) {
        if(elegido!=null) return elegido;
        for(String codigo:musculos) {
            if(codigo==null) continue;
            if(codigo.equals("ANTEBRAZOS")) return BICEPS.name();
            if(codigo.equals("ADUCTORES") || codigo.equals("ABDUCTORES")) return PIERNAS.name();
            try { return valueOf(codigo).name(); } catch(IllegalArgumentException ignored) { /* Custom codes use equipment fallback. */ }
        }
        for(String codigo:equipos) {
            if(codigo==null) continue;
            if(codigo.equals("CORPORAL")) return CORPORAL.name();
            if(codigo.equals("SMITH")) return MAQUINA.name();
            if(List.of("MANCUERNAS","BARRA","POLEA","MAQUINA").contains(codigo)) return codigo;
        }
        return GENERAL.name();
    }
}
