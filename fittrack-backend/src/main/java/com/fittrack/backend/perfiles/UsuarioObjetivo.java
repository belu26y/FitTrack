package com.fittrack.backend.perfiles;

import java.time.LocalDate;
import jakarta.persistence.*;

@Entity @Table(name = "usuarios_objetivos")
public class UsuarioObjetivo {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_usuario_objetivo") Long id;
    @Column(name = "id_usuario", nullable = false) Long idUsuario;
    @Column(name = "id_objetivo") Long idObjetivo;
    @Column(nullable = false) short prioridad = 1;
    @Column(nullable = false) boolean activo = true;
    @Column(name = "fecha_inicio", nullable = false) LocalDate fechaInicio;
    @Column(name = "fecha_fin") LocalDate fechaFin;
    protected UsuarioObjetivo() {}
    UsuarioObjetivo(Long usuario, Long objetivo) {
        idUsuario = usuario; idObjetivo = objetivo; fechaInicio = LocalDate.now();
    }
    void finalizar() { activo = false; fechaFin = LocalDate.now(); }
}
