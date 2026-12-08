package com.fittrack.backend.usuarios;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;

@Configuration
@org.springframework.boot.autoconfigure.ImportAutoConfiguration(exclude =
        org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class)
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccessService access,
                                            UrlBasedCorsConfigurationSource cors, RegistroActividad actividad) throws Exception {
        return http.cors(c -> c.configurationSource(cors))
                // No hay credenciales automáticas del navegador: Bearer y refresh JSON exclusivamente.
                .csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .formLogin(c -> c.disable()).httpBasic(c -> c.disable()).logout(c -> c.disable())
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> error(res, 401))
                        .accessDeniedHandler((req, res, ex) -> {
                            if (req.getRequestURI().startsWith("/api/v1/admin/")
                                    && !req.getRequestURI().equals("/api/v1/admin/actividad"))
                                actividad.guardar(ActividadWeb.actor(), "SEGURIDAD", "ACCESO_DENEGADO", "FALLIDO");
                            error(res, 403);
                        }))
                .authorizeHttpRequests(a -> a
                        // Conservar el estado original del error; una segunda autorización lo puede convertir en 401.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/usuarios/registro", "/api/v1/usuarios/login",
                                "/api/v1/usuarios/login/google", "/api/v1/usuarios/verificar-correo",
                                "/api/v1/usuarios/reenviar-verificacion",
                                "/api/v1/usuarios/contrasena/recuperacion/solicitar",
                                "/api/v1/usuarios/contrasena/recuperacion/restablecer",
                                "/api/v1/usuarios/token/refresh", "/api/v1/usuarios/logout", "/api/v1/ayuda").permitAll()
                        .requestMatchers(HttpMethod.GET, "/verificar-correo.html", "/verificar-correo.js").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMINISTRADOR")
                        .anyRequest().authenticated())
                .addFilterBefore(new BearerFilter(access), UsernamePasswordAuthenticationFilter.class).build();
    }

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(
            @Value("${fittrack.cors.allowed-origins:http://localhost:5173}") String configured) {
        var origins = Arrays.stream(configured.split(",", -1)).map(String::trim).toList();
        for (String origin : origins) {
            URI uri = URI.create(origin);
            if (origin.contains("*") || uri.getHost() == null || uri.getRawUserInfo() != null
                    || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || (uri.getRawPath() != null && !uri.getRawPath().isEmpty())
                    || uri.getRawQuery() != null || uri.getRawFragment() != null)
                throw new IllegalArgumentException("Configura orígenes CORS HTTP(S) explícitos.");
        }
        var config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setExposedHeaders(List.of(HttpHeaders.RETRY_AFTER));
        config.setAllowCredentials(false);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    static void error(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        if (status == 401) response.setHeader("WWW-Authenticate", "Bearer");
        response.getWriter().write(status == 401
                ? "{\"type\":\"about:blank\",\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Autenticación requerida.\"}"
                : "{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Acceso denegado.\"}");
    }
}
