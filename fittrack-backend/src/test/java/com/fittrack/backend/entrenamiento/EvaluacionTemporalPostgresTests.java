package com.fittrack.backend.entrenamiento;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="FITTRACK_TEST_DB_URL",
        matches="jdbc:postgresql://127\\.0\\.0\\.1:55438/postgres")
class EvaluacionTemporalPostgresTests {
    private static final String SCHEMA = "temporal_test_" + UUID.randomUUID().toString().replace("-","");
    private static Connection connection;
    private static JdbcTemplate db;
    private long usuario;
    private long ejercicio;

    @BeforeAll static void prepararBaseAislada() throws Exception {
        String url = System.getenv("FITTRACK_TEST_DB_URL");
        String user = System.getenv("FITTRACK_TEST_DB_USER");
        String password = System.getenv("FITTRACK_DB_PASSWORD");
        Flyway.configure().dataSource(url,user,password).schemas(SCHEMA).defaultSchema(SCHEMA)
                .target("23").load().migrate();
        connection = DriverManager.getConnection(url,user,password);
        connection.setSchema(SCHEMA);
        db = new JdbcTemplate(new SingleConnectionDataSource(connection,true));
    }

    @AfterAll static void retirarEsquemaDePrueba() throws Exception {
        if(connection == null) return;
        try {
            connection.rollback();
        } catch(SQLException ignored) {
            // Autocommit has no transaction to roll back.
        }
        try {
            connection.setAutoCommit(true);
            connection.setSchema("public");
            if(!SCHEMA.matches("temporal_test_[a-f0-9]{32}")) throw new IllegalStateException("Invalid test schema");
            db.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
        } finally {
            connection.close();
        }
    }

    @BeforeEach void nuevoPropietario() {
        usuario = nuevoUsuario();
        ejercicio = db.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
    }

    private long nuevoUsuario() {
        return db.queryForObject("""
            INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado)
            SELECT id_rol,?,'TEST-NOT-A-CREDENTIAL',true FROM roles WHERE nombre='USUARIO' RETURNING id_usuario
            """,Long.class,UUID.randomUUID()+"@example.test");
    }

    private void declarar(String fecha) {
        db.update("""
            INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,experiencia,evitar,declarado_en)
            VALUES (?,?,'PUEDO',false,CAST(? AS timestamptz))
            """,usuario,ejercicio,fecha);
    }

    private EvaluacionJornada.Resultado aplicar(long propietario,ZonedDateTime referencia) {
        return EvaluacionJornada.aplicar(db,propietario,
                List.of(Map.of("id",ejercicio,"prioridadCatalogo","ALTA")),referencia);
    }

    @Test void pudoRecienGuardadoNoDependeDelRelojJavaRetrasado() {
        db.update("""
            INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,experiencia,evitar)
            VALUES (?,?,'PUEDO',false)
            """,usuario,ejercicio);
        var resultado = aplicar(usuario,ZonedDateTime.now().minusMinutes(1));
        var esperado = new LinkedHashMap<String,Object>(Map.of("id",ejercicio,"prioridadCatalogo","ALTA"));
        esperado.put("preferencia",1);
        assertEquals(esperado,resultado.candidatos().getFirst());
        assertTrue(resultado.motivos().contains("EXPERIENCIA_DECLARADA"));
        assertFalse(resultado.traza().toString().contains("FECHA_FUTURA"));
        assertTrue(resultado.traza().toString().contains("diasDesdeDeclaracion=0"));
    }

    @Test void fechaFuturaNoAportaPreferenciaAunqueJavaEsteAdelantado() {
        db.update("""
            INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,experiencia,evitar,declarado_en)
            VALUES (?,?,'PUEDO',false,statement_timestamp()+interval '1 day')
            """,usuario,ejercicio);
        var resultado = aplicar(usuario,ZonedDateTime.now().plusDays(2));
        assertFalse(resultado.candidatos().getFirst().containsKey("preferencia"));
        assertTrue(resultado.traza().toString().contains("FECHA_FUTURA"));
        db.update("UPDATE evaluacion_entrenamiento_web SET evitar=true WHERE id_usuario=?",usuario);
        assertTrue(aplicar(usuario,ZonedDateTime.now()).candidatos().isEmpty());
    }

    @Test void declaracionAntiguaSigueVigenteYNoCambiaLaPrioridadDelCatalogo() {
        declarar("2020-01-01T10:00:00Z");
        var resultado = aplicar(usuario,ZonedDateTime.parse("2020-01-03T10:00:00Z"));
        assertEquals(1,resultado.candidatos().getFirst().get("preferencia"));
        assertEquals("ALTA",resultado.candidatos().getFirst().get("prioridadCatalogo"));
        assertTrue(resultado.traza().toString().contains("diasDesdeDeclaracion=2"));
    }

    @Test void timestampConZonaYOffsetRepresentanElMismoInstante() {
        declarar("2020-01-01T06:00:00-04:00");
        var instante = db.queryForObject("""
            SELECT declarado_en FROM evaluacion_entrenamiento_web WHERE id_usuario=?
            """,OffsetDateTime.class,usuario).toInstant();
        assertEquals(OffsetDateTime.parse("2020-01-01T10:00:00Z").toInstant(),instante);
        var utc = ZonedDateTime.parse("2020-01-03T10:00:00Z");
        assertEquals(aplicar(usuario,utc),aplicar(usuario,utc.withZoneSameInstant(ZoneId.of("America/La_Paz"))));
    }

    @Test void columnaNoPermiteFechaNulaNiInvalida() {
        declarar("2020-01-01T10:00:00Z");
        assertThrows(DataAccessException.class,() -> db.update(
                "UPDATE evaluacion_entrenamiento_web SET declarado_en=NULL WHERE id_usuario=?",usuario));
        assertThrows(DataAccessException.class,() -> db.update(
                "UPDATE evaluacion_entrenamiento_web SET declarado_en=CAST(? AS timestamptz) WHERE id_usuario=?",
                "fecha-invalida",usuario));
        assertEquals(1,aplicar(usuario,ZonedDateTime.now()).candidatos().getFirst().get("preferencia"));
    }

    @Test void datoDeOtraCuentaNoAportaPreferencia() {
        declarar("2020-01-01T10:00:00Z");
        var resultado = aplicar(nuevoUsuario(),ZonedDateTime.now());
        assertFalse(resultado.candidatos().getFirst().containsKey("preferencia"));
        assertTrue(resultado.motivos().isEmpty());
    }

    @Test void sentenciaPosteriorEvaluaDeclaracionPosteriorAlInicioDeTransaccion() throws Exception {
        connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        connection.setAutoCommit(false);
        try {
            var inicio = db.queryForObject("SELECT transaction_timestamp()",OffsetDateTime.class).toInstant();
            db.update("""
                INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,experiencia,evitar,declarado_en)
                VALUES (?,?,'PUEDO',false,clock_timestamp())
                """,usuario,ejercicio);
            var declarada = db.queryForObject(
                    "SELECT declarado_en FROM evaluacion_entrenamiento_web WHERE id_usuario=?",OffsetDateTime.class,usuario).toInstant();
            assertTrue(declarada.isAfter(inicio));
            assertFalse(Boolean.TRUE.equals(db.queryForObject("""
                SELECT declarado_en<=transaction_timestamp() FROM evaluacion_entrenamiento_web WHERE id_usuario=?
                """,Boolean.class,usuario)));
            assertEquals(1,aplicar(usuario,inicio.atZone(ZoneId.of("America/La_Paz")))
                    .candidatos().getFirst().get("preferencia"));
            connection.rollback();
        } finally {
            connection.setAutoCommit(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        }
    }
}
