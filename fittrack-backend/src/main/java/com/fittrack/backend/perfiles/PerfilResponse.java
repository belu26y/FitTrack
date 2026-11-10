package com.fittrack.backend.perfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import com.fittrack.backend.usuarios.LoginResponse;

public record PerfilResponse(LoginResponse.UsuarioResumen identidad, String nombre, String apellidos,
        String nombreUsuario, LocalDate fechaNacimiento, Integer edad, BigDecimal estaturaCm,
        BigDecimal pesoKg, String nivelExperiencia, Integer disponibilidadSemanal,
        List<ObjetivoResponse> objetivos, String genero, boolean perfilCompleto) {}
