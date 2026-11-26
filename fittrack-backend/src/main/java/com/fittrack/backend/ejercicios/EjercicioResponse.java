package com.fittrack.backend.ejercicios;

import java.util.List;

public record EjercicioResponse(long id, String nombre, String descripcion, String instrucciones,
        String dificultad, String origen, boolean editable, List<Opcion> principales,
        List<Opcion> secundarios, List<Opcion> equipamientos, List<Recurso> multimedia, String icono, String iconoElegido,
        String otroEquipamiento) {
    public record Opcion(long id, String codigo, String nombre) {}
    public record Recurso(String tipo, String recursoUrl, String descripcion, int orden) {}
    public record Pagina(List<EjercicioResponse> contenido, long total, int pagina, int tamano) {}
    public record Metadata(List<Opcion> grupos, List<Opcion> equipamientos) {}
}
