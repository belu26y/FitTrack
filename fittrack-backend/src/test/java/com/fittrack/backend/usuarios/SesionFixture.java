package com.fittrack.backend.usuarios;

import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;

public final class SesionFixture {
    private SesionFixture() {}

    public static String access(TokenService tokens, JdbcTemplate jdbc, Usuario usuario) {
        long id = jdbc.queryForObject("""
                INSERT INTO sesiones_usuario(id_usuario,refresh_token_hash,fecha_expiracion)
                VALUES (?,?,now()+interval '1 day') RETURNING id_sesion
                """, Long.class, usuario.getIdUsuario(), tokens.hashRefresh(tokens.refreshToken()));
        return tokens.accessToken(usuario,id,Instant.now());
    }

    public static void asignarIds(SesionUsuarioRepository sesiones) {
        when(sesiones.saveAndFlush(any(SesionUsuario.class))).thenAnswer(call -> {
            SesionUsuario sesion = call.getArgument(0);
            ReflectionTestUtils.setField(sesion,"idSesion",1L);
            return sesion;
        });
    }
}
