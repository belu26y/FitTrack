package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RecuperacionContrasenaTests {
    private UsuarioRepository usuarios;
    private TokenRecuperacionContrasenaRepository repositorio;
    private SesionUsuarioRepository sesiones;
    private CorreoService correo;
    private ApplicationEventPublisher eventos;
    private TokenService tokens;
    private RecuperacionContrasenaService servicio;
    private Usuario usuario;
    private MockMvc mvc;
    private final String password = "Caballos azules corren lejos1!";
    private final org.springframework.security.crypto.password.PasswordEncoder encoder = new PasswordConfig().passwordEncoder();

    @BeforeEach void preparar() throws Exception {
        usuarios = mock(UsuarioRepository.class); repositorio = mock(TokenRecuperacionContrasenaRepository.class);
        sesiones = mock(SesionUsuarioRepository.class); correo = mock(CorreoService.class);
        eventos = mock(ApplicationEventPublisher.class);
        tokens = new TokenService("TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF");
        servicio = crear(eventos, Duration.ofMinutes(30), Duration.ofSeconds(60));
        usuario = new Usuario(); usuario.setCorreo("test@example.com"); usuario.setContrasenaHash("hash-anterior-ficticio");
        when(usuarios.findByCorreo(usuario.getCorreo())).thenReturn(Optional.of(usuario));
        mvc = MockMvcBuilders.standaloneSetup(new RecuperacionContrasenaController(servicio)).build();
    }
    private RecuperacionContrasenaService crear(ApplicationEventPublisher publisher, Duration duracion, Duration cooldown) throws Exception {
        return new RecuperacionContrasenaService(usuarios, repositorio, sesiones, tokens, encoder,
                new PasswordBlocklistService(), publisher, correo, Runnable::run, duracion, cooldown);
    }
    private TokenRecuperacionContrasena token(String original, OffsetDateTime creacion, OffsetDateTime expiracion) {
        var token = new TokenRecuperacionContrasena(usuario, tokens.hashRefresh(original), creacion, expiracion);
        when(repositorio.findCorreoByHash(token.getTokenHash())).thenReturn(Optional.of(usuario.getCorreo()));
        when(repositorio.findByUsuarioOrderByFechaCreacionDesc(usuario)).thenReturn(List.of(token));
        return token;
    }
    private String solicitar(String direccion) throws Exception {
        return mvc.perform(post("/api/v1/usuarios/contrasena/recuperacion/solicitar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"" + direccion + "\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
    @Test void solicitudLocalGeneraSoloHashAleatorioYEventoProtegido() throws Exception {
        solicitar(" TEST@EXAMPLE.COM ");
        var captor = ArgumentCaptor.forClass(TokenRecuperacionContrasena.class);
        verify(repositorio).save(captor.capture());
        var evento = ArgumentCaptor.forClass(Object.class); verify(eventos).publishEvent(evento.capture());
        var envio = (RecuperacionContrasenaService.Envio) evento.getValue();
        assertTrue(envio.token().matches("[A-Za-z0-9_-]{43}"));
        assertEquals(32, Base64.getUrlDecoder().decode(envio.token()).length);
        assertNotEquals(envio.token(), tokens.refreshToken());
        assertEquals(tokens.hashRefresh(envio.token()), captor.getValue().getTokenHash());
        assertTrue(captor.getValue().getTokenHash().matches("[0-9a-f]{64}"));
        assertNotEquals(envio.token(), captor.getValue().getTokenHash());
        assertEquals(Duration.ofMinutes(30), Duration.between(captor.getValue().getFechaCreacion(), envio.expiracion()));
        assertFalse(envio.toString().contains(envio.token()));
        verifyNoInteractions(correo);
        servicio.enviar(envio);
        verify(correo).enviarRecuperacionContrasena(usuario.getCorreo(), envio.token(), envio.expiracion());
    }
    @Test void respuestaIdenticaLocalAusenteGoogleVerificadoYCooldown() throws Exception {
        String respuesta = solicitar(usuario.getCorreo());
        assertTrue(respuesta.contains("\"esperaSegundos\":60"));
        clearInvocations(repositorio, eventos);
        assertEquals(respuesta, solicitar("ausente@example.com"));
        verifyNoInteractions(repositorio, eventos);
        usuario.setContrasenaHash(null);
        assertEquals(respuesta, solicitar(usuario.getCorreo()));
        verifyNoInteractions(repositorio, eventos);
        usuario.setContrasenaHash("hash-ficticio"); usuario.setCorreoVerificado(true);
        token(tokens.refreshToken(), OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(30));
        assertEquals(respuesta, solicitar(usuario.getCorreo()));
        verify(repositorio, never()).save(any()); verifyNoInteractions(eventos);
    }
    @Test void nuevaSolicitudInvalidaAnteriorFueraDeCooldown() {
        var anterior = token(tokens.refreshToken(), OffsetDateTime.now().minusMinutes(2), OffsetDateTime.now().plusMinutes(20));
        servicio.solicitar(usuario.getCorreo());
        assertNotNull(anterior.getFechaInvalidacion()); verify(repositorio).save(any());
    }
    @Test void cooldownConservaToken() {
        var anterior = token(tokens.refreshToken(), OffsetDateTime.now().minusSeconds(10), OffsetDateTime.now().plusMinutes(20));
        servicio.solicitar(usuario.getCorreo());
        assertNull(anterior.getFechaInvalidacion()); verify(repositorio, never()).save(any()); verifyNoInteractions(eventos);
    }
    @ParameterizedTest @ValueSource(strings = {"ausente", "expirado", "utilizado", "invalidado", "google"})
    void rechazaTokenSinRevelarMotivo(String caso) throws Exception {
        String original = tokens.refreshToken();
        if (!caso.equals("ausente")) {
            var t = token(original, OffsetDateTime.now().minusHours(1),
                    caso.equals("expirado") ? OffsetDateTime.now().minusSeconds(1) : OffsetDateTime.now().plusMinutes(10));
            if (caso.equals("utilizado")) t.utilizar(OffsetDateTime.now());
            if (caso.equals("invalidado")) t.invalidar(OffsetDateTime.now());
            if (caso.equals("google")) usuario.setContrasenaHash(null);
        }
        mvc.perform(post("/api/v1/usuarios/contrasena/recuperacion/restablecer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + original + "\",\"nuevaContrasena\":\"" + password + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Token inválido o expirado."));
        verifyNoInteractions(sesiones, eventos);
    }
    @ParameterizedTest @ValueSource(strings = {"", "corto", "a a"})
    void formatoInvalidoNoConsultaBase(String original) {
        assertThrows(ResponseStatusException.class, () -> servicio.restablecer(new RestablecimientoRequest(original, password)));
        verifyNoInteractions(repositorio, sesiones, eventos);
    }
    @ParameterizedTest @ValueSource(strings = {"corta", "passwordpassword", "larga"})
    void passwordInvalidaNoConsumeToken(String caso) {
        String original = tokens.refreshToken();
        var t = token(original, OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusMinutes(20));
        String invalida = caso.equals("larga") ? "x".repeat(129) : caso;
        assertThrows(ResponseStatusException.class, () -> servicio.restablecer(new RestablecimientoRequest(original, invalida)));
        assertNull(t.getFechaUtilizacion()); assertEquals("hash-anterior-ficticio", usuario.getContrasenaHash());
        verifyNoInteractions(sesiones, eventos);
    }
    @ParameterizedTest
    @ValueSource(strings = {"minusculas12345!", "MAYUSCULAS12345!", "SinNumerosLargos!", "SinEspecial12345"})
    void endpointRestablecimientoRechazaComposicionSinConsumirToken(String clave) throws Exception {
        String original = tokens.refreshToken();
        var t = token(original, OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusMinutes(20));
        mvc.perform(post("/api/v1/usuarios/contrasena/recuperacion/restablecer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + original + "\",\"nuevaContrasena\":\"" + clave + "\"}"))
                .andExpect(status().isBadRequest());
        assertNull(t.getFechaUtilizacion());
        assertEquals("hash-anterior-ficticio", usuario.getContrasenaHash());
        verifyNoInteractions(sesiones, eventos);
    }

    @Test void restableceArgonNfcUsoUnicoRevocaSinCrearSesionNiTokens() throws Exception {
        String original = tokens.refreshToken();
        var t = token(original, OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusMinutes(20));
        var otro = new TokenRecuperacionContrasena(usuario, tokens.hashRefresh(tokens.refreshToken()),
                OffsetDateTime.now().minusMinutes(2), OffsetDateTime.now().plusMinutes(10));
        when(repositorio.findByUsuarioOrderByFechaCreacionDesc(usuario)).thenReturn(List.of(t, otro));
        String nueva = "Cafe\u0301 y montañas muy lejanas1!";
        mvc.perform(post("/api/v1/usuarios/contrasena/recuperacion/restablecer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + original + "\",\"nuevaContrasena\":\"" + nueva + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist()).andExpect(jsonPath("$.mensaje").exists());
        assertTrue(usuario.getContrasenaHash().startsWith("$argon2id$")); assertTrue(encoder.matches(nueva, usuario.getContrasenaHash()));
        assertNotNull(t.getFechaUtilizacion()); assertNotNull(otro.getFechaInvalidacion());
        verify(sesiones).revocarActivas(eq(usuario), eq(t.getFechaUtilizacion()));
        verify(sesiones, never()).save(any()); verify(sesiones, never()).saveAndFlush(any());
        assertThrows(ResponseStatusException.class, () -> servicio.restablecer(new RestablecimientoRequest(original, password)));
        var evento = ArgumentCaptor.forClass(Object.class); verify(eventos).publishEvent(evento.capture());
        assertInstanceOf(RecuperacionContrasenaService.Notificacion.class, evento.getValue()); verifyNoInteractions(correo);
    }
    @Test void correoSoloTrasCommitYFalloNotificacionNoRevierte() throws Exception {
        var manager = new VerificacionCorreoTests.TestTransactionManager();
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.register(VerificacionCorreoTests.TxConfig.class);
            context.registerBean("transactionManager", VerificacionCorreoTests.TestTransactionManager.class, () -> manager);
            context.registerBean(RecuperacionContrasenaService.class, () -> {
                try { return crear(context, Duration.ofMinutes(30), Duration.ofSeconds(60)); }
                catch (Exception e) { throw new IllegalStateException(e); }
            });
            context.refresh();
            var proxy = context.getBean(RecuperacionContrasenaService.class);
            var template = new org.springframework.transaction.support.TransactionTemplate(manager);
            var directo = crear(context, Duration.ofMinutes(30), Duration.ofSeconds(60));
            template.executeWithoutResult(status -> { directo.solicitar(usuario.getCorreo()); verifyNoInteractions(correo); status.setRollbackOnly(); });
            verifyNoInteractions(correo);
            template.executeWithoutResult(status -> { directo.solicitar(usuario.getCorreo()); verifyNoInteractions(correo); });
            verify(correo).enviarRecuperacionContrasena(eq(usuario.getCorreo()), anyString(), any());
            clearInvocations(correo);
            String original = tokens.refreshToken();
            token(original, OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusMinutes(20));
            doAnswer(i -> { assertTrue(manager.committed); throw new org.springframework.mail.MailSendException("fallo simulado"); })
                    .when(correo).enviarContrasenaModificada(anyString());
            assertDoesNotThrow(() -> proxy.restablecer(new RestablecimientoRequest(original, password)));
            assertTrue(manager.committed); verify(correo).enviarContrasenaModificada(usuario.getCorreo());
        }
    }
    @Test void falloCorreoNoFiltraContenido() {
        String original = tokens.refreshToken();
        doThrow(new IllegalStateException(original)).when(correo).enviarRecuperacionContrasena(anyString(), anyString(), any());
        doThrow(new IllegalStateException(password)).when(correo).enviarContrasenaModificada(anyString());
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(RecuperacionContrasenaService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start(); logger.addAppender(appender);
        try {
            assertDoesNotThrow(() -> servicio.enviar(new RecuperacionContrasenaService.Envio(usuario.getCorreo(), original, OffsetDateTime.now())));
            assertDoesNotThrow(() -> servicio.notificar(new RecuperacionContrasenaService.Notificacion(usuario.getCorreo())));
            assertEquals(2, appender.list.size());
            for (var log : appender.list) {
                assertFalse(log.getFormattedMessage().contains(original)); assertFalse(log.getFormattedMessage().contains(password));
                assertNull(log.getThrowableProxy());
            }
        } finally { logger.detachAppender(appender); appender.stop(); }
    }
    @Test void duracionesInvalidasRechazadas() {
        assertThrows(IllegalArgumentException.class, () -> crear(eventos, Duration.ZERO, Duration.ofSeconds(60)));
        assertThrows(IllegalArgumentException.class, () -> crear(eventos, Duration.ofMinutes(30), Duration.ZERO));
    }
    @Test void correoEncoladoNoBloqueaRespuestaYSaturacionNoFalla() throws Exception {
        var trabajos = new ArrayList<Runnable>();
        var encolado = new RecuperacionContrasenaService(usuarios, repositorio, sesiones, tokens, encoder,
                new PasswordBlocklistService(), eventos, correo, trabajos::add, Duration.ofMinutes(30), Duration.ofSeconds(60));
        var envio = new RecuperacionContrasenaService.Envio(usuario.getCorreo(), tokens.refreshToken(), OffsetDateTime.now().plusMinutes(30));
        encolado.enviar(envio);
        verifyNoInteractions(correo); assertEquals(1, trabajos.size());
        trabajos.getFirst().run();
        verify(correo).enviarRecuperacionContrasena(envio.correo(), envio.token(), envio.expiracion());
        var saturado = new RecuperacionContrasenaService(usuarios, repositorio, sesiones, tokens, encoder,
                new PasswordBlocklistService(), eventos, correo,
                tarea -> { throw new org.springframework.core.task.TaskRejectedException("cola llena"); },
                Duration.ofMinutes(30), Duration.ofSeconds(60));
        assertDoesNotThrow(() -> saturado.enviar(envio));
        assertDoesNotThrow(() -> saturado.notificar(new RecuperacionContrasenaService.Notificacion(usuario.getCorreo())));
    }
    @ParameterizedTest @ValueSource(ints = {15, 128})
    void limitesCuentanPuntosDeCodigo(int longitud) {
        String original = tokens.refreshToken();
        token(original, OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusMinutes(20));
        String nueva = "Aa1" + "\uD83C\uDF08".repeat(longitud - 3);
        servicio.restablecer(new RestablecimientoRequest(original, nueva));
        assertTrue(encoder.matches(nueva, usuario.getContrasenaHash()));
    }
    @Test void falloPersistenciaRevierteYNoPublicaNotificacion() throws Exception {
        String original = tokens.refreshToken();
        token(original, OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusMinutes(20));
        when(sesiones.revocarActivas(any(), any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("fallo simulado"));
        var manager = new VerificacionCorreoTests.TestTransactionManager();
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.register(VerificacionCorreoTests.TxConfig.class);
            context.registerBean("transactionManager", VerificacionCorreoTests.TestTransactionManager.class, () -> manager);
            context.registerBean(RecuperacionContrasenaService.class, () -> {
                try { return crear(context, Duration.ofMinutes(30), Duration.ofSeconds(60)); }
                catch (Exception e) { throw new IllegalStateException(e); }
            });
            context.refresh();
            assertThrows(org.springframework.dao.DataAccessResourceFailureException.class,
                    () -> context.getBean(RecuperacionContrasenaService.class).restablecer(new RestablecimientoRequest(original, password)));
            assertTrue(manager.rolledBack); assertFalse(manager.committed); verifyNoInteractions(correo, eventos);
        }
    }
}
