package com.fittrack.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Este contexto comprueba la integraciÃ³n ML sin requerir una base de datos local.
@SpringBootTest(properties = "spring.autoconfigure.exclude="
        + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
        + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration")
@org.springframework.test.context.ActiveProfiles("test")
class FitTrackBackendApplicationTests {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.perfiles.PerfilService perfiles;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.usuarios.IdentidadFederadaRepository identidades;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.usuarios.SesionUsuarioRepository sesiones;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.usuarios.UsuarioRepository usuarios;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.usuarios.RolRepository roles;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.usuarios.TokenVerificacionCorreoRepository verificaciones;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.usuarios.TokenRecuperacionContrasenaRepository recuperaciones;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.fittrack.backend.usuarios.CorreoService correo;

	@Test
	void contextLoads() {
	    org.junit.jupiter.api.Assertions.assertTrue(org.springframework.util.ClassUtils.isPresent(
	            "org.springframework.security.web.SecurityFilterChain", getClass().getClassLoader()));
	}

}
