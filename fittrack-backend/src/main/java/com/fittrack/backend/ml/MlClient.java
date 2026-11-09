package com.fittrack.backend.ml;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class MlClient {
    private final RestClient restClient;

    public MlClient(RestClient.Builder builder, @Value("${fittrack.ml.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public MlHealthResponse salud() {
        MlHealthResponse response = restClient.get().uri("/api/v1/salud")
                .retrieve().body(MlHealthResponse.class);
        if (response == null || response.estado() == null || response.servicio() == null
                || response.mensaje() == null) {
            throw new RestClientException("Respuesta de salud ML incompleta");
        }
        return response;
    }

    public MlRoutineResponse generarRutina(MlRoutineRequest solicitud) {
        MlRoutineResponse response = restClient.post().uri("/api/v1/rutinas/generar")
                .contentType(MediaType.APPLICATION_JSON).body(solicitud)
                .retrieve()
                .onStatus(status -> status.value() == 400 || status.value() == 422,
                        (request, external) -> {
                            throw new ResponseStatusException(external.getStatusCode(),
                                    "Solicitud rechazada por FitTrack ML. Revisa los valores enviados.");
                        })
                .body(MlRoutineResponse.class);
        if (response == null || !response.completa()) {
            throw new RestClientException("Respuesta de rutina ML incompleta");
        }
        return response;
    }
}
