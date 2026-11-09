package com.fittrack.backend.usuarios;

public record RefreshTokenRequest(String refreshToken) {
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void campoDesconocido(String nombre, Object valor) {
        throw new IllegalArgumentException("Campo no admitido en sesión.");
    }

    @Override
    public String toString() { return "RefreshTokenRequest[contenido protegido]"; }
}
