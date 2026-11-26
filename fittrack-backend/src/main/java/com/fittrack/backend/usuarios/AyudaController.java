package com.fittrack.backend.usuarios;

import java.util.Locale;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
public class AyudaController {
    private final LimitesAcceso limites;
    private final OrigenSolicitud origen;

    public AyudaController(LimitesAcceso limites, OrigenSolicitud origen) {
        this.limites = limites;
        this.origen = origen;
    }

    record Solicitud(@NotBlank @Email @Size(max = 150) String correo,
                     @NotBlank @Size(max = 1000) String descripcion) {}

    @PostMapping("/api/v1/ayuda")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void solicitar(@Valid @RequestBody Solicitud solicitud, HttpServletRequest peticion) {
        limites.pedirAyuda(solicitud.correo().strip().toLowerCase(Locale.ROOT), solicitud.descripcion().strip(),
                origen.resolver(peticion));
    }
}
