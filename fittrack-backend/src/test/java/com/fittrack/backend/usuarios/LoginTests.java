package com.fittrack.backend.usuarios;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LoginTests {
    private static final String SECRET = "TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF";
    private UsuarioRepository usuarios;
    private SesionUsuarioRepository sesiones;
    private Usuario usuario;
    private TokenService tokens;
    private LoginService servicio;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        sesiones = mock(SesionUsuarioRepository.class); SesionFixture.asignarIds(sesiones);
        var encoder = new PasswordConfig().passwordEncoder();
        tokens = new TokenService(SECRET);
        servicio = new LoginService(usuarios, sesiones, encoder, tokens, Duration.ofDays(30), 10, Duration.ofMinutes(15));
        usuario = new Usuario();
        ReflectionTestUtils.setField(usuario, "idUsuario", 1L);
        usuario.setCorreoVerificado(true);
        usuario.setCorreo("usuario@ejemplo.com");
        usuario.setContrasenaHash(encoder.encode("claveSegura123"));
        Rol rol = new Rol();
        rol.setNombre("USUARIO");
        usuario.setRol(rol);
        when(usuarios.findByCorreo("usuario@ejemplo.com")).thenReturn(Optional.of(usuario));
        var limites = mock(LimitesAcceso.class);
        when(limites.ingresar(any(), anyString())).thenAnswer(call -> servicio.login(call.getArgument(0)));
        mvc = MockMvcBuilders.standaloneSetup(new LoginController(limites, new OrigenSolicitud("", "", "none"))).build();
    }

    private LoginResponse login() {
        return servicio.login(new LoginRequest(" Usuario@Ejemplo.com ", "claveSegura123", " navegador "));
    }

    private org.springframework.test.web.servlet.ResultActions enviar(String json) throws Exception {
        return mvc.perform(post("/api/v1/usuarios/login").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private org.springframework.test.web.servlet.ResultActions enviarClave(String clave) throws Exception {
        return enviar("{\"correo\":\"usuario@ejemplo.com\",\"contrasena\":\"" + clave + "\"}");
    }

    @Test
    void loginCorrectoConCorreoVerificado() throws Exception {
        enviarClave("claveSegura123").andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.tipoToken").value("Bearer"))
                .andExpect(jsonPath("$.accessExpiresInSeconds").value(900))
                .andExpect(jsonPath("$.usuario.idUsuario").value(1))
                .andExpect(jsonPath("$.usuario.rol").value("USUARIO"));
        assertTrue(usuario.isCorreoVerificado());
    }

    @Test
    void claveIncorrecta() throws Exception {
        enviarClave("incorrecta").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Credenciales inválidas."));
        verifyNoInteractions(sesiones);
    }

    @Test
    void claveSuperaLimiteBcryptDevuelve401() throws Exception {
        enviarClave("a".repeat(73)).andExpect(status().isUnauthorized());
        enviarClave("ñ".repeat(37)).andExpect(status().isUnauthorized());
        verifyNoInteractions(sesiones);
    }

    @Test
    void correoInexistenteMismaRespuesta() throws Exception {
        String incorrecta = enviarClave("incorrecta").andReturn().getResponse().getContentAsString();
        when(usuarios.findByCorreo(anyString())).thenReturn(Optional.empty());
        enviarClave("claveSegura123").andExpect(status().isUnauthorized())
                .andExpect(content().string(incorrecta));
        verifyNoInteractions(sesiones);
    }

    @Test
    void normalizaCorreoYDispositivo() {
        login();
        verify(usuarios).findByCorreo("usuario@ejemplo.com");
        var captor = org.mockito.ArgumentCaptor.forClass(SesionUsuario.class);
        verify(sesiones).saveAndFlush(captor.capture());
        assertEquals("navegador", captor.getValue().getDispositivo());
    }

    @Test
    void usuarioInactivo() throws Exception {
        usuario.setEstado(EstadoUsuario.INACTIVO);
        noDisponible();
    }

    @Test
    void usuarioBloqueado() throws Exception {
        usuario.setEstado(EstadoUsuario.BLOQUEADO);
        noDisponible();
    }

    @Test
    void rolInactivo() throws Exception {
        usuario.getRol().setActivo(false);
        noDisponible();
    }

    @Test
    void rolAusente() throws Exception {
        usuario.setRol(null);
        noDisponible();
    }

    private void noDisponible() throws Exception {
        enviarClave("claveSegura123").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Cuenta no disponible."));
        verifyNoInteractions(sesiones);
    }

    @Test
    void persisteSoloHashConFechasYRelacion() throws Exception {
        var respuesta = login();
        var captor = org.mockito.ArgumentCaptor.forClass(SesionUsuario.class);
        verify(sesiones).saveAndFlush(captor.capture());
        var sesion = captor.getValue();
        assertSame(usuario, sesion.getUsuario());
        assertNotEquals(respuesta.refreshToken(), sesion.getRefreshTokenHash());
        String esperado = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(respuesta.refreshToken().getBytes(StandardCharsets.UTF_8)));
        assertEquals(esperado, sesion.getRefreshTokenHash());
        assertEquals(Duration.ofDays(30), Duration.between(sesion.getFechaCreacion(), sesion.getFechaExpiracion()));
        assertNull(sesion.getFechaRevocacion());
        assertEquals(32, Base64.getUrlDecoder().decode(respuesta.refreshToken()).length);
    }

    @Test
    void jwtFirmaClaimsYExpiracion() {
        var respuesta = login();
        var jwt = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                .build().decode(respuesta.accessToken());
        assertEquals("HS256", jwt.getHeaders().get("alg"));
        assertEquals(Set.of("sub", "correo", "rol", "iat", "exp", "jti", "versionAcceso", "sid"), jwt.getClaims().keySet());
        assertEquals("1", jwt.getSubject());
        assertEquals(usuario.getCorreo(), jwt.getClaimAsString("correo"));
        assertEquals("USUARIO", jwt.getClaimAsString("rol"));
        assertEquals(Duration.ofMinutes(15), Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));
        assertNotNull(UUID.fromString(jwt.getId()));
        assertThrows(Exception.class, () -> NimbusJwtDecoder.withSecretKey(
                new SecretKeySpec("WRONG-TEST-KEY-012345678901234567890".getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                .build().decode(respuesta.accessToken()));
    }

    @Test
    void respuestaSoloCamposSeguros() throws Exception {
        String json = enviarClave("claveSegura123").andReturn().getResponse().getContentAsString();
        var node = new tools.jackson.databind.ObjectMapper().readTree(json);
        assertEquals(Set.of("accessToken", "refreshToken", "tipoToken", "accessExpiresInSeconds", "usuario"),
                node.propertyNames());
        assertEquals(Set.of("idUsuario", "correo", "rol"), node.get("usuario").propertyNames());
        assertFalse(json.contains("claveSegura123"));
        assertFalse(json.contains(usuario.getContrasenaHash()));
    }

    @Test
    void dosLoginsCreanSesionesDistintas() {
        var primera = login();
        var segunda = login();
        assertNotEquals(primera.refreshToken(), segunda.refreshToken());
        assertNotEquals(primera.accessToken(), segunda.accessToken());
        verify(sesiones, times(2)).saveAndFlush(any());
        verify(sesiones, never()).delete(any());
    }

    @Test
    void validaCampos() throws Exception {
        for (String json : List.of("{}", "{\"correo\":\"mal\",\"contrasena\":\"x\"}",
                "{\"correo\":\"usuario@ejemplo.com\",\"contrasena\":\"\"}",
                "{\"correo\":\"usuario@ejemplo.com\",\"contrasena\":\"x\",\"dispositivo\":\"" + "x".repeat(151) + "\"}",
                "{\"correo\":\"" + "a".repeat(140) + "@ejemplo.com\",\"contrasena\":\"x\"}")) {
            enviar(json).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(usuarios, sesiones);
    }

    @Test
    void errorPersistenciaNoDevuelveTokensNiDetalles() throws Exception {
        when(sesiones.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("privado"));
        enviarClave("claveSegura123").andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("No se pudo iniciar la sesión."))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @Test
    void rechazaCamposNoAdmitidos() throws Exception {
        for (String campo : List.of("rol", "estado", "id_usuario", "hash", "expiracion")) {
            enviar("{\"correo\":\"usuario@ejemplo.com\",\"contrasena\":\"claveSegura123\",\""
                    + campo + "\":\"valor\"}").andExpect(status().isBadRequest());
        }
        verifyNoInteractions(usuarios, sesiones);
    }

    @Test
    void configuracionInvalidaFalla() {
        assertThrows(IllegalArgumentException.class, () -> new TokenService("corta"));
        assertThrows(IllegalArgumentException.class, () -> new LoginService(usuarios, sesiones,
                new PasswordConfig().passwordEncoder(), tokens, Duration.ZERO, 10, Duration.ofMinutes(15)));
    }

    @Test
    void toStringProtegido() {
        assertFalse(new LoginRequest("a@b.com", "secreto", null).toString().contains("secreto"));
        var respuesta = login();
        assertFalse(respuesta.toString().contains(respuesta.accessToken()));
        assertFalse(respuesta.toString().contains(respuesta.refreshToken()));
    }
}
