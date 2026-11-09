package com.fittrack.backend.usuarios;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class PasswordConfig {
    public static String normalizar(String password) {
        return password == null ? null : Normalizer.normalize(password, Normalizer.Form.NFC);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Spring delega en withMemoryAsKB: 19456 KiB = 19 MiB.
        var argon = new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
        var bcrypt = new BCryptPasswordEncoder();
        return new PasswordEncoder() {
            public String encode(CharSequence raw) { return argon.encode(normalizar(raw.toString())); }
            public boolean matches(CharSequence raw, String hash) {
                if (raw == null || hash == null) return false;
                String password = normalizar(raw.toString());
                if (hash.matches("\\$2[aby]\\$.*")) {
                    // El legado rechaza entradas largas: nunca comprobar un prefijo truncado.
                    return password.getBytes(StandardCharsets.UTF_8).length <= 72 && bcrypt.matches(password, hash);
                }
                return hash.startsWith("$argon2id$") && argon.matches(password, hash);
            }
            public boolean upgradeEncoding(String hash) { return hash != null && hash.startsWith("$2"); }
        };
    }
}
