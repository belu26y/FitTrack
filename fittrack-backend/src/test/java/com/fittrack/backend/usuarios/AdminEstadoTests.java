package com.fittrack.backend.usuarios;

import com.fittrack.backend.ml.MlClient;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminEstadoTests {
    @Test void separaEstadoDelServidorYDependenciasSinExponerErrores() throws Exception {
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.isValid(2)).thenReturn(true);
        var ml = mock(MlClient.class);
        var checks = new AdminEstadoController(source,ml);
        var healthy = checks.estado().getBody();
        assertEquals(AdminEstadoController.Estado.OPERATIVO,healthy.backend().estado());
        assertEquals(AdminEstadoController.Estado.OPERATIVO,healthy.baseDatos().estado());
        assertEquals(AdminEstadoController.Estado.OPERATIVO,healthy.ia().estado());
        verify(connection).close();
        when(source.getConnection()).thenThrow(new SQLException("PRIVATE_JDBC_URL"));
        when(ml.saludAdministrativa()).thenThrow(new ResourceAccessException("PRIVATE_AI_URL", new SocketTimeoutException()));
        var timeout = checks.estado().getBody();
        assertEquals(AdminEstadoController.Estado.OPERATIVO,timeout.backend().estado());
        assertEquals(AdminEstadoController.Estado.PROBLEMAS,timeout.baseDatos().estado());
        assertEquals(AdminEstadoController.Motivo.TIEMPO,timeout.ia().motivo());
        assertFalse(timeout.toString().contains("PRIVATE_"));
        doThrow(new ResourceAccessException("PRIVATE_AI_URL", new ConnectException())).when(ml).saludAdministrativa();
        assertEquals(AdminEstadoController.Estado.NO_DISPONIBLE,checks.estado().getBody().ia().estado());
        doThrow(new RestClientException("incomplete")).when(ml).saludAdministrativa();
        assertEquals(AdminEstadoController.Motivo.RESPUESTA_INVALIDA,checks.estado().getBody().ia().motivo());
    }
}
