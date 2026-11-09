package com.fittrack.backend.usuarios;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GoogleIdTokenService implements GoogleIdentityService {
    private final GoogleIdTokenVerifier verifier;
    private final Set<String> audiences;

    @org.springframework.beans.factory.annotation.Autowired
    public GoogleIdTokenService(@Value("${fittrack.auth.google-client-ids:}") String clientIds) {
        this(new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance()), clientIds);
    }

    GoogleIdTokenService(GoogleIdTokenVerifier.Builder builder, String clientIds) {
        audiences = Arrays.stream(clientIds.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        verifier = builder.setAudience(audiences).setAcceptableTimeSkewSeconds(0).build();
    }

    @Override public GoogleIdentityClaims verificar(String original) {
        if (audiences.isEmpty() || original == null || original.isBlank()) throw invalido();
        try {
            var token = verifier.verify(original);
            if (token == null) throw invalido();
            var payload = token.getPayload();
            // La librería admite listas aud: todas deben pertenecer a nuestra allowlist.
            if (payload.getAudienceAsList().isEmpty() || !audiences.containsAll(payload.getAudienceAsList())) throw invalido();
            return new GoogleIdentityClaims(payload.getSubject(), payload.getEmail(),
                    Boolean.TRUE.equals(payload.getEmailVerified()), payload.getHostedDomain());
        } catch (IOException | GeneralSecurityException | IllegalArgumentException | NullPointerException error) {
            // No propagar la excepción: puede incluir el token original.
            throw invalido();
        }
    }

    static ResponseStatusException invalido() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No fue posible autenticar con Google.");
    }
}
