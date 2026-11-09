package com.fittrack.backend.usuarios;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
    public static final long ACCESS_SECONDS = 900;
    private final JwtEncoder encoder;
    private final SecureRandom random = new SecureRandom();

    public TokenService(@Value("${fittrack.auth.jwt-secret}") String secret) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (secret.isBlank() || key.length < 32) {
            throw new IllegalArgumentException("FITTRACK_JWT_SECRET debe contener al menos 32 bytes UTF-8.");
        }
        encoder = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
                .algorithm(MacAlgorithm.HS256).build();
    }

    public String accessToken(Usuario usuario, Instant ahora) {
        var claims = JwtClaimsSet.builder().subject(usuario.getIdUsuario().toString())
                .claim("correo", usuario.getCorreo()).claim("rol", usuario.getRol().getNombre())
                .issuedAt(ahora).expiresAt(ahora.plusSeconds(ACCESS_SECONDS))
                .id(UUID.randomUUID().toString()).build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims)).getTokenValue();
    }

    public String refreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashRefresh(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 no disponible.", error);
        }
    }
}
