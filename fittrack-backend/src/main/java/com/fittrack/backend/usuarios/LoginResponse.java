package com.fittrack.backend.usuarios;

public record LoginResponse(String accessToken, String refreshToken, String tipoToken,
                            long accessExpiresInSeconds, UsuarioResumen usuario) {
    public record UsuarioResumen(Long idUsuario, String correo, String rol) {}

    @Override
    public String toString() { return "LoginResponse[contenido protegido]"; }
}
