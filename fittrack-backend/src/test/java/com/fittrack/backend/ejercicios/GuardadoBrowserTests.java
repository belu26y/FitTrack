package com.fittrack.backend.ejercicios;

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
    "server.port=18082", "fittrack.cors.allowed-origins=http://127.0.0.1:18083"})
@ActiveProfiles("test")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@EnabledIfEnvironmentVariable(named="FITTRACK_BROWSER_QA",matches="true")
class GuardadoBrowserTests {
    static final String SCHEMA="guardar_browser_"+UUID.randomUUID().toString().replace("-","");
    static final Path IMAGES=Path.of(System.getProperty("java.io.tmpdir"),"fittrack-browser-images-"+SCHEMA).toAbsolutePath();
    static final String URL=System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER=System.getenv().getOrDefault("FITTRACK_TEST_DB_USER","fittrack_app");
    static final String PASSWORD=System.getenv("FITTRACK_DB_PASSWORD");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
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
            return Map.of("accessToken",com.fittrack.backend.usuarios.SesionFixture.access(tokens,jdbc,u),"refreshToken","BROWSER-QA-ONLY","tipoToken","Bearer",
                "usuario",Map.of("idUsuario",id,"correo",u.getCorreo(),"rol","USUARIO"));
        });
    }

    @Test void navegadorGuardaEjercicioConYSinImagen() throws Exception {
        long id=user();
        Path root=Path.of(System.getProperty("user.dir")).toAbsolutePath().getParent(),output=root.resolve("evidencias/guardar");Files.createDirectories(output);
        Files.writeString(output.resolve("runtime.json"),new tools.jackson.databind.ObjectMapper().writeValueAsString(Map.of("primary",identity(id))));
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(120,200,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",output.resolve("upload.png").toFile());
        Files.writeString(output.resolve("invalid.png"),"not a PNG");
        var process=new ProcessBuilder("node","fittrack-frontend/scripts/exercise-save-browser.cjs").directory(root.toFile()).redirectErrorStream(true).redirectOutput(output.resolve("browser.log").toFile()).start();
        try {assertTrue(process.waitFor(90,TimeUnit.SECONDS));assertEquals(0,process.exitValue(),Files.readString(output.resolve("browser.log")));}
        finally {if(process.isAlive())process.destroyForcibly();Files.deleteIfExists(output.resolve("runtime.json"));}
        assertEquals(3,jdbc.queryForObject("SELECT count(*) FROM ejercicios WHERE id_creador_usuario=?",Integer.class,id));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM ejercicios_multimedia m JOIN ejercicios e USING(id_ejercicio) WHERE e.id_creador_usuario=? AND m.activo AND m.recurso_url LIKE '/api/v1/%'",Integer.class,id));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM ejercicios_multimedia m JOIN ejercicios e USING(id_ejercicio) WHERE e.id_creador_usuario=? AND e.nombre='QA guardar imagen invalida' AND m.activo",Integer.class,id));
        Files.writeString(output.resolve("postgres.json"),"{\"ejerciciosPropios\":3,\"imagenesActivas\":1}");
    }
    @AfterAll static void cleanup() throws Exception {
        if(!SCHEMA.matches("guardar_browser_[a-f0-9]{32}")) throw new IllegalArgumentException("Not a test schema");
        try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()) { s.execute("DROP SCHEMA IF EXISTS "+SCHEMA+" CASCADE"); }
        if(!IMAGES.startsWith(Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath()) || !IMAGES.getFileName().toString().equals("fittrack-browser-images-"+SCHEMA)) throw new IllegalArgumentException("Unsafe test image path");
        if(Files.exists(IMAGES)) {
            List<Path> paths;try(var stream=Files.walk(IMAGES)) { paths=stream.sorted(Comparator.reverseOrder()).toList(); }
            for(var path:paths)Files.deleteIfExists(path);
        }
    }
}
