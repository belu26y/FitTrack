package com.fittrack.backend.usuarios;

import java.time.LocalDate;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AdminActividadController {
    private final RegistroActividad actividad;

    AdminActividadController(RegistroActividad actividad) { this.actividad = actividad; }

    @GetMapping("/api/v1/admin/actividad")
    RegistroActividad.Pagina consultar(
            @RequestParam(defaultValue = "") @Size(max = 100) String usuario,
            @RequestParam(defaultValue = "") @Size(max = 20) String categoria,
            @RequestParam(defaultValue = "") @Size(max = 12) String resultado,
            @RequestParam(required = false) LocalDate desde,
            @RequestParam(required = false) LocalDate hasta,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int pagina) {
        if (desde != null && hasta != null && desde.isAfter(hasta))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rango de fechas inválido.");
        return actividad.consultar(usuario, categoria, resultado, desde, hasta, pagina);
    }
}
