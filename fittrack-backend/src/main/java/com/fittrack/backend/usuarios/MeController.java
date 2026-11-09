package com.fittrack.backend.usuarios;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {
    @GetMapping("/api/v1/usuarios/me")
    public ResponseEntity<LoginResponse.UsuarioResumen> me(
            @AuthenticationPrincipal LoginResponse.UsuarioResumen usuario) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(usuario);
    }
}
