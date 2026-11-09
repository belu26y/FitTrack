package com.fittrack.backend.usuarios;

import com.google.api.client.googleapis.auth.oauth2.*;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.json.webtoken.*;
import java.security.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoogleIdTokenTests {
    private GoogleIdTokenService servicio;
    private KeyPair key;
    private GoogleIdToken.Payload payload;
    @BeforeEach void preparar() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(2048); key = generator.generateKeyPair();
        var keys = mock(GooglePublicKeysManager.class);
        when(keys.getPublicKeys()).thenReturn(List.of(key.getPublic()));
        when(keys.getJsonFactory()).thenReturn(GsonFactory.getDefaultInstance());
        servicio = new GoogleIdTokenService(new GoogleIdTokenVerifier.Builder(keys), " test-web, test-android ");
        long now = System.currentTimeMillis() / 1000;
        payload = new GoogleIdToken.Payload();
        payload.setIssuer("https://accounts.google.com"); payload.setAudience("test-web");
        payload.setSubject("stable-sub"); payload.setIssuedAtTimeSeconds(now - 60); payload.setExpirationTimeSeconds(now + 600);
        payload.setEmail("person@gmail.com"); payload.setEmailVerified(true);
    }
    private String firmar() throws Exception {
        return JsonWebSignature.signUsingRsaSha256(key.getPrivate(), GsonFactory.getDefaultInstance(),
                new JsonWebSignature.Header().setAlgorithm("RS256"), payload);
    }
    @Test void firmaValidaClaimsYSegundaAudience() throws Exception {
        payload.setAudience("test-android");
        var claims = servicio.verificar(firmar()); assertEquals("stable-sub", claims.subject()); assertTrue(claims.emailVerified());
    }
    @ParameterizedTest @ValueSource(strings = {"expirado", "issuer", "audience", "audience-mixta", "firma", "futuro", "sin-exp"})
    void rechazaValidacionesReales(String caso) throws Exception {
        switch (caso) {
            case "sin-exp" -> payload.setExpirationTimeSeconds(null);
            case "expirado" -> payload.setExpirationTimeSeconds(System.currentTimeMillis() / 1000 - 1);
            case "issuer" -> payload.setIssuer("https://malicioso.example");
            case "audience" -> payload.setAudience("desconocido");
            case "audience-mixta" -> payload.setAudience(List.of("test-web", "desconocido"));
            case "futuro" -> payload.setIssuedAtTimeSeconds(System.currentTimeMillis() / 1000 + 600);
            case "firma" -> { var gen = KeyPairGenerator.getInstance("RSA"); gen.initialize(2048); key = gen.generateKeyPair(); }
        }
        String original = firmar();
        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> servicio.verificar(original));
        assertEquals(401, error.getStatusCode().value()); assertNull(error.getCause()); assertFalse(error.toString().contains(original));
    }
    @Test void allowlistVaciaDeshabilitaGoogle() {
        var sinConfig = new GoogleIdTokenService("");
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> sinConfig.verificar("token"));
    }
    @Test void formatoInvalidoNoExponeToken() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> servicio.verificar("NO-ES-JWT"));
    }
}
