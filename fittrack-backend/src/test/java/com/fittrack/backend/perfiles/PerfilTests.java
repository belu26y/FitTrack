package com.fittrack.backend.perfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PerfilTests {
    PerfilRequest request(String alias, LocalDate nacimiento, BigDecimal peso, String genero) {
        return new PerfilRequest(" Ana ", " Pérez ", alias, nacimiento, new BigDecimal("165.5"),
                peso, "PRINCIPIANTE", 3, List.of(1L), genero);
    }
    @Test void normalizaAliasYNombresSinDuplicarIdentidad() {
        var r = request(" Ana_FIT ", LocalDate.of(1995, 6, 15), BigDecimal.TEN, null);
        assertEquals("ana_fit", r.nombreUsuario()); assertEquals("Ana", r.nombre()); assertEquals("Pérez", r.apellidos());
        assertEquals("PerfilRequest[contenido protegido]", r.toString());
    }
    @Test void jakartaRechazaFechaFuturaPesoInvalidoYGeneroDesconocido() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(request("ana_fit", LocalDate.of(1995, 6, 15), BigDecimal.TEN, null)).isEmpty());
            assertFalse(validator.validate(request("ana_fit", LocalDate.now().plusDays(1), BigDecimal.TEN, null)).isEmpty());
            assertFalse(validator.validate(request("ana_fit", LocalDate.of(1995, 6, 15), BigDecimal.ZERO, null)).isEmpty());
            assertFalse(validator.validate(request("ana_fit", LocalDate.of(1995, 6, 15), BigDecimal.TEN, "INVALIDO")).isEmpty());
        }
    }
    @Test void generoNoBloqueaCompletitudPeroPesoYObjetivoSi() {
        var p = new Perfil(1L);
        p.actualizar(request("ana_fit", LocalDate.of(1995, 6, 15), BigDecimal.TEN, null));
        var objetivo = List.of(new ObjetivoResponse(1L, "GANAR_MASA_MUSCULAR"));
        assertTrue(p.completo(BigDecimal.TEN, objetivo));
        assertFalse(p.completo(null, objetivo)); assertFalse(p.completo(BigDecimal.TEN, List.of()));
        p.apellidos = null; assertFalse(p.completo(BigDecimal.TEN, objetivo));
    }
}
