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
    public static final String POLICY_MESSAGE = "La contraseña debe tener entre 15 y 128 caracteres e incluir "
            + "al menos una mayúscula, una minúscula, un número y un carácter especial.";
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
                POLICY_MESSAGE);
        boolean uppercase = false, lowercase = false, number = false, special = false;
        for (int point : normalized.codePoints().toArray()) {
            int type = Character.getType(point);
            uppercase |= type == Character.UPPERCASE_LETTER;
            lowercase |= type == Character.LOWERCASE_LETTER;
            number |= type == Character.DECIMAL_DIGIT_NUMBER;
            special |= esEspecial(type);
        }
        if (!uppercase || !lowercase || !number || !special)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, POLICY_MESSAGE);
        if (valores.contains(normalized)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La contraseña seleccionada es demasiado común o predecible. Elige otra.");
    }
    // Punctuation or symbols (P/S); spaces, combining marks and controls do not satisfy this rule.
    private static boolean esEspecial(int type) {
        return switch (type) {
            case Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION,
                 Character.START_PUNCTUATION, Character.END_PUNCTUATION,
                 Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
                 Character.OTHER_PUNCTUATION, Character.MATH_SYMBOL,
                 Character.CURRENCY_SYMBOL, Character.MODIFIER_SYMBOL, Character.OTHER_SYMBOL -> true;
            default -> false;
        };
    }
}
