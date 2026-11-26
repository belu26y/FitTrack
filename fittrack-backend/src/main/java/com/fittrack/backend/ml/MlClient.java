package com.fittrack.backend.ml;

import java.time.Duration;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.ResourceAccessException;

@Component
public class MlClient {
    private final RestClient restClient;

    @Value("${FITTRACK_ML_API_KEY:}")
    private String apiKey = "";

    @Autowired
    public MlClient(RestClient.Builder builder, @Value("${fittrack.ml.base-url}") String baseUrl,
                    @Value("${fittrack.ml.timeout:10s}") Duration timeout) {
        this(builder.requestFactory(requestFactory(timeout)), baseUrl);
    }

    MlClient(RestClient.Builder builder, String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    private static SimpleClientHttpRequestFactory requestFactory(Duration timeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return factory;
    }

    public MlHealthResponse salud() {
        return salud(restClient);
    }

    public MlHealthResponse saludAdministrativa() {
        return salud(restClient.mutate().requestFactory(requestFactory(Duration.ofSeconds(2))).build());
    }

    private static MlHealthResponse salud(RestClient client) {
        MlHealthResponse response = client.get().uri("/api/v1/salud")
                .retrieve().body(MlHealthResponse.class);
        if (response == null || !"OK".equals(response.estado())
                || response.servicio() == null || response.servicio().isBlank()
                || response.mensaje() == null || response.mensaje().isBlank()) {
            throw new RestClientException("Respuesta de salud ML incompleta");
        }
        return response;
    }

    public MlRoutineResponse generarRutina(MlRoutineRequest solicitud) {
        MlRoutineResponse response;
        try {
            response = restClient.post().uri("/api/v1/rutinas/generar")
                    .headers(headers -> { if (!apiKey.isBlank()) headers.set("X-FitTrack-ML-Key", apiKey); })
                    .contentType(MediaType.APPLICATION_JSON).body(solicitud).retrieve().body(MlRoutineResponse.class);
        } catch (RestClientResponseException error) {
            int status = error.getStatusCode().value();
            if (status != 400 && status != 422) throw error;
            String causa = "contrato de entrada";
            try {
                var body = error.getResponseBodyAs(JsonNode.class);
                if (body != null && body.path("detail").isString()) {
                    String detail = body.path("detail").asString();
                    causa = List.of("Objetivo no", "Nivel de experiencia no", "Grupo muscular no",
                                    "Tiempo no", "Se recibió equipamiento no")
                            .stream().filter(detail::startsWith).findFirst().orElse(causa);
                }
            } catch (RestClientException ignored) {
                // El proveedor puede devolver un error sin JSON.
            }
            LoggerFactory.getLogger(MlClient.class).warn("FastAPI rechazó la rutina (HTTP {}): {}", status, causa);
            throw new ResponseStatusException(error.getStatusCode(),
                    "Solicitud rechazada por FitTrack ML. Revisa los valores enviados.");
        }
        if (response == null || !response.completa()) {
            throw new RestClientException("Respuesta de rutina ML incompleta");
        }
        return response;
    }

    public JsonNode generarJornada(java.util.Map<String,Object> solicitud) {
        // Despierta el servicio con un GET antes de enviar una única generación.
        if (!apiKey.isBlank()) {
            try {
                if (!"OK".equals(salud().estado())) {
                    throw new ResourceAccessException("FitTrack ML aún no está listo");
                }
            } catch (RestClientException error) {
                throw new ResourceAccessException("FitTrack ML aún no está listo");
            }
        }
        return restClient.post().uri("/api/v1/rutinas/jornada")
                .headers(headers -> { if (!apiKey.isBlank()) headers.set("X-FitTrack-ML-Key", apiKey); })
                .contentType(MediaType.APPLICATION_JSON).body(solicitud).retrieve().body(JsonNode.class);
    }
}
