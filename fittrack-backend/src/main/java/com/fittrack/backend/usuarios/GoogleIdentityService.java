package com.fittrack.backend.usuarios;

public interface GoogleIdentityService {
    GoogleIdentityClaims verificar(String idToken);
}
