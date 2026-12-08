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
    private final NimbusJwtDecoder decoder;
    private final SecureRandom random = new SecureRandom();

    public TokenService(@Value("${fittrack.auth.jwt-secret}") String secret) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (secret.isBlank() || key.length < 32) {
            throw new IllegalArgumentException("FITTRACK_JWT_SECRET debe contener al menos 32 bytes UTF-8.");
        }
        encoder = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
                .algorithm(MacAlgorithm.HS256).build();
        decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new JwtTimestampValidator(java.time.Duration.ZERO));
    }

    public Jwt validarAccess(String token) {
        Jwt jwt = decoder.decode(token);
        Instant ahora = Instant.now();
        if (jwt.getSubject() == null || !jwt.getSubject().matches("[1-9][0-9]*")
                || jwt.getExpiresAt() == null || jwt.getIssuedAt() == null
                || !jwt.getExpiresAt().isAfter(ahora) || jwt.getIssuedAt().isAfter(ahora)
                || !jwt.getExpiresAt().equals(jwt.getIssuedAt().plusSeconds(ACCESS_SECONDS))
                || jwt.getId() == null || jwt.getId().isBlank()
                || !(jwt.getClaims().get("correo") instanceof String correo) || correo.isBlank()
                || !(jwt.getClaims().get("rol") instanceof String rol) || rol.isBlank()) {
            throw new BadJwtException("Access inválido.");
        }
        return jwt;
    }

    public String accessToken(Usuario usuario, long idSesion, Instant ahora) {
        var claims = JwtClaimsSet.builder().subject(usuario.getIdUsuario().toString())
                .claim("correo", usuario.getCorreo()).claim("rol", usuario.getRol().getNombre())
                .claim("versionAcceso", usuario.getVersionAcceso())
                .claim("sid", idSesion)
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

    String tokenCambioCorreo(Usuario usuario, String nuevoCorreo, Instant ahora) {
        var claims = JwtClaimsSet.builder().subject(usuario.getIdUsuario().toString())
                .claim("uso", "cambio-correo-admin").claim("anterior", usuario.getCorreo())
                .claim("nuevo", nuevoCorreo).claim("version", usuario.getVersionAcceso())
                .claim("credencial", hashRefresh(usuario.getContrasenaHash()))
                .issuedAt(ahora).expiresAt(ahora.plusSeconds(900))
                .id(UUID.randomUUID().toString()).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    String correoConfirmado(String token, Usuario usuario) {
        Jwt jwt = decoder.decode(token);
        if (!"cambio-correo-admin".equals(jwt.getClaimAsString("uso"))
                || !usuario.getIdUsuario().toString().equals(jwt.getSubject())
                || !usuario.getCorreo().equals(jwt.getClaimAsString("anterior"))
                || !(jwt.getClaims().get("version") instanceof Number version)
                || version.longValue() != usuario.getVersionAcceso()
                || usuario.getContrasenaHash() == null
                || !hashRefresh(usuario.getContrasenaHash()).equals(jwt.getClaimAsString("credencial")))
            throw new BadJwtException("Verificación inválida.");
        return jwt.getClaimAsString("nuevo");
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
