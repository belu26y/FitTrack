package com.fittrack.backend.usuarios;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class OrigenSolicitud {
    private static final Pattern IPV4 = Pattern.compile("[0-9]{1,3}(?:\\.[0-9]{1,3}){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]{2,45}");
    private final boolean ingresoRenderFree;

    OrigenSolicitud(@Value("${fittrack.proxy.render-free-service-id:}") String servicioAutorizado,
                    @Value("${RENDER_SERVICE_ID:}") String servicioActual,
                    @Value("${server.forward-headers-strategy:none}") String estrategiaSpring) {
        ingresoRenderFree = !servicioAutorizado.isBlank() && servicioAutorizado.equals(servicioActual);
        if (ingresoRenderFree && !"none".equalsIgnoreCase(estrategiaSpring)) {
            throw new IllegalStateException("El ingreso Render Free requiere desactivar el procesamiento global de cabeceras.");
        }
    }

    String resolver(HttpServletRequest solicitud) {
        String par = solicitud.getRemoteAddr();
        if (!ingresoRenderFree) return par;
        var direccionPar = ipLiteral(par);
        if (direccionPar == null || direccionPar.isLoopbackAddress()) return par;
        var valores = solicitud.getHeaders("CF-Connecting-IP");
        if (!valores.hasMoreElements()) return par;
        var cliente = ipLiteral(valores.nextElement());
        return cliente == null || valores.hasMoreElements() ? par : cliente.getHostAddress();
    }

    private static InetAddress ipLiteral(String valor) {
        if (valor == null || !(IPV4.matcher(valor).matches()
                || (valor.indexOf(':') >= 0 && IPV6.matcher(valor).matches()))) return null;
        try {
            return InetAddress.getByName(valor);
        } catch (UnknownHostException error) {
            return null;
        }
    }
}
