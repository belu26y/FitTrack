package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SeguridadCuentaTests {
    private PasswordEncoder encoder;
    private PasswordBlocklistService blocklist;
    private UsuarioRepository usuarios;
    private SesionUsuarioRepository sesiones;
    private Usuario usuario;
    private LoginService login;
    private static final String PASSWORD = "caballos azules corren lejos";

    @BeforeEach
    void preparar() throws Exception {
        encoder = new PasswordConfig().passwordEncoder();
        blocklist = new PasswordBlocklistService();
        usuarios = mock(UsuarioRepository.class);
        sesiones = mock(SesionUsuarioRepository.class); SesionFixture.asignarIds(sesiones);
        usuario = new Usuario();
        org.springframework.test.util.ReflectionTestUtils.setField(usuario, "idUsuario", 1L);
        usuario.setCorreo("test@example.com");
        usuario.setRol(new Rol());
        usuario.getRol().setNombre("USUARIO");
        usuario.setCorreoVerificado(true);
        usuario.setContrasenaHash(encoder.encode(PASSWORD));
        when(usuarios.findByCorreo(usuario.getCorreo())).thenReturn(Optional.of(usuario));
        login = new LoginService(usuarios, sesiones, encoder,
                new TokenService("TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF"), Duration.ofDays(30), 10, Duration.ofMinutes(15));
    }

    private LoginResponse entrar(String password) {
        return login.login(new LoginRequest(usuario.getCorreo(), password, null));
    }

    @ParameterizedTest
    @ValueSource(ints = {15, 65, 128})
    void longitudesPermitidas(int longitud) {
        assertDoesNotThrow(() -> blocklist.validar("Aa1!" + "z".repeat(longitud - 4)));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 14, 129})
    void longitudesRechazadas(int longitud) {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> blocklist.validar("z".repeat(longitud))).getStatusCode().value());
    }

    @ParameterizedTest
    @ValueSource(strings = {"solo letras minusculas", "ESTA ES UNA FRASE MUY LARGA", "sin numero ni simbolo",
            "  espacios conservados  ", "mi entrenamiento tiene una historia muy larga", "日本語の長いパスフレーズを使います", "🔐🔑🏃🌞🌟🌈🎈🎉🎊🎵🎶🌺🌻🌼🌷"})
    void composicionRechazadaPeroEncoderConservaPasswordCompleta(String password) {
        assertThrows(ResponseStatusException.class, () -> blocklist.validar(password));
        String hash = encoder.encode(password);
        assertTrue(encoder.matches(password, hash));
        assertFalse(encoder.matches(password + "x", hash));
    }

    @ParameterizedTest
    @ValueSource(strings = {"passwordpassword", "123456789012345", "fittrack20262026", "fittrackfittrack"})
    void blocklistCompleta(String password) {
        assertThrows(ResponseStatusException.class, () -> blocklist.validar(password));
    }

    @Test
    void nfcRegistroYLogin() {
        String compuesto = "café con muchos caballos";
        var registro = new RegistroRequest(" TEST@EXAMPLE.COM ", "cafe\u0301 con muchos caballos");
        assertEquals(compuesto, registro.contrasena());
        usuario.setContrasenaHash(encoder.encode(registro.contrasena()));
        assertNotNull(entrar("cafe\u0301 con muchos caballos"));
        assertNotNull(entrar(compuesto));
    }

    @Test
    void cuentaCodePointsYNormalizaAntesDeLongitud() {
        assertDoesNotThrow(() -> blocklist.validar("Aa1" + "🔐".repeat(125)));
        assertThrows(ResponseStatusException.class, () -> blocklist.validar("Aa1" + "🔐".repeat(126)));
        assertThrows(ResponseStatusException.class, () -> blocklist.validar("e\u0301".repeat(14)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"minusculas12345!", "MAYUSCULAS12345!", "SinNumerosLargos!", "SinEspecial12345"})
    void exigeCadaCategoria(String password) {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> blocklist.validar(password)).getStatusCode().value());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ClaveSegura12345!", "ÉtéMuySeguro١٢٣!", "Aa1" + "🔐🔐🔐🔐🔐🔐🔐🔐🔐🔐🔐🔐",
            "Aa1abcdefghijkl ", "Aa1abcdefghijkl\u0301", "Aa1abcdefghijkl\n"})
    void simbolosYEspaciosDefinidos(String password) {
        if (password.contains("!") || password.contains("🔐")) assertDoesNotThrow(() -> blocklist.validar(password));
        else assertThrows(ResponseStatusException.class, () -> blocklist.validar(password));
    }

    @Test
    void nfcAntesDeComposicionYLongitud() {
        String descompuesta = "E\u0301teSeguro12345!";
        assertDoesNotThrow(() -> blocklist.validar(descompuesta));
        assertEquals("ÉteSeguro12345!", PasswordConfig.normalizar(descompuesta));
    }

    @Test
    void blocklistSigueAplicandoseTrasComposicion() {
        String bloqueada = "FraseSegura12345!";
        org.springframework.test.util.ReflectionTestUtils.setField(blocklist, "valores", Set.of(bloqueada));
        var error = assertThrows(ResponseStatusException.class, () -> blocklist.validar(bloqueada));
        assertTrue(error.getReason().contains("común"));
    }

    @Test
    void argonFormatoSaltYColumna() {
        String uno = encoder.encode(PASSWORD), dos = encoder.encode(PASSWORD);
        assertTrue(uno.startsWith("$argon2id$v=19$m=19456,t=2,p=1$"));
        assertNotEquals(uno, dos);
        assertEquals(16, Base64.getDecoder().decode(uno.split("\\$")[4]).length);
        assertEquals(32, Base64.getDecoder().decode(uno.split("\\$")[5]).length);
        assertTrue(uno.length() <= 255);
    }

    @Test
    void verificaPasswordCompletaSinTruncar() {
        String password = "🔐".repeat(127) + "a";
        usuario.setContrasenaHash(encoder.encode(password));
        assertNotNull(entrar(password));
        assertThrows(ResponseStatusException.class, () -> entrar("🔐".repeat(127) + "b"));
        assertThrows(ResponseStatusException.class, () -> entrar("🔐".repeat(127)));
    }

    @Test
    void noTrimNiCambioDeCaso() {
        String password = "  Una frase con espacios  ";
        usuario.setContrasenaHash(encoder.encode(password));
        assertNotNull(entrar(password));
        assertThrows(ResponseStatusException.class, () -> entrar(password.trim()));
        assertThrows(ResponseStatusException.class, () -> entrar(password.toLowerCase(Locale.ROOT)));
    }

    @Test
    void espaciosLegadosSiguenFuncionandoEnLoginPeroNoEnAlta() {
        usuario.setContrasenaHash(encoder.encode(" ".repeat(15)));
        assertThrows(ResponseStatusException.class, () -> blocklist.validar(" ".repeat(15)));
        assertNotNull(entrar(" ".repeat(15)));
    }

    @Test
    void bcryptMigraSoloTrasLoginPermitido() {
        String viejo = new BCryptPasswordEncoder().encode("clave antigua");
        usuario.setContrasenaHash(viejo);
        assertTrue(encoder.matches("clave antigua", viejo));
        assertThrows(ResponseStatusException.class, () -> entrar("incorrecta"));
        assertEquals(viejo, usuario.getContrasenaHash());
        usuario.setCorreoVerificado(false);
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> entrar("clave antigua")).getStatusCode().value());
        assertEquals(viejo, usuario.getContrasenaHash());
        verifyNoInteractions(sesiones);
        usuario.setCorreoVerificado(true);
        assertNotNull(entrar("clave antigua"));
        assertTrue(usuario.getContrasenaHash().startsWith("$argon2id$"));
        assertTrue(encoder.matches("clave antigua", usuario.getContrasenaHash()));
    }

    @Test
    void bcryptNuncaVerificaPrefijoDePasswordLarga() {
        String hash = new BCryptPasswordEncoder().encode("a".repeat(72));
        assertFalse(encoder.matches("a".repeat(73), hash));
    }

    @Test
    void falloIncrementaYExitoReinicia() {
        assertThrows(ResponseStatusException.class, () -> entrar("incorrecta"));
        assertEquals(1, usuario.getIntentosLoginFallidos());
        assertNotNull(usuario.getUltimoIntentoLoginFallido());
        entrar(PASSWORD);
        assertEquals(0, usuario.getIntentosLoginFallidos());
        assertNull(usuario.getBloqueadoHasta());
    }

    @Test
    void diezFallosBloqueanSinEstadoAdministrativo() {
        for (int i = 0; i < 10; i++) {
            var error = assertThrows(ResponseStatusException.class, () -> entrar("incorrecta"));
            assertEquals("Credenciales inválidas.", error.getReason());
        }
        assertEquals(10, usuario.getIntentosLoginFallidos());
        assertEquals(Duration.ofMinutes(15), Duration.between(usuario.getUltimoIntentoLoginFallido(), usuario.getBloqueadoHasta()));
        assertEquals(EstadoUsuario.ACTIVO, usuario.getEstado());
        assertThrows(ResponseStatusException.class, () -> entrar(PASSWORD));
        verifyNoInteractions(sesiones);
    }

    @Test
    void bloqueoExpiraYPermiteOtroIntento() {
        usuario.falloLogin(OffsetDateTime.now().minusMinutes(16), 1, Duration.ofMinutes(15));
        assertNotNull(entrar(PASSWORD));
        assertEquals(0, usuario.getIntentosLoginFallidos());
    }

    @Test
    void usuarioInexistenteVerificaDummy() {
        var spy = spy(encoder);
        var servicio = new LoginService(usuarios, sesiones, spy,
                new TokenService("TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF"), Duration.ofDays(30), 10, Duration.ofMinutes(15));
        assertThrows(ResponseStatusException.class, () -> servicio.login(new LoginRequest("no@example.com", PASSWORD, null)));
        verify(spy).matches(eq(PASSWORD), startsWith("$argon2id$"));
        verifyNoInteractions(sesiones);
    }

    @Test
    void logsControladosSinSecretos() {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(LoginService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start(); logger.addAppender(appender);
        try {
            assertThrows(ResponseStatusException.class, () -> entrar("password-secreto-fallido"));
            var respuesta = entrar(PASSWORD);
            String logs = appender.list.stream().map(ch.qos.logback.classic.spi.ILoggingEvent::getFormattedMessage)
                    .collect(java.util.stream.Collectors.joining());
            assertFalse(logs.contains(PASSWORD));
            assertFalse(logs.contains("password-secreto-fallido"));
            assertFalse(logs.contains(respuesta.accessToken()));
            assertFalse(logs.contains(respuesta.refreshToken()));
            assertFalse(logs.contains(usuario.getContrasenaHash()));
        } finally { logger.detachAppender(appender); appender.stop(); }
    }
}
