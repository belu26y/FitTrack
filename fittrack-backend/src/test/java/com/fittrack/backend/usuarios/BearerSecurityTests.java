package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.*;
import jakarta.servlet.Filter;
import com.fittrack.backend.perfiles.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(BearerSecurityTests.Config.class)
@WebAppConfiguration
class BearerSecurityTests {
    static final String KEY = "TEST-ONLY-FICTITIOUS-KEY-0123456789-ABCDEF";
    @Configuration @EnableWebMvc @EnableWebSecurity
    @Import({SecurityConfig.class, MeController.class, Probe.class, LoginController.class, OrigenSolicitud.class,
            UsuarioController.class, SesionController.class, GoogleLoginController.class, PerfilController.class})
    static class Config {
        @Bean RegistroActividad actividad() { return mock(RegistroActividad.class); }
        @Bean TokenService tokens() { return new TokenService(KEY); }
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean SesionUsuarioRepository sessionRows() { return mock(SesionUsuarioRepository.class); }
        @Bean AccessService access(TokenService t, UsuarioRepository u, SesionUsuarioRepository s) { return new AccessService(t, u, s); }
        @Bean LimitesAcceso limites() { return mock(LimitesAcceso.class); }
        @Bean GoogleLoginService google() { return mock(GoogleLoginService.class); }
        @Bean UsuarioService registro() { return mock(UsuarioService.class); }
        @Bean VerificacionCorreoService correo() { return mock(VerificacionCorreoService.class); }
        @Bean PerfilService perfiles() { return mock(PerfilService.class); }
        @Bean SesionService sesiones() { return mock(SesionService.class); }
    }
    @RestController
    static class Probe {
        @RequestMapping("/error") org.springframework.http.ResponseEntity<Void> error(jakarta.servlet.http.HttpServletRequest request) {
            return org.springframework.http.ResponseEntity.status((Integer) request.getAttribute(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE)).build();
        }
        @GetMapping("/prueba-authorities") String authorities(Authentication auth) {
            return auth.getAuthorities().iterator().next().getAuthority();
        }
        @GetMapping("/prueba-denegada") void denegada() {
            throw new org.springframework.security.access.AccessDeniedException("privado");
        }
    }
    @org.springframework.beans.factory.annotation.Autowired WebApplicationContext context;
    MockMvc mvc;
    Usuario usuario;
    TokenService tokens;
    UsuarioRepository usuarios;

    @BeforeEach void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
        tokens = context.getBean(TokenService.class);
        usuarios = context.getBean(UsuarioRepository.class);
        reset(usuarios);
        usuario = new Usuario();
        ReflectionTestUtils.setField(usuario, "idUsuario", 7L);
        usuario.setCorreo("persona@ejemplo.com");
        usuario.setCorreoVerificado(true);
        var rol = new Rol(); rol.setNombre("USUARIO"); usuario.setRol(rol);
        when(usuarios.findById(7L)).thenReturn(Optional.of(usuario));
        when(context.getBean(SesionUsuarioRepository.class)
                .existsByIdSesionAndUsuario_IdUsuarioAndFechaRevocacionIsNullAndFechaExpiracionAfter(eq(1L),eq(7L),any()))
                .thenReturn(true);
    }
    String bearer() { return "Bearer " + tokens.accessToken(usuario, 1L, Instant.now()); }

    @Test void vincularGoogleExigeBearerYUsaSuIdentidad() throws Exception {
        var ruta = "/api/v1/usuarios/google/vincular";
        var json = "{\"idToken\":\"test-token\",\"contrasena\":\"test-password\"}";
        mvc.perform(post(ruta).contentType("application/json").content(json)).andExpect(status().isUnauthorized());
        var google = context.getBean(GoogleLoginService.class);
        verifyNoInteractions(google);
        mvc.perform(post(ruta).header("Authorization", bearer()).contentType("application/json").content(json))
                .andExpect(status().isNoContent());
        verify(google).vincular(new LoginResponse.UsuarioResumen(7L, usuario.getCorreo(), "USUARIO"),
                "test-password", "test-token");
    }

    @Test void elPerfilWebExigeGeneroSinCambiarElContratoMovil() throws Exception {
        var ruta = "/api/v1/perfil";
        var web = ruta + "/web";
        var json = """
                {"nombre":"Ana","fechaNacimiento":"1995-06-15"}
                """.strip();
        var perfiles = context.getBean(PerfilService.class);
        clearInvocations(perfiles);
        mvc.perform(put(web).contentType("application/json").content(json))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(web).header("Authorization", bearer()).contentType("application/json").content(json))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Selecciona Hombre o Mujer."));
        for (String genero : List.of("NO_ESPECIFICADO", "NO_BINARIO", "OTRO", "INVALIDO")) {
            var cuerpo = json.substring(0, json.length() - 1) + ",\"genero\":\"" + genero + "\"}";
            mvc.perform(put(web).header("Authorization", bearer()).contentType("application/json").content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(perfiles);

        var identidad = new LoginResponse.UsuarioResumen(7L, usuario.getCorreo(), "USUARIO");
        for (String genero : Arrays.asList(null, "NO_BINARIO", "HOMBRE", "MUJER")) {
            var cuerpo = genero == null ? json : json.substring(0, json.length() - 1) + ",\"genero\":\"" + genero + "\"}";
            mvc.perform(put("HOMBRE".equals(genero) || "MUJER".equals(genero) ? web : ruta)
                    .header("Authorization", bearer()).contentType("application/json").content(cuerpo))
                    .andExpect(status().isOk());
            verify(perfiles).guardar(eq(identidad), argThat(r -> Objects.equals(r.genero(), genero)));
        }
    }

    @Test void despachoInternoConservaElErrorSinAbrirRutas() throws Exception {
        for (int status : List.of(400,404,500)) {
            mvc.perform(get("/error").with(request -> {
                request.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);
                request.setAttribute(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE,status);
                return request;
            })).andExpect(status().is(status)).andExpect(header().doesNotExist("WWW-Authenticate"));
        }
        mvc.perform(get("/error")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/rutinas/propuestas-ia/jornada")).andExpect(status().isUnauthorized());
    }

    @Test void sinCredenciales() throws Exception {
        for (String ruta : List.of("/api/v1/usuarios/me", "/api/v1/ml/salud", "/desconocida"))
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized())
                    .andExpect(content().contentType("application/problem+json;charset=UTF-8"))
                    .andExpect(jsonPath("$.detail").value("Autenticación requerida."));
    }
    @Test void identidadSeguraYStateless() throws Exception {
        var result = mvc.perform(get("/api/v1/usuarios/me?idUsuario=99&correo=otro@ejemplo.com")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idUsuario").value(7))
                .andExpect(jsonPath("$.correo").value("persona@ejemplo.com"))
                .andExpect(jsonPath("$.rol").value("USUARIO"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.contrasenaHash").doesNotExist())
                .andExpect(header().doesNotExist("Set-Cookie")).andReturn();
        assertNull(result.getRequest().getSession(false));
        mvc.perform(get("/api/v1/usuarios/me")).andExpect(status().isUnauthorized());
    }
    @Test void authoritiesY403() throws Exception {
        mvc.perform(get("/prueba-authorities").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(content().string("ROLE_USUARIO"));
        mvc.perform(get("/prueba-denegada").header("Authorization", bearer()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.detail").value("Acceso denegado."));
    }
    @Test void tokensInvalidos() throws Exception {
        for (String header : List.of("Bearer", "Bearer ", "Bearer mal", "Basic abc", "Bearer a.b.c",
                "Bearer " + tokens.accessToken(usuario, 1L, Instant.now().minusSeconds(901)),
                "Bearer " + new TokenService(KEY + "OTRA").accessToken(usuario, 1L, Instant.now())))
            mvc.perform(get("/api/v1/usuarios/me").header("Authorization", header))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Autenticación requerida."));
        mvc.perform(get("/api/v1/usuarios/me").header("Authorization", bearer(), bearer()))
                .andExpect(status().isUnauthorized());
    }
    @Test void claimsObligatorios() throws Exception {
        var encoder = org.springframework.security.oauth2.jwt.NimbusJwtEncoder.withSecretKey(
                new javax.crypto.spec.SecretKeySpec(KEY.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"))
                .algorithm(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
        var ahora = Instant.now();
        for (String omitido : List.of("sub", "correo", "rol", "iat", "exp", "jti")) {
            var claims = new HashMap<String, Object>();
            claims.put("sub", "7"); claims.put("correo", usuario.getCorreo()); claims.put("rol", "USUARIO");
            claims.put("iat", ahora); claims.put("exp", ahora.plusSeconds(900)); claims.put("jti", "ficticio");
            claims.remove(omitido);
            var set = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder().claims(c -> c.putAll(claims)).build();
            var jwt = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
                    org.springframework.security.oauth2.jwt.JwsHeader.with(
                            org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(), set)).getTokenValue();
            rechazado("Bearer " + jwt);
        }
    }
    @Test void estadoActual() throws Exception {
        String header = bearer();
        usuario.setCorreoVerificado(false); rechazado(header);
        usuario.setCorreoVerificado(true); usuario.setEstado(EstadoUsuario.INACTIVO); rechazado(header);
        usuario.setEstado(EstadoUsuario.BLOQUEADO); rechazado(header);
        usuario.setEstado(EstadoUsuario.ACTIVO); usuario.getRol().setActivo(false); rechazado(header);
        usuario.getRol().setActivo(true); usuario.getRol().setNombre("ADMIN"); rechazado(header);
        usuario.getRol().setNombre("USUARIO"); usuario.falloLogin(OffsetDateTime.now(), 1, Duration.ofMinutes(15)); rechazado(header);
        usuario.reiniciarIntentos(); usuario.setRol(null); rechazado(header);
        when(usuarios.findById(7L)).thenReturn(Optional.empty()); rechazado(header);
    }
    void rechazado(String header) throws Exception {
        mvc.perform(get("/api/v1/usuarios/me").header("Authorization", header)).andExpect(status().isUnauthorized());
    }
    @Test void endpointsPublicosAtraviesanCadena() throws Exception {
        mvc.perform(post("/api/v1/usuarios/login").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/usuarios/registro").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/usuarios/token/refresh").contentType("application/json")
                .content("{\"refreshToken\":\"ficticio\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/usuarios/logout").contentType("application/json")
                .content("{\"refreshToken\":\"ficticio\"}")).andExpect(status().isNoContent());
        verify(context.getBean(SesionService.class)).logout(new RefreshTokenRequest("ficticio"));
    }
    @Test void cors() throws Exception {
        mvc.perform(options("/api/v1/usuarios/me").header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "Authorization,Content-Type,Accept"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(options("/api/v1/usuarios/me").header("Origin", "https://ajeno.example")
                .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
    @Test void corsConfiguradoSinComodines() {
        var config = new SecurityConfig();
        assertNotNull(config.corsConfigurationSource("https://frontend.example,http://localhost:5173"));
        for (String origin : List.of("*", "https://*.example", "null", "https://frontend.example/path", ""))
            assertThrows(IllegalArgumentException.class, () -> config.corsConfigurationSource(origin));
    }
}
