package com.fittrack.backend.usuarios;

import com.fittrack.backend.ml.MlClient;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;
import java.time.Instant;
import javax.sql.DataSource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@RestController
@RequestMapping("/api/v1/admin/estado")
public class AdminEstadoController {
    private final DataSource dataSource;
    private final MlClient ml;

    public AdminEstadoController(DataSource dataSource, MlClient ml) {
        this.dataSource = dataSource;
        this.ml = ml;
    }

    enum Estado { OPERATIVO, PROBLEMAS, NO_DISPONIBLE, SIN_VERIFICAR }
    enum Motivo { RESPUESTA, CONEXION, TIEMPO, SIN_ACCESO, RESPUESTA_INVALIDA }
    record Comprobacion(Estado estado, Motivo motivo) {}
    record Resumen(Instant comprobadoEn, Comprobacion backend, Comprobacion baseDatos, Comprobacion ia) {}

    @GetMapping
    public ResponseEntity<Resumen> estado() {
        var baseDatos = baseDatos();
        var ia = ia();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Resumen(Instant.now(), operativo(), baseDatos, ia));
    }

    private Comprobacion baseDatos() {
        try (var connection = dataSource.getConnection()) {
            // isValid puede devolver false al vencer el plazo sin informar la causa.
            return connection.isValid(2) ? operativo() : new Comprobacion(Estado.PROBLEMAS, Motivo.CONEXION);
        } catch (SQLTimeoutException | SQLTransientConnectionException error) {
            return new Comprobacion(Estado.PROBLEMAS, Motivo.TIEMPO);
        } catch (SQLException error) {
            return new Comprobacion(Estado.PROBLEMAS, Motivo.CONEXION);
        }
    }

    private Comprobacion ia() {
        try {
            ml.saludAdministrativa();
            return operativo();
        } catch (RestClientResponseException error) {
            int status = error.getStatusCode().value();
            if (status == 401 || status == 403) return new Comprobacion(Estado.SIN_VERIFICAR, Motivo.SIN_ACCESO);
            if (status == 408 || status == 504) return new Comprobacion(Estado.PROBLEMAS, Motivo.TIEMPO);
            return new Comprobacion(Estado.PROBLEMAS, Motivo.RESPUESTA_INVALIDA);
        } catch (ResourceAccessException error) {
            Throwable cause = error.getMostSpecificCause();
            if (cause instanceof SocketTimeoutException) return new Comprobacion(Estado.PROBLEMAS, Motivo.TIEMPO);
            if (cause instanceof ConnectException) return new Comprobacion(Estado.NO_DISPONIBLE, Motivo.CONEXION);
            return new Comprobacion(Estado.PROBLEMAS, Motivo.CONEXION);
        } catch (RestClientException error) {
            return new Comprobacion(Estado.PROBLEMAS, Motivo.RESPUESTA_INVALIDA);
        }
    }

    private static Comprobacion operativo() { return new Comprobacion(Estado.OPERATIVO, Motivo.RESPUESTA); }
}
