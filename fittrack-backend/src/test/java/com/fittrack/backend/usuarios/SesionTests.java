package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SesionTests {
    private UsuarioRepository usuarios;
    private SesionUsuarioRepository sesiones;
    private TokenService tokens;
    private SesionService servicio;
    private Usuario usuario;
    private SesionUsuario sesion;
    private String original;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        sesiones = mock(SesionUsuarioRepository.class);
        tokens = new TokenService("TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF");
        servicio = new SesionService(usuarios, sesiones, tokens);
        usuario = new Usuario();
        ReflectionTestUtils.setField(usuario, "idUsuario", 1L);
        usuario.setCorreo("usuario@ejemplo.com");
        usuario.setCorreoVerificado(true);
        Rol rol = new Rol();
        rol.setNombre("USUARIO");
        usuario.setRol(rol);
        original = tokens.refreshToken();
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        sesion = new SesionUsuario(usuario, tokens.hashRefresh(original), "navegador", ahora, ahora.plusDays(30));
        ReflectionTestUtils.setField(sesion, "idSesion", 1L);
        when(usuarios.findByCorreo(usuario.getCorreo())).thenReturn(Optional.of(usuario));
        when(sesiones.findCorreoByHash(anyString())).thenAnswer(i ->
                sesion.getRefreshTokenHash().equals(i.getArgument(0)) ? Optional.of(usuario.getCorreo()) : Optional.empty());
        when(sesiones.findByHashForUpdate(anyString())).thenAnswer(i ->
                sesion.getRefreshTokenHash().equals(i.getArgument(0)) ? Optional.of(sesion) : Optional.empty());
        mvc = MockMvcBuilders.standaloneSetup(new SesionController(servicio)).build();
    }

    private LoginResponse refresh(String token) { return servicio.refresh(new RefreshTokenRequest(token)); }

    private void rechazado(String token) {
        var error = assertThrows(ResponseStatusException.class, () -> refresh(token));
        assertEquals(401, error.getStatusCode().value());
        assertEquals("Refresh token inválido o expirado.", error.getReason());
        verify(sesiones, never()).saveAndFlush(any());
    }

    @Test
    void rotaSoloHashSinExtenderSesionYRechazaReutilizacion() throws Exception {
        var expiracion = sesion.getFechaExpiracion();
        var creacion = sesion.getFechaCreacion();
        String accessAnterior = tokens.accessToken(usuario, sesion.getIdSesion(), creacion.toInstant());
        var respuesta = refresh(original);
        assertNotEquals(accessAnterior, respuesta.accessToken());
        assertNotEquals(original, respuesta.refreshToken());
        assertEquals(32, Base64.getUrlDecoder().decode(respuesta.refreshToken()).length);
        String hash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(respuesta.refreshToken().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertEquals(hash, sesion.getRefreshTokenHash());
        assertNotEquals(respuesta.refreshToken(), sesion.getRefreshTokenHash());
        assertNotEquals(original, sesion.getRefreshTokenHash());
        assertEquals(expiracion, sesion.getFechaExpiracion());
        assertEquals(creacion, sesion.getFechaCreacion());
        assertThrows(ResponseStatusException.class, () -> refresh(original));
        var segunda = refresh(respuesta.refreshToken());
        assertNotEquals(respuesta.refreshToken(), segunda.refreshToken());
        assertNotEquals(respuesta.accessToken(), segunda.accessToken());
        assertEquals(expiracion, sesion.getFechaExpiracion());
        verify(sesiones, times(2)).saveAndFlush(sesion);
        var orden = inOrder(usuarios, sesiones);
        orden.verify(sesiones).findCorreoByHash(tokens.hashRefresh(original));
        orden.verify(usuarios).findByCorreo(usuario.getCorreo());
        orden.verify(sesiones).findByHashForUpdate(tokens.hashRefresh(original));
    }

    @Test
    void solicitudQueLeyóCorreoAntesDeRotacionRechazaHashAntiguo() {
        String hash = tokens.hashRefresh(original);
        when(sesiones.findCorreoByHash(hash)).thenReturn(Optional.of(usuario.getCorreo()));
        refresh(original);
        assertThrows(ResponseStatusException.class, () -> refresh(original));
        verify(sesiones, times(2)).findByHashForUpdate(hash);
        verify(sesiones, times(1)).saveAndFlush(sesion);
    }

    @Test
    void lockYTransaccionDeclarados() throws Exception {
        var metodo = SesionUsuarioRepository.class.getMethod("findByHashForUpdate", String.class);
        assertEquals(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE,
                metodo.getAnnotation(org.springframework.data.jpa.repository.Lock.class).value());
        for (String nombre : List.of("refresh", "logout"))
            assertNotNull(SesionService.class.getMethod(nombre, RefreshTokenRequest.class)
                    .getAnnotation(org.springframework.transaction.annotation.Transactional.class));
    }

    @Test void revocada() { sesion.revocar(OffsetDateTime.now()); rechazado(original); }
    @Test void expirada() {
        ReflectionTestUtils.setField(sesion, "fechaExpiracion", OffsetDateTime.now().minusSeconds(1));
        rechazado(original);
    }
    @Test void usuarioInactivo() { usuario.setEstado(EstadoUsuario.INACTIVO); rechazado(original); }
    @Test void usuarioBloqueado() { usuario.setEstado(EstadoUsuario.BLOQUEADO); rechazado(original); }
    @Test void correoNoVerificado() { usuario.setCorreoVerificado(false); rechazado(original); }
    @Test void rolInactivo() { usuario.getRol().setActivo(false); rechazado(original); }
    @Test void rolAusente() { usuario.setRol(null); rechazado(original); }
    @Test void bloqueoTemporal() { usuario.falloLogin(OffsetDateTime.now(), 1, Duration.ofMinutes(15)); rechazado(original); }
    @Test void usuarioAusente() {
        when(usuarios.findByCorreo(anyString())).thenReturn(Optional.empty());
        rechazado(original);
        verify(sesiones, never()).findByHashForUpdate(anyString());
    }
    @Test void inexistente() { rechazado(tokens.refreshToken()); }
    @Test void formatoAntesDeBD() {
        for (String token : Arrays.asList(null, "", " ", "a".repeat(42), "a".repeat(44), "!".repeat(43), "_".repeat(43)))
            rechazado(token);
        assertThrows(ResponseStatusException.class, () -> servicio.refresh(null));
        verifyNoInteractions(usuarios, sesiones);
    }

    @Test
    void logoutIdempotenteSinCredencialesYRefreshPosteriorFalla() throws Exception {
        String json = "{\"refreshToken\":\"" + original + "\"}";
        mvc.perform(post("/api/v1/usuarios/logout").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isNoContent()).andExpect(content().string(""))
                .andExpect(header().string("Cache-Control", "no-store"));
        var revocacion = sesion.getFechaRevocacion();
        assertNotNull(revocacion);
        servicio.logout(new RefreshTokenRequest(original));
        assertEquals(revocacion, sesion.getFechaRevocacion());
        assertThrows(ResponseStatusException.class, () -> refresh(original));
        servicio.logout(new RefreshTokenRequest(tokens.refreshToken()));
    }

    @Test
    void contratoRefresh() throws Exception {
        mvc.perform(post("/api/v1/usuarios/token/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + original + "\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty()).andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.tipoToken").value("Bearer"))
                .andExpect(jsonPath("$.accessExpiresInSeconds").value(900))
                .andExpect(jsonPath("$.refreshTokenHash").doesNotExist());
    }

    @Test
    void erroresNoFiltranTokens() throws Exception {
        when(sesiones.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("privado"));
        mvc.perform(post("/api/v1/usuarios/token/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + original + "\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("No se pudo actualizar la sesión."))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
        assertFalse(new RefreshTokenRequest(original).toString().contains(original));
    }

    @Test
    void entradasInvalidasSinConsultarBD() throws Exception {
        for (String ruta : List.of("/api/v1/usuarios/token/refresh", "/api/v1/usuarios/logout")) {
            for (String json : List.of("{}", "{\"refreshToken\":\"mal\"}"))
                mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(json))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.detail").value("Refresh token inválido o expirado."));
            for (String json : List.of("{", "{\"refreshToken\":\"mal\",\"idUsuario\":1}"))
                mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(json))
                        .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(usuarios, sesiones);
    }
}
