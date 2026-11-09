package com.fittrack.backend.usuarios;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.filter.OncePerRequestFilter;

public final class BearerFilter extends OncePerRequestFilter {
    private final AccessService access;

    public BearerFilter(AccessService access) { this.access = access; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var headers = Collections.list(request.getHeaders("Authorization"));
        if (!headers.isEmpty()) {
            try {
                String header = headers.getFirst();
                if (headers.size() != 1 || !header.matches("(?i)Bearer [A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"))
                    throw new BadCredentialsException("Access inválido.");
                var principal = access.autenticar(header.substring(7));
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + principal.rol()))));
                SecurityContextHolder.setContext(context);
            } catch (JwtException | BadCredentialsException | IllegalArgumentException error) {
                SecurityContextHolder.clearContext();
                SecurityConfig.error(response, 401);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
