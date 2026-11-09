package com.fittrack.backend.usuarios;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PasswordBlocklistService {
    private final Set<String> valores;
    public PasswordBlocklistService() throws IOException {
        try (var reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource("password-blocklist.txt").getInputStream(), StandardCharsets.UTF_8))) {
            valores = reader.lines().filter(s -> !s.startsWith("#") && !s.isEmpty())
                    .map(PasswordConfig::normalizar).collect(Collectors.toUnmodifiableSet());
        }
    }
    public void validar(String password) {
        String normalized = PasswordConfig.normalizar(password);
        int length = normalized == null ? 0 : normalized.codePointCount(0, normalized.length());
        if (length < 15 || length > 128) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La contraseña debe contener entre 15 y 128 caracteres Unicode.");
        if (valores.contains(normalized)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La contraseña seleccionada es demasiado común o predecible. Elige otra.");
    }
}
