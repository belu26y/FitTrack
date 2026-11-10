package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VerificacionCorreoTests {
    private UsuarioRepository usuarios;
    private TokenVerificacionCorreoRepository repositorio;
    private CorreoService correo;
    private ApplicationEventPublisher eventos;
    private TokenService tokens;
    private VerificacionCorreoService servicio;
    private Usuario usuario;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        repositorio = mock(TokenVerificacionCorreoRepository.class);
        correo = mock(CorreoService.class);
        eventos = mock(ApplicationEventPublisher.class);
        tokens = new TokenService("TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF");
        servicio = new VerificacionCorreoService(usuarios, repositorio, tokens, correo, eventos,
                Duration.ofHours(24), Duration.ofSeconds(60));
        usuario = new Usuario(); usuario.setCorreo("test@example.com");
        when(usuarios.findByCorreo(usuario.getCorreo())).thenReturn(Optional.of(usuario));
        mvc = MockMvcBuilders.standaloneSetup(new UsuarioController(mock(UsuarioService.class), servicio)).build();
    }

    private TokenVerificacionCorreo prepararToken(String original, OffsetDateTime creacion, OffsetDateTime expiracion) {
        var token = new TokenVerificacionCorreo(usuario, tokens.hashRefresh(original), creacion, expiracion);
        when(repositorio.findCorreoByHash(token.getTokenHash())).thenReturn(Optional.of(usuario.getCorreo()));
        when(repositorio.findByUsuarioOrderByFechaCreacionDesc(usuario)).thenReturn(List.of(token));
        return token;
    }

    private VerificacionCorreoService.Envio capturarEnvio() {
        var captor = ArgumentCaptor.forClass(Object.class);
        verify(eventos).publishEvent(captor.capture());
        return (VerificacionCorreoService.Envio) captor.getValue();
    }

    @Test
    void registroPersisteHashYEnviaTrasCommit() throws Exception {
        var roles = mock(RolRepository.class);
        Rol rol = new Rol(); rol.setNombre("USUARIO");
        when(roles.findByNombre("USUARIO")).thenReturn(Optional.of(rol));
        when(usuarios.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var registro = new UsuarioService(usuarios, roles, new PasswordConfig().passwordEncoder(), new PasswordBlocklistService(), servicio);
        var respuesta = registro.registrar(new RegistroRequest(usuario.getCorreo(), "Caballos azules corren lejos1!"));
        assertFalse(respuesta.correoVerificado());
        var captor = ArgumentCaptor.forClass(TokenVerificacionCorreo.class);
        verify(repositorio).save(captor.capture());
        var envio = capturarEnvio();
        var token = captor.getValue();
        assertEquals(32, Base64.getUrlDecoder().decode(envio.token()).length);
        assertEquals(43, envio.token().length());
        assertEquals(tokens.hashRefresh(envio.token()), token.getTokenHash());
        assertTrue(token.getTokenHash().matches("[0-9a-f]{64}"));
        assertNotEquals(envio.token(), token.getTokenHash());
        assertEquals(Duration.ofHours(24), Duration.between(token.getFechaCreacion(), token.getFechaExpiracion()));
        assertFalse(token.getUsuario().isCorreoVerificado());
        assertTrue(token.getUsuario().getContrasenaHash().startsWith("$argon2id$"));
        verifyNoInteractions(correo);
        servicio.enviar(envio);
        verify(correo).enviarVerificacionCorreo(envio.correo(), envio.token(), envio.expiracion());
        assertFalse(envio.toString().contains(envio.token()));
    }

    @Test
    void tokenValidoVerificaYMarcaUtilizacionUnaVez() throws Exception {
        String original = tokens.refreshToken();
        var token = prepararToken(original, OffsetDateTime.now().minusMinutes(1), OffsetDateTime.now().plusHours(23));
        mvc.perform(post("/api/v1/usuarios/verificar-correo").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + original + "\"}")).andExpect(status().isOk());
        assertTrue(usuario.isCorreoVerificado());
        assertNotNull(token.getFechaUtilizacion());
        assertThrows(ResponseStatusException.class, () -> servicio.verificar(original));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ausente", "expirado", "invalidado", "utilizado"})
    void tokenNoValido400(String caso) throws Exception {
        String original = tokens.refreshToken();
        if (!caso.equals("ausente")) {
            var token = prepararToken(original, OffsetDateTime.now().minusDays(2),
                    caso.equals("expirado") ? OffsetDateTime.now().minusSeconds(1) : OffsetDateTime.now().plusHours(1));
            if (caso.equals("invalidado")) token.invalidar(OffsetDateTime.now());
            if (caso.equals("utilizado")) token.utilizar(OffsetDateTime.now());
        }
        mvc.perform(post("/api/v1/usuarios/verificar-correo").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + original + "\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Token inválido o expirado."));
        assertFalse(usuario.isCorreoVerificado());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "corto", "a a", "a"})
    void formatoTokenRechazado(String original) throws Exception {
        mvc.perform(post("/api/v1/usuarios/verificar-correo").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + original + "\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(repositorio);
    }

    @Test
    void reenvioInvalidaAnteriorYGeneraNuevo() {
        String original = tokens.refreshToken();
        var anterior = prepararToken(original, OffsetDateTime.now().minusMinutes(2), OffsetDateTime.now().plusHours(1));
        servicio.reenviar(usuario.getCorreo());
        assertNotNull(anterior.getFechaInvalidacion());
        var captor = ArgumentCaptor.forClass(TokenVerificacionCorreo.class);
        verify(repositorio).save(captor.capture());
        assertNotEquals(anterior.getTokenHash(), captor.getValue().getTokenHash());
        assertNotEquals(original, capturarEnvio().token());
    }

    @Test
    void cooldownNoGeneraNiInvalida() {
        var anterior = prepararToken(tokens.refreshToken(), OffsetDateTime.now().minusSeconds(30), OffsetDateTime.now().plusHours(1));
        servicio.reenviar(usuario.getCorreo());
        verify(repositorio, never()).save(any());
        verifyNoInteractions(eventos, correo);
        assertNull(anterior.getFechaInvalidacion());
    }

    @Test
    void reenvioGenericoParaAusentePendienteVerificadoYCooldown() throws Exception {
        String respuesta = reenviar("no@example.com");
        assertEquals(respuesta, reenviar(usuario.getCorreo()));
        reset(eventos);
        usuario.setCorreoVerificado(true);
        assertEquals(respuesta, reenviar(usuario.getCorreo()));
        usuario.setCorreoVerificado(false);
        prepararToken(tokens.refreshToken(), OffsetDateTime.now(), OffsetDateTime.now().plusHours(1));
        assertEquals(respuesta, reenviar(usuario.getCorreo()));
        verifyNoInteractions(eventos);
    }

    private String reenviar(String direccion) throws Exception {
        return mvc.perform(post("/api/v1/usuarios/reenviar-verificacion").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"" + direccion + "\"}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void smtpFallidoConservaCuentaYNoFiltraSecretos() {
        servicio.crear(usuario, OffsetDateTime.now());
        var envio = capturarEnvio();
        doThrow(new MailSendException("secreto " + envio.token())).when(correo).enviarVerificacionCorreo(anyString(), anyString(), any());
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(VerificacionCorreoService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start(); logger.addAppender(appender);
        try {
            assertDoesNotThrow(() -> servicio.enviar(envio));
            assertFalse(usuario.isCorreoVerificado());
            verify(usuarios, never()).delete(any());
            String logs = appender.list.stream().map(ch.qos.logback.classic.spi.ILoggingEvent::getFormattedMessage)
                    .collect(java.util.stream.Collectors.joining());
            assertFalse(logs.contains(envio.token()));
            assertFalse(logs.contains(tokens.hashRefresh(envio.token())));
            assertTrue(appender.list.stream().allMatch(e -> e.getThrowableProxy() == null));
        } finally { logger.detachAppender(appender); appender.stop(); }
    }

    @Test
    void envioRealDelEventoSoloTrasCommit() {
        var manager = new TestTransactionManager();
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.register(TxConfig.class);
            context.registerBean("transactionManager", TestTransactionManager.class, () -> manager);
            context.registerBean(VerificacionCorreoService.class, () -> new VerificacionCorreoService(
                    usuarios, repositorio, tokens, correo, context, Duration.ofHours(24), Duration.ofSeconds(60)));
            context.refresh();
            var proxy = context.getBean(VerificacionCorreoService.class);
            var template = new org.springframework.transaction.support.TransactionTemplate(manager);
            template.executeWithoutResult(status -> {
                proxy.crear(usuario, OffsetDateTime.now());
                verifyNoInteractions(correo);
                status.setRollbackOnly();
            });
            verifyNoInteractions(correo);
            doAnswer(invocation -> { assertTrue(manager.committed); return null; })
                    .when(correo).enviarVerificacionCorreo(anyString(), anyString(), any());
            template.executeWithoutResult(status -> {
                proxy.crear(usuario, OffsetDateTime.now());
                verifyNoInteractions(correo);
            });
            verify(correo).enviarVerificacionCorreo(eq(usuario.getCorreo()), anyString(), any());
        }
    }

    @Test
    void falloLoginConfirmaContadorPeroFalloDePersistenciaRevierte() {
        var manager = new TestTransactionManager();
        var sesiones = mock(SesionUsuarioRepository.class);
        var encoder = new PasswordConfig().passwordEncoder();
        usuario.setContrasenaHash(encoder.encode("caballos azules corren lejos"));
        usuario.setCorreoVerificado(true);
        usuario.setRol(new Rol()); usuario.getRol().setNombre("USUARIO");
        org.springframework.test.util.ReflectionTestUtils.setField(usuario, "idUsuario", 1L);
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.register(TxConfig.class);
            context.registerBean("transactionManager", TestTransactionManager.class, () -> manager);
            context.registerBean(LoginService.class, () -> new LoginService(usuarios, sesiones, encoder, tokens,
                    Duration.ofDays(30), 10, Duration.ofMinutes(15)));
            context.refresh();
            var proxy = context.getBean(LoginService.class);
            assertThrows(ResponseStatusException.class, () -> proxy.login(new LoginRequest(usuario.getCorreo(), "incorrecta", null)));
            assertTrue(manager.committed);
            assertFalse(manager.rolledBack);
            assertEquals(1, usuario.getIntentosLoginFallidos());
            when(sesiones.saveAndFlush(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("fallo simulado"));
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                    () -> proxy.login(new LoginRequest(usuario.getCorreo(), "caballos azules corren lejos", null)));
            assertTrue(manager.rolledBack);
        }
    }

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    @org.springframework.transaction.annotation.EnableTransactionManagement
    static class TxConfig {}

    static class TestTransactionManager extends org.springframework.transaction.support.AbstractPlatformTransactionManager {
        boolean committed;
        boolean rolledBack;
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) {
            committed = false; rolledBack = false;
        }
        @Override protected void doCommit(org.springframework.transaction.support.DefaultTransactionStatus status) { committed = true; }
        @Override protected void doRollback(org.springframework.transaction.support.DefaultTransactionStatus status) { rolledBack = true; }
    }

    @Test
    void configuracionPositiva() {
        assertThrows(IllegalArgumentException.class, () -> new VerificacionCorreoService(usuarios, repositorio, tokens, correo,
                eventos, Duration.ZERO, Duration.ofSeconds(60)));
        assertThrows(IllegalArgumentException.class, () -> new VerificacionCorreoService(usuarios, repositorio, tokens, correo,
                eventos, Duration.ofHours(24), Duration.ZERO));
    }
}
