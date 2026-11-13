package com.fittrack.backend.ml;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.HttpMethod.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MlColdStartTests {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final MlClient ml = new MlClient(builder, "https://ml.test");

    @Test void esperaSinEnviarPostSiElServicioNoResponde() {
        ReflectionTestUtils.setField(ml, "apiKey", "clave-de-prueba");
        server.expect(requestTo("https://ml.test/api/v1/salud")).andExpect(method(GET))
                .andRespond(withServiceUnavailable());
        assertThrows(ResourceAccessException.class, () -> ml.generarJornada(Map.of()));
        server.verify();
    }

    @Test void enviaUnaSolaGeneracionCuandoEstaListo() {
        ReflectionTestUtils.setField(ml, "apiKey", "clave-de-prueba");
        server.expect(requestTo("https://ml.test/api/v1/salud")).andExpect(method(GET))
                .andRespond(withSuccess("""
                    {"estado":"OK","servicio":"FitTrack ML","mensaje":"Disponible"}
                    """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ml.test/api/v1/rutinas/jornada")).andExpect(method(POST))
                .andExpect(header("X-FitTrack-ML-Key", "clave-de-prueba"))
                .andRespond(withSuccess("{\"modeloAplicado\":false}", MediaType.APPLICATION_JSON));
        assertFalse(ml.generarJornada(Map.of()).path("modeloAplicado").asBoolean());
        server.verify();
    }
}
