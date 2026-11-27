package com.fittrack.backend.ml;

import java.net.ConnectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.http.HttpMethod.GET;

class MlHealthTests {
    private MockRestServiceServer server;
    private MockMvc mvc;
    private org.springframework.test.web.client.ResponseActions expectation;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        mvc = MockMvcBuilders.standaloneSetup(
                new MlController(new MlClient(builder, "http://ml.test"))).build();
        expectation = server.expect(requestTo("http://ml.test/api/v1/salud")).andExpect(method(GET));
    }

    @Test
    void devuelveLosTresCamposDeFastApi() throws Exception {
        expectation.andRespond(withSuccess("""
                {"modelo":"random_forest_prioridad",
                 "version":"dd4d4172365e744c7cf5871a6abc976e0946467cc7c76a8666ad9e7aa7e4926f",
                 "estado":"OK","servicio":"FitTrack ML",
                 "mensaje":"El servicio se encuentra disponible."}
                """, MediaType.APPLICATION_JSON));
        mvc.perform(get("/api/v1/ml/salud"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("OK"))
                .andExpect(jsonPath("$.servicio").value("FitTrack ML"))
                .andExpect(jsonPath("$.mensaje").value("El servicio se encuentra disponible."));
        server.verify();
    }

    @Test
    void conexionRechazadaDevuelve503() throws Exception {
        expectation.andRespond(withException(new ConnectException("Connection refused")));
        mvc.perform(get("/api/v1/ml/salud"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(
                        "El servicio FitTrack ML no esta disponible. Intenta nuevamente mas tarde."));
        server.verify();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {429, 502, 503, 504})
    void gatewayTemporalDevuelve503(int status) throws Exception {
        expectation.andRespond(withStatus(org.springframework.http.HttpStatusCode.valueOf(status))
                .contentType(MediaType.TEXT_HTML).body("<html>Waking up</html>"));
        mvc.perform(get("/api/v1/ml/salud")).andExpect(status().isServiceUnavailable());
        server.verify();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {401, 403})
    void rechazoDeFastApiNoSeTrataComoArranque(int status) throws Exception {
        expectation.andRespond(withStatus(org.springframework.http.HttpStatusCode.valueOf(status)));
        comprobarRespuestaInvalida();
    }

    @Test
    void htmlCon200EsRespuestaInvalida() throws Exception {
        expectation.andRespond(withSuccess("<html>Unexpected page</html>", MediaType.TEXT_HTML));
        comprobarRespuestaInvalida();
    }

    @Test
    void timeoutDevuelve503() throws Exception {
        expectation.andRespond(withException(new java.net.SocketTimeoutException("timeout")));
        mvc.perform(get("/api/v1/ml/salud")).andExpect(status().isServiceUnavailable());
        server.verify();
    }

    @Test
    void errorExternoDevuelve502() throws Exception {
        expectation.andRespond(withServerError());
        comprobarRespuestaInvalida();
    }

    @Test
    void cuerpoIncompletoDevuelve502() throws Exception {
        expectation.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        comprobarRespuestaInvalida();
    }

    @Test
    void jsonInvalidoDevuelve502() throws Exception {
        expectation.andRespond(withSuccess("no es json", MediaType.APPLICATION_JSON));
        comprobarRespuestaInvalida();
    }

    private void comprobarRespuestaInvalida() throws Exception {
        mvc.perform(get("/api/v1/ml/salud"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value(
                        "El servicio FitTrack ML no devolvio una respuesta de salud valida."));
        server.verify();
    }
}

