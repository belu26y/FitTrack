package com.fittrack.backend.usuarios;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@ControllerAdvice
class ActividadWeb implements HandlerInterceptor, WebMvcConfigurer, ResponseBodyAdvice<Object> {
    private record Accion(String categoria, String codigo) {}
    private static final String ACTOR = ActividadWeb.class.getName() + ".actor";
    private final RegistroActividad actividad;

    ActividadWeb(RegistroActividad actividad) { this.actividad = actividad; }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/v1/**");
    }

    private Accion accion(HttpServletRequest req) {
        String path = req.getServletPath();
        if (path.isEmpty()) path = req.getRequestURI();
        return switch (req.getMethod()) {
            case "POST" -> switch (path) {
                case "/api/v1/usuarios/login", "/api/v1/usuarios/login/google" -> new Accion("AUTENTICACION", "INICIAR_SESION");
                case "/api/v1/usuarios/registro" -> new Accion("AUTENTICACION", "REGISTRAR_CUENTA");
                case "/api/v1/rutinas/propuestas-ia", "/api/v1/rutinas/propuestas-ia/jornada",
                     "/api/v1/rutinas/propuestas-ia/jornada-automatica", "/api/v1/ml/rutinas/generar" -> new Accion("IA", "GENERAR_RUTINA");
                case "/api/v1/ayuda" -> new Accion("SOPORTE", "CREAR_SOLICITUD");
                case "/api/v1/admin/perfil/confirmar-correo" -> new Accion("ADMINISTRACION", "ACTUALIZAR_PERFIL");
                default -> path.matches("/api/v1/admin/ayuda/[^/]+/notas") ? new Accion("SOPORTE", "ACTUALIZAR_SOLICITUD") : null;
            };
            case "PATCH" -> {
                if (path.matches("/api/v1/admin/usuarios/[^/]+/estado")) yield new Accion("ADMINISTRACION", "CAMBIAR_ESTADO_CUENTA");
                if (path.matches("/api/v1/admin/ayuda/[^/]+/estado")) yield new Accion("SOPORTE", "ACTUALIZAR_SOLICITUD");
                yield null;
            }
            case "PUT" -> path.equals("/api/v1/admin/perfil") ? new Accion("ADMINISTRACION", "ACTUALIZAR_PERFIL") : null;
            default -> null;
        };
    }

    static Long actor() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof LoginResponse.UsuarioResumen user ? user.idUsuario() : null;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        var action = accion(req);
        if (action != null && "IA".equals(action.categoria()))
            actividad.guardar(actor(), action.categoria(), action.codigo(), "SOLICITADO");
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest req, HttpServletResponse res, Object handler, Exception ex) {
        var action = accion(req);
        if (action == null) return;
        Long usuario = req.getAttribute(ACTOR) instanceof Long id ? id : actor();
        boolean correcto = ex == null && res.getStatus() >= 200 && res.getStatus() < 300;
        if (correcto && ("CAMBIAR_ESTADO_CUENTA".equals(action.codigo())
                || "ACTUALIZAR_SOLICITUD".equals(action.codigo()))) return;
        actividad.guardar(usuario, action.categoria(), action.codigo(), correcto ? "CORRECTO" : "FALLIDO");
    }

    @Override
    public boolean supports(MethodParameter type, Class<? extends HttpMessageConverter<?>> converter) {
        return switch (type.getContainingClass().getSimpleName()) {
            case "LoginController", "GoogleLoginController", "UsuarioController" -> true;
            default -> false;
        };
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter type, MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest req, ServerHttpResponse res) {
        if (req instanceof ServletServerHttpRequest servlet) {
            if (body instanceof LoginResponse login)
                servlet.getServletRequest().setAttribute(ACTOR, login.usuario().idUsuario());
            if (body instanceof RegistroResponse registro)
                servlet.getServletRequest().setAttribute(ACTOR, registro.idUsuario());
        }
        return body;
    }
}
