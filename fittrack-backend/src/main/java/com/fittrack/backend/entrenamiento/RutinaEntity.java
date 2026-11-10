package com.fittrack.backend.entrenamiento;

import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name="rutinas")
public class RutinaEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="id_rutina") Long id;
    @Column(name="id_usuario") long usuario;
    String nombre;
    String descripcion;
    boolean activa=true;
    @Column(name="fecha_actualizacion") Instant actualizado=Instant.now();
    protected RutinaEntity() {}
    RutinaEntity(long usuario) { this.usuario=usuario; }
    void update(EntrenamientoDto.Rutina r) { nombre=r.nombre().strip(); descripcion=r.descripcion(); actualizado=Instant.now(); }
}
