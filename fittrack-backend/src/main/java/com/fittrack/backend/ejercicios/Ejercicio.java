package com.fittrack.backend.ejercicios;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ejercicios")
public class Ejercicio {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_ejercicio")
    Long id;
    @Enumerated(EnumType.STRING) IconoEjercicio icono;
    String nombre;
    String descripcion;
    String instrucciones;
    @Enumerated(EnumType.STRING) @Column(name = "nivel_dificultad")
    EjercicioRequest.Dificultad dificultad;
    @Column(name = "id_creador_usuario") Long creador;
    @Column(name = "es_catalogo_sistema") boolean sistema;
    boolean activo = true;
    @Column(name = "fecha_creacion") Instant creado = Instant.now();
    @Column(name = "fecha_actualizacion") Instant actualizado = Instant.now();
    protected Ejercicio() {}
    Ejercicio(long usuario) { creador = usuario; }
    static Ejercicio deCatalogo() {
        var ejercicio = new Ejercicio();
        ejercicio.sistema = true;
        return ejercicio;
    }
    void actualizar(EjercicioRequest r) {
        nombre = r.nombre().strip(); descripcion = r.descripcion(); instrucciones = r.instrucciones();
        dificultad = r.dificultad(); icono = r.icono(); actualizado = Instant.now();
    }
}
