package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GoogleLoginTests {
    private GoogleIdentityService google;
    private IdentidadFederadaRepository identidades;
    private UsuarioRepository usuarios;
    private RolRepository roles;
    private SesionUsuarioRepository sesiones;
    private GoogleLoginService servicio;
    private LoginService local;
    private TokenService tokens;
    private MockMvc mvc;
    private Rol rol;
    private static final String ORIGINAL = "GOOGLE-ID-TOKEN-PRIVADO";
    private static final String SECRET = "TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF";

    @BeforeEach void preparar() {
        google = mock(GoogleIdentityService.class);
        identidades = mock(IdentidadFederadaRepository.class);
        usuarios = mock(UsuarioRepository.class); roles = mock(RolRepository.class);
        sesiones = mock(SesionUsuarioRepository.class); SesionFixture.asignarIds(sesiones); tokens = new TokenService(SECRET);
        local = new LoginService(usuarios, sesiones, new PasswordConfig().passwordEncoder(), tokens,
                Duration.ofDays(30), 10, Duration.ofMinutes(15));
        servicio = new GoogleLoginService(google, identidades, usuarios, roles, local);
        mvc = MockMvcBuilders.standaloneSetup(new GoogleLoginController(servicio, mock(RegistroActividad.class))).build();
        rol = new Rol(); rol.setNombre("USUARIO");
        when(roles.findByNombre("USUARIO")).thenReturn(Optional.of(rol));
        when(usuarios.saveAndFlush(any())).thenAnswer(i -> {
            Usuario u = i.getArgument(0); ReflectionTestUtils.setField(u, "idUsuario", 7L); return u;
        });
        claims("person@gmail.com", true, null);
    }
    private void claims(String email, boolean verified, String hd) {
        when(google.verificar(ORIGINAL)).thenReturn(new GoogleIdentityClaims("google-sub-123", email, verified, hd));
    }
    private LoginResponse entrar() { return servicio.login(new GoogleLoginRequest(ORIGINAL, " navegador ")).sesion(); }
    private org.springframework.test.web.servlet.ResultActions enviar(String json) throws Exception {
        return mvc.perform(post("/api/v1/usuarios/login/google").contentType(MediaType.APPLICATION_JSON).content(json));
    }
    private org.springframework.test.web.servlet.ResultActions enviar() throws Exception {
        return enviar("{\"idToken\":\"" + ORIGINAL + "\",\"dispositivo\":\" navegador \"}");
    }
    private Usuario vincular() {
        Usuario u = new Usuario(); u.setCorreo("original@example.com"); u.setRol(rol);
        ReflectionTestUtils.setField(u, "idUsuario", 9L);
        when(usuarios.findByIdForUpdate(9L)).thenReturn(Optional.of(u));
        var id = new IdentidadFederada(u, new GoogleIdentityClaims("google-sub-123", u.getCorreo(), true, null),
                OffsetDateTime.now().minusDays(1));
        when(identidades.findByProveedorAndSubjectProveedor(ProveedorIdentidad.GOOGLE, "google-sub-123"))
                .thenReturn(Optional.of(id));
        return u;
    }
    @Test void nuevoUsuarioIdentidadYSesionSeguros() throws Exception {
        var respuesta = entrar();
        var uc = ArgumentCaptor.forClass(Usuario.class); verify(usuarios).saveAndFlush(uc.capture());
        var u = uc.getValue(); assertNull(u.getContrasenaHash()); assertTrue(u.isCorreoVerificado());
        assertEquals(EstadoUsuario.ACTIVO, u.getEstado()); assertEquals("USUARIO", u.getRol().getNombre());
        var ic = ArgumentCaptor.forClass(IdentidadFederada.class); verify(identidades).saveAndFlush(ic.capture());
        var id = ic.getValue(); assertSame(u, id.getUsuario()); assertEquals(ProveedorIdentidad.GOOGLE, id.getProveedor());
        assertEquals("google-sub-123", id.getSubjectProveedor()); assertEquals("person@gmail.com", id.getCorreoProveedor());
        assertTrue(id.isEmailVerificadoProveedor()); assertNotNull(id.getFechaVinculacion()); assertNotNull(id.getUltimoLogin());
        var sc = ArgumentCaptor.forClass(SesionUsuario.class); verify(sesiones).saveAndFlush(sc.capture());
        assertEquals(tokens.hashRefresh(respuesta.refreshToken()), sc.getValue().getRefreshTokenHash());
        assertNotEquals(respuesta.refreshToken(), sc.getValue().getRefreshTokenHash());
        assertEquals("navegador", sc.getValue().getDispositivo()); assertSame(u, sc.getValue().getUsuario());
        var jwt = org.springframework.security.oauth2.jwt.NimbusJwtDecoder.withSecretKey(
                new javax.crypto.spec.SecretKeySpec(SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"))
                .build().decode(respuesta.accessToken());
        assertEquals("7", jwt.getSubject()); assertEquals("USUARIO", jwt.getClaimAsString("rol"));
        assertFalse(jwt.getClaims().toString().contains(ORIGINAL));
        assertTrue(Arrays.stream(IdentidadFederada.class.getDeclaredFields()).noneMatch(f -> f.getName().toLowerCase().contains("token")));
    }
    @Test void respuestaSeguraNoCache() throws Exception {
        String json = enviar().andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.accessToken").isString()).andExpect(jsonPath("$.refreshToken").isString())
                .andReturn().getResponse().getContentAsString();
        assertFalse(json.contains(ORIGINAL)); assertFalse(json.contains("google-sub-123"));
        assertFalse(new GoogleLoginRequest(ORIGINAL, null).toString().contains(ORIGINAL));
    }
    @Test void identidadPorSubAunqueCambieCorreo() {
        var u = vincular(); u.falloLogin(OffsetDateTime.now(), 1, Duration.ofMinutes(15));
        claims("nuevo@gmail.com", true, null); entrar();
        assertEquals("original@example.com", u.getCorreo()); assertFalse(u.isCorreoVerificado());
        assertEquals(1, u.getIntentosLoginFallidos()); assertNotNull(u.getBloqueadoHasta());
        verify(usuarios, never()).existsByCorreoIgnoreCase(anyString()); verify(usuarios, never()).saveAndFlush(any());
        var ic = ArgumentCaptor.forClass(IdentidadFederada.class); verify(identidades).saveAndFlush(ic.capture());
        assertEquals("nuevo@gmail.com", ic.getValue().getCorreoProveedor());
        assertTrue(ic.getValue().getUltimoLogin().isAfter(ic.getValue().getFechaVinculacion()));
    }
    @ParameterizedTest @ValueSource(strings = {"gmail", "workspace", "externo"})
    void autoridadCorreo(String tipo) {
        claims(tipo.equals("gmail") ? " PERSON@GMAIL.COM " : "person@example.com", true,
                tipo.equals("workspace") ? "example.com" : null);
        entrar(); var c = ArgumentCaptor.forClass(Usuario.class); verify(usuarios).saveAndFlush(c.capture());
        assertEquals(!tipo.equals("externo"), c.getValue().isCorreoVerificado());
        verify(sesiones).saveAndFlush(any());
    }
    @Test void colisionNoVinculaNiModificaCuenta() throws Exception {
        when(usuarios.existsByCorreoIgnoreCase("person@gmail.com")).thenReturn(true);
        enviar().andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("VINCULACION_REQUERIDA"));
        verify(usuarios, never()).saveAndFlush(any()); verify(identidades, never()).saveAndFlush(any());
        verifyNoInteractions(sesiones, roles);
    }
    @Test void identidadExistenteConservaUsuarioYCredencialLocal() {
        var usuario = vincular();
        usuario.setContrasenaHash("TEST-ONLY-EXISTING-HASH");
        var respuesta = entrar();
        verify(usuarios, never()).saveAndFlush(any());
        assertEquals("TEST-ONLY-EXISTING-HASH", usuario.getContrasenaHash());
        assertEquals("original@example.com", usuario.getCorreo());
        assertEquals("9", org.springframework.security.oauth2.jwt.NimbusJwtDecoder.withSecretKey(
                new javax.crypto.spec.SecretKeySpec(SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"))
                .build().decode(respuesta.accessToken()).getSubject());
    }
    private Usuario prepararVinculacion() {
        var usuario = new Usuario();
        usuario.setCorreo("person@gmail.com");
        usuario.setRol(rol);
        usuario.setCorreoVerificado(true);
        usuario.setContrasenaHash(new PasswordConfig().passwordEncoder().encode("password-test"));
        ReflectionTestUtils.setField(usuario, "idUsuario", 9L);
        when(usuarios.findByCorreo(usuario.getCorreo())).thenReturn(Optional.of(usuario));
        return usuario;
    }
    private LoginResponse.UsuarioResumen cuenta() {
        return new LoginResponse.UsuarioResumen(9L, "person@gmail.com", "USUARIO");
    }
    @Test void vinculaUnaVezYLuegoEntraConElMismoUsuario() {
        var usuario = prepararVinculacion();
        when(usuarios.findByIdForUpdate(9L)).thenReturn(Optional.of(usuario));
        servicio.vincular(cuenta(), "password-test", ORIGINAL);
        var captura = ArgumentCaptor.forClass(IdentidadFederada.class);
        verify(identidades).saveAndFlush(captura.capture());
        assertSame(usuario, captura.getValue().getUsuario());
        when(identidades.findByProveedorAndSubjectProveedor(ProveedorIdentidad.GOOGLE, "google-sub-123"))
                .thenReturn(Optional.of(captura.getValue()));
        servicio.vincular(cuenta(), "password-test", ORIGINAL);
        verify(identidades, times(1)).saveAndFlush(any());
        verifyNoInteractions(sesiones);
        assertEquals(9L, entrar().usuario().idUsuario());
        verify(usuarios, never()).saveAndFlush(any());
    }
    @Test void vincularRechazaContrasenaIncorrecta() {
        prepararVinculacion();
        assertEquals(403, assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> servicio.vincular(cuenta(), "incorrecta", ORIGINAL)).getStatusCode().value());
        verifyNoInteractions(identidades, sesiones);
    }
    @Test void vincularRechazaIdentidadDeOtroUsuario() {
        var otro = vincular();
        ReflectionTestUtils.setField(otro, "idUsuario", 10L);
        prepararVinculacion();
        assertEquals(409, assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> servicio.vincular(cuenta(), "password-test", ORIGINAL)).getStatusCode().value());
        verify(identidades, never()).saveAndFlush(any());
    }
    @Test void vincularRechazaTokenInvalido() {
        when(google.verificar(ORIGINAL)).thenThrow(GoogleIdTokenService.invalido());
        assertEquals(400, assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> servicio.vincular(cuenta(), "password-test", ORIGINAL)).getStatusCode().value());
        verifyNoInteractions(usuarios, identidades, sesiones);
    }
    @ParameterizedTest @ValueSource(strings = {"INACTIVO", "BLOQUEADO", "ROL_INACTIVO", "SIN_ROL"})
    void controlesAdministrativos(String caso) throws Exception {
        var u = vincular();
        if (caso.equals("ROL_INACTIVO")) rol.setActivo(false);
        else if (caso.equals("SIN_ROL")) u.setRol(null);
        else u.setEstado(EstadoUsuario.valueOf(caso));
        enviar().andExpect(status().isForbidden()); verifyNoInteractions(sesiones);
        verify(identidades, never()).saveAndFlush(any());
    }
    @Test void emailNoVerificadoRechazaAntesDePersistir() throws Exception {
        claims("person@gmail.com", false, null);
        enviar().andExpect(status().isUnauthorized()); verifyNoInteractions(usuarios, identidades, sesiones, roles);
    }
    @Test void tokenInvalidoGenericoSinThrottling() throws Exception {
        when(google.verificar(ORIGINAL)).thenThrow(GoogleIdTokenService.invalido());
        enviar().andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("No fue posible autenticar con Google."));
        verifyNoInteractions(usuarios, identidades, sesiones, roles);
    }
    @ParameterizedTest @ValueSource(strings = {"correo", "nombre", "subject", "rol", "estado", "correo_verificado"})
    void clienteNoEligeClaims(String campo) throws Exception {
        enviar("{\"idToken\":\"" + ORIGINAL + "\",\"" + campo + "\":\"ADMINISTRADOR\"}")
                .andExpect(status().isBadRequest()); verifyNoInteractions(google);
    }
    @ParameterizedTest @ValueSource(strings = {"{}", "{\"idToken\":null}", "{\"idToken\":\" \"}"})
    void tokenObligatorio(String json) throws Exception { enviar(json).andExpect(status().isBadRequest()); verifyNoInteractions(google); }
    @Test void dispositivoLargoRechazado() throws Exception {
        enviar("{\"idToken\":\"x\",\"dispositivo\":\"" + "a".repeat(151) + "\"}").andExpect(status().isBadRequest());
        verifyNoInteractions(google);
    }
    @Test void dosLoginsSesionesIndependientes() {
        vincular(); var a = entrar(); var b = entrar();
        assertNotEquals(a.accessToken(), b.accessToken()); assertNotEquals(a.refreshToken(), b.refreshToken());
        verify(sesiones, times(2)).saveAndFlush(any());
    }
    @Test void loginLocalSinPasswordUsaDummyYDevuelve401() throws Exception {
        var u = vincular(); when(usuarios.findByCorreo(u.getCorreo())).thenReturn(Optional.of(u));
        var encoder = spy(new PasswordConfig().passwordEncoder());
        var login = new LoginService(usuarios, sesiones, encoder, tokens, Duration.ofDays(30), 10, Duration.ofMinutes(15));
        var limites = mock(LimitesAcceso.class);
        when(limites.ingresar(any(), anyString())).thenAnswer(call -> login.login(call.getArgument(0)));
        MockMvcBuilders.standaloneSetup(new LoginController(limites, new OrigenSolicitud("", "", "none"))).build().perform(post("/api/v1/usuarios/login")
                .contentType(MediaType.APPLICATION_JSON).content("{\"correo\":\"original@example.com\",\"contrasena\":\"x\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Credenciales inválidas."));
        verify(encoder).matches(eq("x"), startsWith("$argon2id$")); verifyNoInteractions(sesiones);
    }
    @ParameterizedTest @ValueSource(strings = {"23505", "23503"})
    void carreraUniqueControlada(String sqlState) throws Exception {
        when(identidades.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException(
                ORIGINAL, new java.sql.SQLException(ORIGINAL, sqlState)));
        var respuesta = enviar().andExpect(status().is(sqlState.equals("23505") ? 409 : 500))
                .andReturn().getResponse().getContentAsString();
        assertFalse(respuesta.contains(ORIGINAL)); verifyNoInteractions(sesiones);
    }
    @Test void rolRegistroInactivoNoCreaCuenta() throws Exception {
        rol.setActivo(false); enviar().andExpect(status().isForbidden()); verify(usuarios, never()).saveAndFlush(any());
    }

    @ParameterizedTest @ValueSource(strings = {"usuario", "identidad", "sesion", "exito"})
    void transaccionUnicaRevierteAnteCadaFallo(String paso) {
        var manager = new VerificacionCorreoTests.TestTransactionManager();
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.register(VerificacionCorreoTests.TxConfig.class);
            context.registerBean("transactionManager", VerificacionCorreoTests.TestTransactionManager.class, () -> manager);
            context.registerBean(GoogleLoginService.class, () -> servicio);
            context.refresh();
            if (paso.equals("usuario")) doThrow(new org.springframework.dao.DataIntegrityViolationException("fallo")).when(usuarios).saveAndFlush(any());
            if (paso.equals("identidad")) when(identidades.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("fallo"));
            if (paso.equals("sesion")) when(sesiones.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("fallo"));
            var proxy = context.getBean(GoogleLoginService.class);
            if (paso.equals("exito")) {
                assertNotNull(proxy.login(new GoogleLoginRequest(ORIGINAL, null)));
                assertTrue(manager.committed); assertFalse(manager.rolledBack);
            } else {
                assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                        () -> proxy.login(new GoogleLoginRequest(ORIGINAL, null)));
                assertTrue(manager.rolledBack); assertFalse(manager.committed);
            }
        }
    }

    @Test void esquemaYMapeoConservanAmbasRestriccionesUnique() throws Exception {
        String sql = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/resources/db/migration/V8__identidades_federadas_google.sql"));
        assertTrue(sql.contains("UNIQUE (proveedor, subject_proveedor)"));
        assertTrue(sql.contains("UNIQUE (id_usuario, proveedor)"));
        assertTrue(sql.contains("REFERENCES usuarios(id_usuario) ON DELETE CASCADE"));
        assertTrue(sql.contains("CHECK (proveedor IN ('GOOGLE'))"));
        assertTrue(sql.contains("ALTER COLUMN contrasena_hash DROP NOT NULL"));
        var constraints = IdentidadFederada.class.getAnnotation(jakarta.persistence.Table.class).uniqueConstraints();
        assertEquals(2, constraints.length);
        assertArrayEquals(new String[]{"proveedor", "subject_proveedor"}, constraints[0].columnNames());
        assertArrayEquals(new String[]{"id_usuario", "proveedor"}, constraints[1].columnNames());
    }
}
