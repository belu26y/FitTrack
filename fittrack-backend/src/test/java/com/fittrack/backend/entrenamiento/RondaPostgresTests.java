package com.fittrack.backend.entrenamiento;

import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import jakarta.servlet.Filter;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import com.fittrack.backend.usuarios.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real PostgreSQL in disposable, uniquely named schemas; never writes public application data. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "FITTRACK_TEST_DB_URL", matches = ".+")
class RondaPostgresTests {
    static final String SCHEMA = "round_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String URL = System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER = System.getenv().getOrDefault("FITTRACK_TEST_DB_USER", "fittrack_app");
    static final String PASSWORD = System.getenv("FITTRACK_DB_PASSWORD");
    static Flyway flyway(String schema) {
        return Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(schema).defaultSchema(schema).target("14").load();
    }
    static final java.nio.file.Path UPLOAD=java.nio.file.Path.of("target","uploads-"+SCHEMA).toAbsolutePath();
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        // Exercise an existing V12 deployment upgrading at Boot startup.
        Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(SCHEMA).defaultSchema(SCHEMA)
                .target("13").load().migrate();
        r.add("fittrack.upload.directory",()->UPLOAD.toString());
        r.add("spring.datasource.url", () -> URL);
        r.add("spring.datasource.username", () -> USER);
        r.add("spring.datasource.password", () -> PASSWORD);
        r.add("spring.datasource.hikari.schema", () -> SCHEMA);
        r.add("spring.flyway.default-schema", () -> SCHEMA);
        r.add("spring.flyway.schemas", () -> SCHEMA);
        r.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }
    @AfterAll static void cleanup() throws Exception {
        dropTestSchema(SCHEMA);
        if(!UPLOAD.startsWith(java.nio.file.Path.of("target").toAbsolutePath()) || !UPLOAD.getFileName().toString().equals("uploads-"+SCHEMA)) throw new IllegalArgumentException("Unsafe test directory");
        if(java.nio.file.Files.exists(UPLOAD)) {
            java.util.List<java.nio.file.Path> paths;
            try(var stream=java.nio.file.Files.walk(UPLOAD)) { paths=stream.sorted(java.util.Comparator.reverseOrder()).toList(); }
            for(var path:paths)java.nio.file.Files.deleteIfExists(path);
        }
    }
    static void dropTestSchema(String schema) throws Exception {
        if (!schema.matches("round_test_[a-f0-9]{32}(_clean|_upgrade)?")) throw new IllegalArgumentException("Not a test schema");
        try (var c = DriverManager.getConnection(URL, USER, PASSWORD); var s = c.createStatement()) {
            s.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate tx;
    MockMvc mvc;
    long user, group, equipment;
    String bearer;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
        user=createUser(); bearer=bearer(user);
        group=jdbc.queryForObject("SELECT id_grupo_muscular FROM grupos_musculares WHERE codigo='PECHO'",Long.class);
        equipment=jdbc.queryForObject("SELECT id_equipamiento FROM equipamientos WHERE codigo='BARRA'",Long.class);
    }
    long createUser() {
        return jdbc.queryForObject("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) SELECT id_rol,?,'TEST-NOT-A-CREDENTIAL',true FROM roles WHERE nombre='USUARIO' RETURNING id_usuario",Long.class,UUID.randomUUID()+"@example.test");
    }
    String bearer(long id) { return tx.execute(s -> "Bearer "+com.fittrack.backend.usuarios.SesionFixture.access(tokens,jdbc,usuarios.findById(id).orElseThrow())); }

    String routineBody() {
        long e=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        return """
          {"nombre":"Routine %s","descripcion":"Notes","grupos":[%d],"ejercicios":[{"idEjercicio":%d,"series":3,"repsMin":8,"repsMax":12,"descanso":60,"unidad":"KG","notas":"Control"}]}
          """.formatted(UUID.randomUUID(),group,e);
    }
    org.springframework.test.web.servlet.ResultActions write(String method,String path,String body) throws Exception {
        var request="POST".equals(method)?post(path):put(path);
        return mvc.perform(request.header("Authorization",bearer).contentType("application/json").content(body));
    }
    long id(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return new tools.jackson.databind.ObjectMapper().readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }
    long routine() throws Exception { return id(write("POST","/api/v1/rutinas",routineBody()).andExpect(status().isCreated())); }
    String plan(long routine,boolean rest) {
        return "{\"nombre\":\"Plan\",\"dias\":["+Arrays.stream(EntrenamientoDto.Dia.values()).map(d -> "{\"dia\":\""+d+"\",\"idRutina\":"+(rest?"null":routine)+",\"descanso\":"+rest+"}").collect(java.util.stream.Collectors.joining(","))+"]}";
    }
    long start() throws Exception { long r=routine(); write("PUT","/api/v1/plan-actual",plan(r,false)).andExpect(status().isOk()); return id(write("POST","/api/v1/sesiones","{}").andExpect(status().isOk())); }
    long exercise(long session) { return jdbc.queryForObject("SELECT id_sesion_ejercicio FROM sesion_ejercicios WHERE id_sesion=?",Long.class,session); }
    String seriesPath(long s,long e,int number) { return "/api/v1/sesiones/"+s+"/ejercicios/"+e+"/series/"+number; }
    String set() { return "{\"repeticiones\":10,\"carga\":100,\"unidad\":\"LB\",\"duracion\":null}"; }
    private void completarSinCarga(long s,int desde) throws Exception {
        for(int i=desde;i<=3;i++) write("PUT",seriesPath(s,exercise(s),i),"{\"repeticiones\":1,\"carga\":0,\"unidad\":\"KG\"}")
            .andExpect(status().isOk());
    }

    String dropSet() { return "{\"repeticiones\":10,\"carga\":8,\"unidad\":\"KG\",\"segmentos\":[{\"repeticiones\":8,\"carga\":6,\"unidad\":\"KG\"},{\"repeticiones\":5,\"carga\":3,\"unidad\":\"KG\"}]}"; }
    @Test void dropsSeOrdenanPersistenYNoDuplicanVolumen() throws Exception {
        long s=start(),e=exercise(s);String path=seriesPath(s,e,1);
        write("PUT",path,dropSet()).andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].registros[0].segmentos[0].orden").value(2)).andExpect(jsonPath("$.ejercicios[0].registros[0].segmentos.length()").value(2));
        write("PUT",path,dropSet()).andExpect(status().isOk());
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM serie_segmentos WHERE id_serie IN (SELECT id_serie FROM series_entrenamiento WHERE id_sesion_ejercicio=?)",Integer.class,e));
        completarSinCarga(s,2);
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.volumen").value(143)).andExpect(jsonPath("$.distribucion[0].realizados").value(1));
        mvc.perform(get("/api/v1/sesiones/"+s).header("Authorization",bearer)).andExpect(jsonPath("$.ejercicios[0].registros[0].segmentos[1].carga").value(3));
    }
    @Test void editaDropsEliminaYConservaSerieNormal() throws Exception {
        long s=start(),e=exercise(s);
        write("PUT",seriesPath(s,e,1),dropSet()).andExpect(status().isOk());
        write("PUT",seriesPath(s,e,1),set()).andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].registros[0].segmentos.length()").value(0));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM serie_segmentos WHERE id_serie IN (SELECT id_serie FROM series_entrenamiento WHERE id_sesion_ejercicio=?)",Integer.class,e));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM series_entrenamiento WHERE id_sesion_ejercicio IN (SELECT id_sesion_ejercicio FROM sesion_ejercicios WHERE id_sesion=?)",Integer.class,s));
    }
    @Test void variosDropsLimiteYValidacionVacios() throws Exception {
        long s=start(),e=exercise(s);
        for(String body:List.of("{}","{\"carga\":0,\"unidad\":\"KG\"}","{\"repeticiones\":10,\"segmentos\":[{}]}",dropSet().replace("\"carga\":6","\"carga\":-1")))
            write("PUT",seriesPath(s,e,1),body).andExpect(status().isBadRequest());
        String many="{\"repeticiones\":10,\"carga\":0,\"unidad\":\"KG\",\"segmentos\":["+String.join(",",Collections.nCopies(63,"{\"repeticiones\":2}"))+"]}";
        write("PUT",seriesPath(s,e,1),many).andExpect(status().isOk());
        write("PUT",seriesPath(s,e,1),many.replace("]}",",{\"repeticiones\":2}]}")).andExpect(status().isBadRequest());
    }
    @Test void extraNumeracionPersistenciaPlantillaIntacta() throws Exception {
        long s=start(),e=exercise(s);
        for(int i=0;i<2;i++)write("POST","/api/v1/sesiones/"+s+"/ejercicios/"+e+"/series","{}").andExpect(status().isOk());
        write("PUT",seriesPath(s,e,5),dropSet()).andExpect(status().isOk());
        mvc.perform(get("/api/v1/sesiones/"+s).header("Authorization",bearer)).andExpect(jsonPath("$.ejercicios[0].series").value(5)).andExpect(jsonPath("$.ejercicios[0].registros[0].numero").value(5));
        assertEquals(3,jdbc.queryForObject("SELECT series_programadas::int FROM rutina_ejercicios WHERE id_rutina=(SELECT id_rutina_origen FROM sesiones_entrenamiento WHERE id_sesion=?)",Integer.class,s));
    }
    @Test void pendingConservaSeriesPermiteVolverYCierraSinInflarDuracion() throws Exception {
        long s=start(),e=exercise(s);
        write("PUT",seriesPath(s,e,1),dropSet()).andExpect(status().isOk());
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"PENDIENTE_COMPLETAR\"}").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PENDIENTE_COMPLETAR"));
        int duration=jdbc.queryForObject("SELECT duracion_segundos FROM sesiones_entrenamiento WHERE id_sesion=?",Integer.class,s);
        mvc.perform(get("/api/v1/sesiones/actual").header("Authorization",bearer)).andExpect(jsonPath("$.id").value(s));
        write("PUT",seriesPath(s,e,2),set()).andExpect(status().isOk());
        completarSinCarga(s,3);
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk()).andExpect(jsonPath("$.duracion").value(duration));
    }
    @Test void pendingPuedeEstarSinSeriesVaciasPersistidas() throws Exception {
        long s=start();write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"PENDIENTE_COMPLETAR\"}").andExpect(status().isOk());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM series_entrenamiento WHERE id_sesion_ejercicio IN (SELECT id_sesion_ejercicio FROM sesion_ejercicios WHERE id_sesion=?)",Integer.class,s));
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.completados").value(0)).andExpect(jsonPath("$.historial[0].estado").value("PENDIENTE_COMPLETAR"));
    }
    @Test void aislamientoDropsExtraYPending() throws Exception {
        long s=start(),e=exercise(s);write("PUT",seriesPath(s,e,1),dropSet()).andExpect(status().isOk());bearer=bearer(createUser());
        write("PUT",seriesPath(s,e,1),dropSet()).andExpect(status().isNotFound());
        write("POST","/api/v1/sesiones/"+s+"/ejercicios/"+e+"/series","{}").andExpect(status().isNotFound());
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"PENDIENTE_COMPLETAR\"}").andExpect(status().isNotFound());
    }
    @Test void chartsUsanCargaFrecuenciaYGruposReales() throws Exception {
        long s=start(),e=exercise(s);
        write("PUT",seriesPath(s,e,1),dropSet()).andExpect(status().isOk());
        completarSinCarga(s,2);
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=CURRENT_DATE-1 WHERE id_sesion=?",s);
        long second=start();
        write("PUT",seriesPath(second,exercise(second),1),"{\"repeticiones\":5,\"carga\":10,\"unidad\":\"KG\"}").andExpect(status().isOk());
        completarSinCarga(second,2);
        write("PUT","/api/v1/sesiones/"+second+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        long exercise=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.completados").value(2)).andExpect(jsonPath("$.volumen").value(193)).andExpect(jsonPath("$.ejercicios[0].id").value(exercise)).andExpect(jsonPath("$.frecuencia[0].sesiones").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/v1/progreso/ejercicios/"+exercise+"/carga").header("Authorization",bearer)).andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].carga").value(10));
        bearer=bearer(createUser());mvc.perform(get("/api/v1/progreso/ejercicios/"+exercise+"/carga").header("Authorization",bearer)).andExpect(jsonPath("$.length()").value(0));
    }
    @Test void contextoIaRequiereObjetivosSinGenerar() throws Exception {
        mvc.perform(get("/api/v1/rutinas/contexto-ia").header("Authorization",bearer)).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/rutinas/propuestas-ia/jornada").header("Authorization",bearer)
                .contentType("application/json").content("{\"objetivos\":[1],\"grupos\":[2],\"minutos\":0}"))
                .andExpect(status().isBadRequest()).andExpect(header().doesNotExist("WWW-Authenticate"));
        mvc.perform(get("/api/v1/usuarios/me").header("Authorization",bearer)).andExpect(status().isOk());
        jdbc.update("INSERT INTO usuarios_objetivos(id_usuario,id_objetivo) SELECT ?,min(id_objetivo) FROM objetivos",user);
        mvc.perform(get("/api/v1/rutinas/contexto-ia").header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.objetivos.length()").value(1)).andExpect(jsonPath("$.disponible").value(false)).andExpect(jsonPath("$.orientativa").value(true));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM rutinas WHERE id_usuario=?",Integer.class,user));
    }
    long custom() throws Exception {
        long eq=jdbc.queryForObject("SELECT min(id_equipamiento) FROM equipamientos",Long.class);
        String b="{\"nombre\":\"Custom "+UUID.randomUUID()+"\",\"dificultad\":\"PRINCIPIANTE\",\"principales\":["+group+"],\"secundarios\":[],\"equipamientos\":["+eq+"],\"multimedia\":[]}";
        return id(write("POST","/api/v1/ejercicios",b).andExpect(status().isCreated()));
    }
    byte[] png() throws Exception { var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",out);return out.toByteArray(); }
    org.springframework.test.web.servlet.ResultActions upload(long id,String name,String type,byte[] bytes) throws Exception {
        return mvc.perform(multipart("/api/v1/ejercicios/"+id+"/imagen").file(new org.springframework.mock.web.MockMultipartFile("archivo",name,type,bytes)).header("Authorization",bearer));
    }
    @Test void uploadValidoLecturaPrivadaReemplazoYEliminacion() throws Exception {
        long c=custom();String first=new tools.jackson.databind.ObjectMapper().readTree(upload(c,"photo.png","image/png",png()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("recursoUrl").asText();
        mvc.perform(get(first).header("Authorization",bearer)).andExpect(status().isOk()).andExpect(content().contentType("image/png")).andExpect(header().string("X-Content-Type-Options","nosniff"));
        mvc.perform(get(first)).andExpect(status().isUnauthorized());
        String own=bearer;bearer=bearer(createUser());mvc.perform(get(first).header("Authorization",bearer)).andExpect(status().isNotFound());upload(c,"photo.png","image/png",png()).andExpect(status().isNotFound());mvc.perform(delete("/api/v1/ejercicios/"+c+"/imagen").header("Authorization",bearer)).andExpect(status().isNotFound());bearer=own;
        upload(c,"replacement.png","image/png",png()).andExpect(status().isOk());mvc.perform(get(first).header("Authorization",bearer)).andExpect(status().isNotFound());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM ejercicios_multimedia WHERE id_ejercicio=? AND activo",Integer.class,c));
        for(int i=0;i<2;i++)mvc.perform(delete("/api/v1/ejercicios/"+c+"/imagen").header("Authorization",bearer)).andExpect(status().isNoContent());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM ejercicios_multimedia WHERE id_ejercicio=? AND activo",Integer.class,c));
    }
    @Test void uploadRechazaTiposTamanoTraversalSistema() throws Exception {
        long c=custom();
        upload(c,"../photo.png","image/png",png()).andExpect(status().isBadRequest());upload(c,"photo.png","image/jpeg",png()).andExpect(status().isBadRequest());upload(c,"photo.svg","image/svg+xml","<svg/>".getBytes()).andExpect(status().isBadRequest());upload(c,"photo.png","image/png","not image".getBytes()).andExpect(status().isBadRequest());upload(c,"photo.png","image/png",new byte[5*1024*1024+1]).andExpect(status().isPayloadTooLarge());
        long system=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);upload(system,"photo.png","image/png",png()).andExpect(status().isNotFound());
    }
    @Test void uploadJpegYWebp() throws Exception {
        long c=custom();var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(5,5,java.awt.image.BufferedImage.TYPE_INT_RGB),"jpg",out);
        upload(c,"photo.jpeg","image/jpeg",out.toByteArray()).andExpect(status().isOk());
        byte[] webp=Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA");
        upload(c,"photo.webp","image/webp",webp).andExpect(status().isOk());
    }
    @Test void migracionV13AV14PreservaSerieNormalYDespliegueLimpio() throws Exception {
        assertEquals(14,jdbc.queryForObject("SELECT max(version::int) FROM flyway_schema_history WHERE version::int<=14",Integer.class));
        String clean=SCHEMA+"_clean",upgrade=SCHEMA+"_upgrade";
        try {
            assertEquals(14,flyway(clean).migrate().migrationsExecuted);flyway(clean).validate();
            Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(upgrade).defaultSchema(upgrade).target("13").load().migrate();
            try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()) {
                s.execute("SET search_path TO "+upgrade);
                s.execute("INSERT INTO usuarios(id_rol,correo,contrasena_hash) SELECT id_rol,'migration@example.test','TEST' FROM roles WHERE nombre='USUARIO'");
                s.execute("INSERT INTO sesiones_entrenamiento(id_usuario) SELECT id_usuario FROM usuarios");
                s.execute("INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio) SELECT s.id_sesion,e.id_ejercicio,1 FROM sesiones_entrenamiento s,ejercicios e WHERE e.codigo='FT001'");
                s.execute("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones,carga,unidad_carga,carga_kg_normalizada) SELECT id_sesion_ejercicio,1,10,8,'KG',8 FROM sesion_ejercicios");
            }
            assertEquals(1,flyway(upgrade).migrate().migrationsExecuted);flyway(upgrade).validate();
            try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement();var rs=s.executeQuery("SELECT sum(carga_kg_normalizada*repeticiones) FROM "+upgrade+".serie_tramos")) { rs.next();assertEquals(new java.math.BigDecimal("80.00"),rs.getBigDecimal(1)); }
        } finally { dropTestSchema(clean);dropTestSchema(upgrade); }
    }
    @Test void imagenLocalSoloSePuedeReferenciarDesdeSuEjercicio() throws Exception {
        long c=custom();String url=new tools.jackson.databind.ObjectMapper().readTree(upload(c,"photo.png","image/png",png()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("recursoUrl").asText();
        long eq=jdbc.queryForObject("SELECT min(id_equipamiento) FROM equipamientos",Long.class);
        String body="{\"nombre\":\"Retained image\",\"dificultad\":\"PRINCIPIANTE\",\"principales\":["+group+"],\"secundarios\":[],\"equipamientos\":["+eq+"],\"multimedia\":[{\"tipo\":\"IMAGEN\",\"recursoUrl\":\""+url+"\"}]}";
        write("PUT","/api/v1/ejercicios/"+c,body).andExpect(status().isOk());
        mvc.perform(get(url).header("Authorization",bearer)).andExpect(status().isOk());
        long other=custom();write("PUT","/api/v1/ejercicios/"+other,body).andExpect(status().isBadRequest());
    }

}
