package com.fittrack.backend.entrenamiento;

import jakarta.persistence.*;

@Entity @Table(name="sesiones_entrenamiento")
public class SesionEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="id_sesion") Long id;
    @Column(name="id_usuario") long usuario;
    String estado;
    protected SesionEntity() {}
}
