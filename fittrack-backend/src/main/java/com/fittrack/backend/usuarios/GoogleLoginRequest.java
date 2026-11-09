package com.fittrack.backend.usuarios;

import jakarta.validation.constraints.*;

public record GoogleLoginRequest(@NotBlank String idToken, @Size(max = 150) String dispositivo) {
    public GoogleLoginRequest { dispositivo = dispositivo == null ? null : dispositivo.trim(); }
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void campoDesconocido(String nombre, Object valor) {
        throw new IllegalArgumentException("Campo no admitido en login.");
    }
    @Override public String toString() { return "GoogleLoginRequest[contenido protegido]"; }
}
