package com.fittrack.backend.entrenamiento;

import java.nio.file.*;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.transaction.support.TransactionTemplate;
import com.fittrack.backend.usuarios.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in real browser, HTTP and PostgreSQL; all data belongs to a disposable schema. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.DEFINED_PORT, properties={
    "server.port=18080", "server.address=127.0.0.1", "fittrack.cors.allowed-origins=http://127.0.0.1:18081"})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="FITTRACK_PERSONALIZACION_BROWSER_QA",matches="true")
class PersonalizacionBrowserTests {
    static final String SCHEMA="personal_browser_"+UUID.randomUUID().toString().replace("-","");
    static final Path IMAGES=Path.of(System.getProperty("java.io.tmpdir"),"fittrack-browser-images-"+SCHEMA).toAbsolutePath();
    static final String URL=System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER=System.getenv().getOrDefault("FITTRACK_TEST_DB_USER","fittrack_app");
    static final String PASSWORD=System.getenv("FITTRACK_DB_PASSWORD");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        if (!"jdbc:postgresql://127.0.0.1:55438/postgres".equals(URL)) throw new IllegalStateException("Disposable localhost DB required");
        r.add("fittrack.upload.directory",()->IMAGES.toString());
        r.add("spring.datasource.url",()->URL);r.add("spring.datasource.username",()->USER);r.add("spring.datasource.password",()->PASSWORD);
        r.add("spring.datasource.hikari.schema",()->SCHEMA);r.add("spring.flyway.default-schema",()->SCHEMA);
        r.add("spring.flyway.schemas",()->SCHEMA);r.add("spring.jpa.properties.hibernate.default_schema",()->SCHEMA);
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate tx;
    long user() { return jdbc.queryForObject("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) SELECT id_rol,?,'TEST-NOT-A-CREDENTIAL',true FROM roles WHERE nombre='USUARIO' RETURNING id_usuario",Long.class,UUID.randomUUID()+"@example.test"); }
    Map<String,Object> identity(long id) {
        return tx.execute(s -> {
            var u=usuarios.findById(id).orElseThrow();
            return Map.of("accessToken",tokens.accessToken(u,Instant.now()),"refreshToken","BROWSER-QA-ONLY","tipoToken","Bearer",
                "usuario",Map.of("idUsuario",id,"correo",u.getCorreo(),"rol","USUARIO"));
        });
    }
    @Test void preferenciasYGeneracionEnNavegadorReal() throws Exception {
        long id=user(),other=user(),configurado=user(),recuperacion=user();
        historial(other);
        historial(configurado);
        jdbc.update("""
            INSERT INTO configuraciones_carga_serie(id_serie,id_equipamiento,configuracion,convencion)
            SELECT st.id_serie,q.id_equipamiento,'Barra de 20 kg más discos','TOTAL'
            FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio)
            JOIN sesiones_entrenamiento s USING(id_sesion) JOIN ejercicios x ON x.id_ejercicio=e.id_ejercicio_realizado
            CROSS JOIN equipamientos q WHERE s.id_usuario=? AND x.codigo='FT001' AND q.codigo='BARRA'
            """,configurado);
        for(int dias : List.of(10,12)) {
            long ejecutado=jdbc.queryForObject("""
                INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas)
                SELECT s.id_sesion,e.id_ejercicio,2,e.nombre,2 FROM sesiones_entrenamiento s
                CROSS JOIN ejercicios e WHERE s.id_usuario=? AND s.fecha_entrenamiento=CURRENT_DATE-? AND e.codigo_dataset='E015'
                RETURNING id_sesion_ejercicio
                """,Long.class,configurado,dias);
            jdbc.update("""
                WITH nuevas AS (
                    INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones)
                    VALUES (?,1,12),(?,2,12) RETURNING id_serie
                )
                INSERT INTO configuraciones_carga_serie(id_serie,id_equipamiento,configuracion,convencion,asistencia_kg,peso_corporal_kg)
                SELECT n.id_serie,q.id_equipamiento,'Barra baja','CORPORAL',0,65
                FROM nuevas n CROSS JOIN equipamientos q WHERE q.codigo='CORPORAL'
                """,ejecutado,ejecutado);
        }
        long activa=jdbc.queryForObject("""
            INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,estado,nombre_rutina_snapshot)
            VALUES (?,CURRENT_DATE,CURRENT_TIMESTAMP,'EN_PROGRESO','Registro QA') RETURNING id_sesion
            """,Long.class,id);
        jdbc.update("""
            INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas)
            SELECT ?,id_ejercicio,1,nombre,2 FROM ejercicios WHERE codigo='FT001'
            """,activa);
        jdbc.update("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento,genero) VALUES (?,'QA Física','1995-06-15','MUJER')",id);
        var hoy=java.time.LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        for(int dias : List.of(2,1,0)) {
            long sesion=jdbc.queryForObject("""
                INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,estado,
                    nombre_rutina_snapshot,zona_entrenamiento)
                VALUES (?,?,CURRENT_TIMESTAMP-make_interval(days=>?),
                    CASE WHEN ?=0 THEN NULL ELSE CURRENT_TIMESTAMP-make_interval(days=>?) END,
                    ?,'QA recuperación','America/La_Paz') RETURNING id_sesion
                """,Long.class,recuperacion,hoy.minusDays(dias),dias,dias,dias,dias==0?"EN_PROGRESO":"COMPLETADO");
            long ejercicio=jdbc.queryForObject("""
                INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas)
                SELECT ?,id_ejercicio,1,nombre,1 FROM ejercicios WHERE codigo='FT001' RETURNING id_sesion_ejercicio
                """,Long.class,sesion);
            jdbc.update("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones) VALUES (?,1,10)",ejercicio);
        }
        Path root=Path.of(System.getProperty("user.dir")).toAbsolutePath().getParent();
        Path output=root.resolve("fittrack-backend/target/personalizacion-browser");Files.createDirectories(output);
        Files.writeString(output.resolve("runtime.json"),new tools.jackson.databind.ObjectMapper().writeValueAsString(Map.of("primary",identity(id),"other",identity(other),"configured",identity(configurado),"recovery",identity(recuperacion))));
        var process=new ProcessBuilder("node","fittrack-frontend/scripts/personalizacion-browser.cjs").directory(root.toFile())
            .redirectErrorStream(true).redirectOutput(output.resolve("browser.log").toFile()).start();
        try { assertTrue(process.waitFor(180,TimeUnit.SECONDS),"Browser timeout");assertEquals(0,process.exitValue(),Files.readString(output.resolve("browser.log"))); }
        finally { if(process.isAlive())process.destroyForcibly();Files.deleteIfExists(output.resolve("runtime.json")); }
    }
    void historial(long id) {
        for(int days:List.of(10,12,1)) {
            long session=jdbc.queryForObject("INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,duracion_segundos,estado,nombre_rutina_snapshot) VALUES (?,CURRENT_DATE-?,CURRENT_TIMESTAMP-make_interval(days=>?)-interval '10 minutes',CURRENT_TIMESTAMP-make_interval(days=>?),600,'COMPLETADO','Fixture sintética QA') RETURNING id_sesion",Long.class,id,days,days,days);
            long exercise=jdbc.queryForObject("INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas) SELECT ?,id_ejercicio,1,nombre,2 FROM ejercicios WHERE codigo=? RETURNING id_sesion_ejercicio",Long.class,session,days==1?"FT045":"FT001");
            for(int number=1;number<=(days==1?10:2);number++)jdbc.update("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones,carga,unidad_carga,carga_kg_normalizada) VALUES (?,?,12,25,'KG',25)",exercise,number);
        }
    }
    @AfterAll static void cleanup() throws Exception {
        if(!SCHEMA.matches("personal_browser_[a-f0-9]{32}")) throw new IllegalArgumentException("Not a test schema");
        try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()) { s.execute("DROP SCHEMA IF EXISTS "+SCHEMA+" CASCADE"); }
        if(!IMAGES.startsWith(Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath()) || !IMAGES.getFileName().toString().equals("fittrack-browser-images-"+SCHEMA)) throw new IllegalArgumentException("Unsafe test image path");
        if(Files.exists(IMAGES)) {
            List<Path> paths;try(var stream=Files.walk(IMAGES)) { paths=stream.sorted(Comparator.reverseOrder()).toList(); }
            for(var path:paths)Files.deleteIfExists(path);
        }
    }
}
