package com.fittrack.backend.usuarios;

public record GoogleIdentityClaims(String subject, String email, boolean emailVerified, String hostedDomain) {}
