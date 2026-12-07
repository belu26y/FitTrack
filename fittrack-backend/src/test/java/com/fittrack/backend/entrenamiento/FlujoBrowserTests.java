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
    "server.port=18080", "fittrack.cors.allowed-origins=http://127.0.0.1:18081"})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="FITTRACK_BROWSER_QA",matches="true")
class FlujoBrowserTests {
    static final String SCHEMA="flow_browser_"+UUID.randomUUID().toString().replace("-","");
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
    @Test void navegadorRealCompletaFlujoEnSeisConfiguraciones() throws Exception {
        long other=user();
        var cuentas=new LinkedHashMap<String,Map<String,Object>>();
        for(String caso:List.of("desktop-light","desktop-dark","desktop-system","mobile-light","mobile-dark","mobile-system")) {
            long id=user();
            prepararCuenta(id);
            cuentas.put(caso,identity(id));
        }
        jdbc.update("INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje) VALUES (?,'SISTEMA','Aviso privado QA','Solo otro usuario')",other);
        Path root=Path.of(System.getProperty("user.dir")).toAbsolutePath().getParent();
        Path output=root.resolve("evidencias/validacion-web-etapa2");Files.createDirectories(output);
        Files.writeString(output.resolve("runtime.json"),new tools.jackson.databind.ObjectMapper().writeValueAsString(Map.of("cuentas",cuentas,"other",identity(other))));
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",output.resolve("upload.png").toFile());
        for(int[] shape:List.of(new int[]{1200,600},new int[]{600,1200},new int[]{800,800})) {
            String label=shape[0]>shape[1]?"horizontal":shape[0]<shape[1]?"vertical":"square";
            var image=new java.awt.image.BufferedImage(shape[0],shape[1],java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics=image.createGraphics();
            graphics.setColor(new java.awt.Color(90,40,160));graphics.fillRect(0,0,shape[0],shape[1]);
            graphics.setColor(java.awt.Color.CYAN);graphics.fillRect(0,0,shape[0]/2,shape[1]/2);
            graphics.setColor(java.awt.Color.PINK);graphics.fillRect(shape[0]/2,shape[1]/2,shape[0]/2,shape[1]/2);
            graphics.setColor(java.awt.Color.WHITE);graphics.setStroke(new java.awt.BasicStroke(12));graphics.drawRect(10,10,shape[0]-20,shape[1]-20);
            graphics.setFont(new java.awt.Font("SansSerif",java.awt.Font.BOLD,36));graphics.drawString(label,35,70);graphics.dispose();
            javax.imageio.ImageIO.write(image,"png",output.resolve("upload-"+label+".png").toFile());
        }
        Path log=output.resolve("browser.log");
        var process=new ProcessBuilder("node","fittrack-frontend/scripts/flow-browser.cjs").directory(root.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try { assertTrue(process.waitFor(240,TimeUnit.SECONDS),"Browser QA timed out");assertEquals(0,process.exitValue(),Files.readString(log)); }
        finally { if(process.isAlive()) process.destroyForcibly();Files.deleteIfExists(output.resolve("runtime.json")); }
        assertEquals(6,jdbc.queryForObject("SELECT count(*) FROM sesiones_entrenamiento WHERE finalizado_en IS NOT NULL",Integer.class));
    }
    private void prepararCuenta(long id) {
        for(String title:List.of("Aviso QA","Segundo aviso QA"))
            jdbc.update("INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje) VALUES (?,'SISTEMA',?,'Mensaje de prueba aislado')",id,title);
        jdbc.update("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento) VALUES (?,'Cuenta QA','1995-06-15')",id);
        jdbc.update("INSERT INTO usuarios_objetivos(id_usuario,id_objetivo) SELECT ?,min(id_objetivo) FROM objetivos",id);
        for(int i=0;i<8;i++) {
            long previo=jdbc.queryForObject("""
                INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,duracion_segundos,estado,nombre_rutina_snapshot)
                VALUES (?,CURRENT_DATE-?,CURRENT_TIMESTAMP-make_interval(days=>?,mins=>10),
                    CURRENT_TIMESTAMP-make_interval(days=>?),600,'COMPLETADO','Histórico QA') RETURNING id_sesion
                """,Long.class,id,1+7*i,1+7*i,1+7*i);
            for(String codigo:List.of("FT040","FT021")) {
                long ejercicio=jdbc.queryForObject("""
                    INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas)
                    SELECT ?,id_ejercicio,?,nombre,1 FROM ejercicios WHERE codigo=? RETURNING id_sesion_ejercicio
                    """,Long.class,previo,codigo.equals("FT040")?1:2,codigo);
                int carga=codigo.equals("FT040")?20-i:10;
                jdbc.update("""
                    INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones,carga,unidad_carga,carga_kg_normalizada)
                    VALUES (?,1,10,?,'KG',?)
                    """,ejercicio,carga,carga);
            }
        }
    }
    @AfterAll static void cleanup() throws Exception {
        if(!SCHEMA.matches("flow_browser_[a-f0-9]{32}")) throw new IllegalArgumentException("Not a test schema");
        try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()) { s.execute("DROP SCHEMA IF EXISTS "+SCHEMA+" CASCADE"); }
        if(!IMAGES.startsWith(Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath()) || !IMAGES.getFileName().toString().equals("fittrack-browser-images-"+SCHEMA)) throw new IllegalArgumentException("Unsafe test image path");
        if(Files.exists(IMAGES)) {
            List<Path> paths;try(var stream=Files.walk(IMAGES)) { paths=stream.sorted(Comparator.reverseOrder()).toList(); }
            for(var path:paths)Files.deleteIfExists(path);
        }
    }
}
