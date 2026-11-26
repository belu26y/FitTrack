package com.fittrack.backend.usuarios;

import org.apache.catalina.connector.Connector;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.RemoteIpValve;
import org.apache.catalina.valves.ValveBase;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrigenProxyTests {
    @Test
    void ignoraLaCabeceraSiElParDirectoNoEsDeConfianza() throws Exception {
        assertEquals("10.0.0.9", origen("10.0.0.9", "203.0.113.8, 198.51.100.3"));
    }

    @Test
    void conservaElOrigenDeCadaClienteAunqueElPrefijoSeaElMismo() throws Exception {
        assertEquals("203.0.113.20", origen("10.0.0.7", "203.0.113.8, 203.0.113.20, 198.51.100.3"));
        assertEquals("203.0.113.21", origen("10.0.0.7", "203.0.113.8, 203.0.113.21, 198.51.100.3"));
    }

    @Test
    void laCabeceraDeCloudflareNoAutenticaUnaConexionPrivada() throws Exception {
        assertEquals("10.0.0.9", origen("10.0.0.9", null));
    }

    @Test
    void sinCadenaConfiguradaConservaLaDireccionDeLaConexion() throws Exception {
        assertEquals("10.0.0.7", origen("10.0.0.7", null));
    }

    @Test
    void cloudflareSoloSeUsaEnElServicioFreeConfiguradoYFueraDeLoopback() {
        var solicitud = new MockHttpServletRequest();
        solicitud.setRemoteAddr("10.0.0.7");
        solicitud.addHeader("CF-Connecting-IP", "203.0.113.20");
        solicitud.addHeader("X-Forwarded-For", "203.0.113.8");
        assertEquals("10.0.0.7", new OrigenSolicitud("", "", "none").resolver(solicitud));
        assertEquals("10.0.0.7", new OrigenSolicitud("srv-free", "srv-otro", "none").resolver(solicitud));
        var origen = new OrigenSolicitud("srv-free", "srv-free", "none");
        assertEquals("203.0.113.20", origen.resolver(solicitud));
        solicitud.setRemoteAddr("::1");
        assertEquals("::1", origen.resolver(solicitud));
        assertThrows(IllegalStateException.class, () -> new OrigenSolicitud("srv-free", "srv-free", "native"));
    }

    @Test
    void aceptaIpUnicaYConservaElParParaCabecerasInvalidasODuplicadas() {
        var origen = new OrigenSolicitud("srv-free", "srv-free", "none");
        for (String valor : new String[]{"", "203.0.113.20,203.0.113.21", "no-es-una-ip.test", "256.0.0.1"}) {
            var solicitud = new MockHttpServletRequest();
            solicitud.setRemoteAddr("10.0.0.7");
            solicitud.addHeader("CF-Connecting-IP", valor);
            assertEquals("10.0.0.7", origen.resolver(solicitud));
        }
        var solicitud = new MockHttpServletRequest();
        solicitud.setRemoteAddr("10.0.0.7");
        assertEquals("10.0.0.7", origen.resolver(solicitud));
        solicitud.addHeader("CF-Connecting-IP", "2001:db8::20");
        assertEquals("2001:db8:0:0:0:0:0:20", origen.resolver(solicitud));
        solicitud.addHeader("CF-Connecting-IP", "203.0.113.20");
        assertEquals("10.0.0.7", origen.resolver(solicitud));
    }

    private String origen(String par, String cadena) throws Exception {
        var valve = new RemoteIpValve();
        valve.setInternalProxies("10.0.0.7/32");
        valve.setTrustedProxies("198.51.100.3/32");
        valve.setRemoteIpHeader("X-Forwarded-For");
        var origen = new AtomicReference<String>();
        valve.setNext(new ValveBase() {
            @Override
            public void invoke(Request request, Response response) {
                origen.set(request.getRemoteAddr());
            }
        });
        var coyote = new org.apache.coyote.Request();
        coyote.getMimeHeaders().addValue("CF-Connecting-IP").setString("203.0.113.8");
        if (cadena != null) {
            coyote.getMimeHeaders().addValue("X-Forwarded-For").setString(cadena);
        }
        var request = new Request(new Connector(), coyote);
        request.setRemoteAddr(par);
        valve.invoke(request, null);
        return origen.get();
    }
}
