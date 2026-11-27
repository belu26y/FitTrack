package com.fittrack.backend.ml;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@RestController
public class MlController {
    private static final Logger log = LoggerFactory.getLogger(MlController.class);
    private final MlClient client;

    public MlController(MlClient client) {
        this.client = client;
    }

    @GetMapping("/api/v1/ml/salud")
    public MlHealthResponse salud() {
        try {
            return client.salud();
        } catch (RestClientResponseException error) {
            int status = error.getStatusCode().value();
            if (status == 429 || status == 502 || status == 503 || status == 504) {
                log.warn("Pasarela ML HTTP {}", status);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "FitTrack ML todavía no responde.");
            }
            throw error;
        }
    }

    @PostMapping("/api/v1/ml/rutinas/generar")
    public MlRoutineResponse generarRutina(@Valid @RequestBody MlRoutineRequest solicitud) {
        return client.generarRutina(solicitud);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail solicitudInvalida(ResponseStatusException error) {
        return ProblemDetail.forStatusAndDetail(error.getStatusCode(), error.getReason());
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ProblemDetail noDisponible(ResourceAccessException error) {
        log.warn("FitTrack ML no disponible ({})", error.getMostSpecificCause().getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "El servicio FitTrack ML no esta disponible. Intenta nuevamente mas tarde.");
    }

    @ExceptionHandler(RestClientException.class)
    public ProblemDetail respuestaInvalida(RestClientException error, HttpServletRequest request) {
        log.warn("Respuesta inválida de FitTrack ML ({})", error.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                request.getRequestURI().equals("/api/v1/ml/salud")
                        ? "El servicio FitTrack ML no devolvio una respuesta de salud valida."
                        : "El servicio FitTrack ML no devolvio una respuesta de rutina valida.");
    }
}
