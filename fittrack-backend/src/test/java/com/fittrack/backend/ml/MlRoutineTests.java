package com.fittrack.backend.ml;

import java.net.ConnectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MlRoutineTests {
    private static final String REQUEST = """
            {"objetivo":"HIPERTROFIA","nivel":"PRINCIPIANTE","musculo":"ESPALDA",
             "tiempo":45,"equipamiento":["MANCUERNAS","BANCO"]}
            """;
    private static final String EXERCISE = """
            {"id_ejercicio":"E_TEST","nombre":"Ejercicio de prueba",
             "patron_movimiento":"TIRON_VERTICAL","dificultad":"BASICA","prioridad":"ALTA",
             "probabilidad_estimada":98.25,"series":3,"repeticiones":"8-12"}
            """;
    private MockRestServiceServer server;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        mvc = MockMvcBuilders.standaloneSetup(new MlController(new MlClient(builder, "http://ml.test"))).build();
    }

    private org.springframework.test.web.client.ResponseActions expectRequest() {
        return server.expect(requestTo("http://ml.test/api/v1/rutinas/generar"))
                .andExpect(method(POST)).andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content().json(REQUEST));
    }

    private String response(String estado, int solicitada, int generada, String ejercicios) {
        return """
                {"estado":"%s","cantidad_solicitada":%d,"cantidad_generada":%d,
                 "mensaje":"Rutina basica orientativa","rutina":[%s]}
                """.formatted(estado, solicitada, generada, ejercicios);
    }

    private org.springframework.test.web.servlet.ResultActions perform() throws Exception {
        return mvc.perform(post("/api/v1/ml/rutinas/generar").contentType(MediaType.APPLICATION_JSON).content(REQUEST));
    }

    @Test
    void completaPreservaContrato() throws Exception {
        expectRequest().andRespond(withSuccess(response("COMPLETA", 1, 1, EXERCISE), MediaType.APPLICATION_JSON));
        perform().andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("COMPLETA"))
                .andExpect(jsonPath("$.cantidad_solicitada").value(1))
                .andExpect(jsonPath("$.cantidad_generada").value(1))
                .andExpect(jsonPath("$.mensaje").value("Rutina basica orientativa"))
                .andExpect(jsonPath("$.rutina[0].id_ejercicio").value("E_TEST"))
                .andExpect(jsonPath("$.rutina[0].nombre").value("Ejercicio de prueba"))
                .andExpect(jsonPath("$.rutina[0].patron_movimiento").value("TIRON_VERTICAL"))
                .andExpect(jsonPath("$.rutina[0].dificultad").value("BASICA"))
                .andExpect(jsonPath("$.rutina[0].prioridad").value("ALTA"))
                .andExpect(jsonPath("$.rutina[0].probabilidad_estimada").value(98.25))
                .andExpect(jsonPath("$.rutina[0].series").value(3))
                .andExpect(jsonPath("$.rutina[0].repeticiones").value("8-12"));
        server.verify();
    }

    @Test
    void incompletaSigueSiendo200() throws Exception {
        expectRequest().andRespond(withSuccess(response("INCOMPLETA", 3, 2, EXERCISE + "," + EXERCISE), MediaType.APPLICATION_JSON));
        perform().andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("INCOMPLETA"))
                .andExpect(jsonPath("$.cantidad_solicitada").value(3)).andExpect(jsonPath("$.cantidad_generada").value(2));
        server.verify();
    }

    @Test
    void sinCandidatosSigueSiendo200() throws Exception {
        expectRequest().andRespond(withSuccess(response("SIN_CANDIDATOS", 4, 0, ""), MediaType.APPLICATION_JSON));
        perform().andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SIN_CANDIDATOS"))
                .andExpect(jsonPath("$.cantidad_generada").value(0)).andExpect(jsonPath("$.rutina").isEmpty());
        server.verify();
    }

    @Test
    void catalogoInvalidoConserva400() throws Exception {
        expectRequest().andRespond(withBadRequest().body("{\"detail\":\"Objetivo no valido\"}").contentType(MediaType.APPLICATION_JSON));
        perform().andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(
                "Solicitud rechazada por FitTrack ML. Revisa los valores enviados."));
        server.verify();
    }

    @Test
    void pydanticConserva422() throws Exception {
        expectRequest().andRespond(withStatus(HttpStatus.valueOf(422))
                .body("{\"detail\":[{\"loc\":[\"body\",\"tiempo\"],\"msg\":\"Invalid input\"}]}")
                .contentType(MediaType.APPLICATION_JSON));
        perform().andExpect(status().is(422)).andExpect(jsonPath("$.status").value(422));
        server.verify();
    }

    @Test
    void conexionRechazadaDevuelve503() throws Exception {
        expectRequest().andRespond(withException(new ConnectException("Connection refused")));
        perform().andExpect(status().isServiceUnavailable());
        server.verify();
    }

    @Test
    void errorExternoDevuelve502() throws Exception {
        expectRequest().andRespond(withServerError());
        comprobar502();
    }

    @Test
    void jsonInvalidoDevuelve502() throws Exception {
        expectRequest().andRespond(withSuccess("no es json", MediaType.APPLICATION_JSON));
        comprobar502();
    }

    @Test
    void cuerpoIncompletoDevuelve502() throws Exception {
        expectRequest().andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        comprobar502();
    }

    @Test
    void ejercicioIncompletoDevuelve502() throws Exception {
        expectRequest().andRespond(withSuccess(response("COMPLETA", 1, 1, "{}"), MediaType.APPLICATION_JSON));
        comprobar502();
    }

    @Test
    void cuerpoVacioDevuelve502() throws Exception {
        expectRequest().andRespond(withSuccess());
        comprobar502();
    }

    @Test
    void campoObligatorioAusenteNoConsultaMl() throws Exception {
        mvc.perform(post("/api/v1/ml/rutinas/generar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"objetivo\":\"HIPERTROFIA\"}")).andExpect(status().isBadRequest());
        server.verify();
    }

    private void comprobar502() throws Exception {
        perform().andExpect(status().isBadGateway()).andExpect(jsonPath("$.detail").value(
                "El servicio FitTrack ML no devolvio una respuesta de rutina valida."));
        server.verify();
    }
}
