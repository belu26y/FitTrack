package com.fittrack.backend.usuarios;

public record RegistroResponse(Long idUsuario, String correo, EstadoUsuario estado,
                               String rol, boolean correoVerificado) {}
