package com.fittrack.backend.perfiles;

import java.math.BigDecimal;
import java.time.*;
import jakarta.persistence.*;

@Entity @Table(name = "perfiles")
public class Perfil {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_perfil")
    Long id;
    @Column(name = "id_usuario", nullable = false, unique = true) Long idUsuario;
    @Column(nullable = false, length = 100) String nombre;
    @Column(length = 100) String apellidos;
    @Column(name = "nombre_usuario", length = 30) String nombreUsuario;
    @Column(name = "fecha_nacimiento", nullable = false) LocalDate fechaNacimiento;
    @Column(name = "estatura_cm", precision = 5, scale = 2) BigDecimal estaturaCm;
    @Column(name = "nivel_experiencia", length = 20) String nivelExperiencia;
    @Column(name = "disponibilidad_semanal") Short disponibilidadSemanal;
    @Column(length = 20) String genero;
    @Column(name = "perfil_completo", nullable = false) boolean perfilCompleto;
    @Column(name = "fecha_actualizacion", nullable = false) OffsetDateTime fechaActualizacion;
    protected Perfil() {}
    Perfil(Long usuario) { idUsuario = usuario; }
    void actualizar(PerfilRequest r) {
        nombre = r.nombre(); apellidos = r.apellidos(); nombreUsuario = r.nombreUsuario();
        fechaNacimiento = r.fechaNacimiento(); estaturaCm = r.estaturaCm();
        nivelExperiencia = r.nivelExperiencia(); genero = r.genero();
        disponibilidadSemanal = r.disponibilidadSemanal() == null ? null : r.disponibilidadSemanal().shortValue();
        fechaActualizacion = OffsetDateTime.now(ZoneOffset.UTC);
    }
    boolean completo(BigDecimal peso, java.util.List<ObjetivoResponse> objetivos) {
        return nombre != null && !nombre.isBlank() && apellidos != null && !apellidos.isBlank()
                && nombreUsuario != null && fechaNacimiento != null && estaturaCm != null
                && peso != null && nivelExperiencia != null && disponibilidadSemanal != null && !objetivos.isEmpty();
    }
}
