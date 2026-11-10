package com.fittrack.backend.perfiles;

import jakarta.persistence.*;

@Entity @Table(name = "objetivos")
public class Objetivo {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_objetivo") Long id;
    @Column(nullable = false, unique = true, length = 100) String nombre;
    @Column(length = 250) String descripcion;
    @Column(nullable = false) boolean activo;
    protected Objetivo() {}
    ObjetivoResponse respuesta() { return new ObjetivoResponse(id, nombre); }
}
