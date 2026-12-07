package com.fittrack.backend.ejercicios;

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
class EjercicioPostgresTests {
    static final String SCHEMA = "f32_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String URL = System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER = System.getenv().getOrDefault("FITTRACK_TEST_DB_USER", "fittrack_app");
    static final String PASSWORD = System.getenv("FITTRACK_DB_PASSWORD");
    static Flyway flyway(String schema) {
        return Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(schema).defaultSchema(schema).target("12").load();
    }
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        // Upgrade the existing V11 deployment before exercising the API.
        Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(SCHEMA).defaultSchema(SCHEMA)
                .target("11").load().migrate();
        r.add("spring.datasource.url", () -> URL);
        r.add("spring.datasource.username", () -> USER);
        r.add("spring.datasource.password", () -> PASSWORD);
        r.add("spring.datasource.hikari.schema", () -> SCHEMA);
        r.add("spring.flyway.default-schema", () -> SCHEMA);
        r.add("spring.flyway.schemas", () -> SCHEMA);
        r.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }
    @AfterAll static void cleanup() throws Exception { dropTestSchema(SCHEMA); }
    static void dropTestSchema(String schema) throws Exception {
        if (!schema.matches("f32_test_[a-f0-9]{32}(_clean|_upgrade)?")) throw new IllegalArgumentException("Not a test schema");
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
    @Test @org.springframework.transaction.annotation.Transactional
    void soloAdminAgregaEjercicioVisibleEnCatalogoGeneral() throws Exception {
        long admin = createUser();
        jdbc.update("UPDATE usuarios SET id_rol=(SELECT id_rol FROM roles WHERE nombre='ADMINISTRADOR') WHERE id_usuario=?", admin);
        String input = body();
        mvc.perform(post("/api/v1/admin/ejercicios").header("Authorization", bearer).contentType("application/json").content(input))
                .andExpect(status().isForbidden());
        var result = mvc.perform(post("/api/v1/admin/ejercicios").header("Authorization", bearer(admin)).contentType("application/json").content(input))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.origen").value("SISTEMA"))
                .andReturn().getResponse().getContentAsString();
        int id = com.jayway.jsonpath.JsonPath.read(result, "$.id");
        mvc.perform(get("/api/v1/ejercicios/" + id).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.editable").value(false));
        jdbc.update("UPDATE ejercicios SET nombre_en='QA full search unique' WHERE id_ejercicio=?", id);
        mvc.perform(get("/api/v1/admin/ejercicios").header("Authorization", bearer)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/ejercicios").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(jdbc.queryForObject(
                    "SELECT count(*) FROM ejercicios WHERE activo AND es_catalogo_sistema", Integer.class)));
        mvc.perform(get("/api/v1/admin/ejercicios").param("texto", "full search unique").param("idioma", "en").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nombre").value("QA full search unique"))
                .andExpect(jsonPath("$[0].principales[0].id").value((int) group));
        String adminBearer = bearer(admin), adminExercise = "/api/v1/admin/ejercicios/" + id;
        String edited = input.replace("Description", "Descripción editada");
        mvc.perform(put(adminExercise).header("Authorization",bearer).contentType("application/json").content(edited))
                .andExpect(status().isForbidden());
        mvc.perform(put(adminExercise).header("Authorization",adminBearer).contentType("application/json").content(edited))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.descripcion").value("Descripción editada"));
        String routine = """
                {"nombre":"Rutina ejercicio global","grupos":[%d],"ejercicios":[{"idEjercicio":%d,"series":3,
                "descanso":60,"unidad":"KG","notas":""}]}
                """.formatted(group,id);
        var saved = mvc.perform(post("/api/v1/rutinas").header("Authorization",bearer).contentType("application/json").content(routine))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int routineId = com.jayway.jsonpath.JsonPath.read(saved,"$.id");
        String days = Arrays.stream(com.fittrack.backend.entrenamiento.EntrenamientoDto.Dia.values())
                .map(day -> "{\"dia\":\""+day+"\",\"idRutina\":"+routineId+",\"descanso\":false}")
                .collect(java.util.stream.Collectors.joining(","));
        mvc.perform(put("/api/v1/plan-actual").header("Authorization",bearer).contentType("application/json").content("{\"nombre\":\"Plan\",\"dias\":["+days+"]}"))
                .andExpect(status().isOk());
        for (String token : List.of(bearer,adminBearer))
            mvc.perform(patch(adminExercise+"/estado").header("Authorization",token).contentType("application/json").content("{\"activo\":false}"))
                .andExpect(token.equals(bearer) ? status().isForbidden() : status().isNoContent());
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/ejercicios").param("archivados","true").param("texto","full search unique").header("Authorization",adminBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get(adminExercise).header("Authorization",adminBearer)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/rutinas").header("Authorization",bearer).contentType("application/json").content(routine.replace("Rutina ejercicio global","Otra rutina")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/rutinas/"+routineId).header("Authorization",bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].idEjercicio").value(id));
        mvc.perform(post("/api/v1/sesiones").header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("EN_PROGRESO"));
        mvc.perform(patch(adminExercise+"/estado").header("Authorization",adminBearer).contentType("application/json").content("{\"activo\":true}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isOk());
        assertEquals(List.of("CREAR","EDITAR","ARCHIVAR","RESTAURAR"),jdbc.queryForList(
                "SELECT accion FROM auditoria_catalogo_general WHERE id_ejercicio=? AND id_administrador=? ORDER BY id",String.class,id,admin));
        mvc.perform(put("/api/v1/ejercicios/" + id).header("Authorization", bearer).contentType("application/json").content(input))
                .andExpect(status().isNotFound());
    }
    String body() {
        return """
          {"nombre":"Custom %s","descripcion":"Description","instrucciones":"Instructions","dificultad":"INTERMEDIO","principales":[%d],"secundarios":[],"equipamientos":[%d],"multimedia":[]}
          """.formatted(UUID.randomUUID(),group,equipment);
    }
    org.springframework.test.web.servlet.ResultActions save(String method,Long id,String body) throws Exception {
        var req=id==null ? post("/api/v1/ejercicios") : put("/api/v1/ejercicios/"+id);
        return mvc.perform(req.header("Authorization",bearer).contentType("application/json").content(body));
    }
    long create() throws Exception {
        var content=save("POST",null,body()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new tools.jackson.databind.ObjectMapper().readTree(content).get("id").asLong();
    }

    @Test void equipoOtroSeGuardaPorEjercicioYEsCompatibleConClientesAnteriores() throws Exception {
        long otro=jdbc.queryForObject("SELECT id_equipamiento FROM equipamientos WHERE codigo='OTRO'",Long.class);
        String normal=body();
        String anterior=normal.replace("\"equipamientos\":["+equipment+"]","\"equipamientos\":["+equipment+","+otro+"]");
        String nuevo=anterior.replace("\"multimedia\":[]","\"otroEquipamiento\":\"  Trineo   de arrastre  \",\"multimedia\":[]");
        var resultado=save("POST",null,nuevo).andExpect(status().isCreated())
            .andExpect(jsonPath("$.otroEquipamiento").value("Trineo de arrastre"))
            .andExpect(jsonPath("$.equipamientos.length()").value(2)).andReturn();
        long id=new tools.jackson.databind.ObjectMapper().readTree(resultado.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/v1/ejercicios/"+id).param("idioma","en").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.otroEquipamiento").value("Trineo de arrastre"));
        mvc.perform(get("/api/v1/ejercicios").param("origen","PERSONALIZADO").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].otroEquipamiento").value("Trineo de arrastre"));
        save("PUT",id,anterior).andExpect(status().isOk()).andExpect(jsonPath("$.otroEquipamiento").value("Trineo de arrastre"));
        save("PUT",id,nuevo.replace("Trineo   de arrastre","Cuerda de escalada")).andExpect(status().isOk())
            .andExpect(jsonPath("$.otroEquipamiento").value("Cuerda de escalada"));
        for (String invalido : List.of("   ","Barra","Other","a".repeat(101))) {
            save("PUT",id,nuevo.replace("  Trineo   de arrastre  ",invalido)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("EQUIPAMIENTO_PERSONALIZADO_INVALIDO"));
        }
        save("PUT",id,nuevo.replace("\"equipamientos\":["+equipment+","+otro+"]","\"equipamientos\":["+equipment+"]"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("EQUIPAMIENTO_PERSONALIZADO_INVALIDO"));
        save("PUT",id,normal).andExpect(status().isOk()).andExpect(jsonPath("$.otroEquipamiento").isEmpty())
            .andExpect(jsonPath("$.equipamientos.length()").value(1));
        save("PUT",id,anterior).andExpect(status().isOk()).andExpect(jsonPath("$.otroEquipamiento").isEmpty());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM equipamientos WHERE nombre IN ('Trineo de arrastre','Cuerda de escalada')",Integer.class));
    }

    @Test void catalogoInicialRelacionesYMetadata() throws Exception {
        assertEquals(118,jdbc.queryForObject("SELECT count(*) FROM ejercicios WHERE es_catalogo_sistema",Integer.class));
        assertEquals(13,jdbc.queryForObject("SELECT count(*) FROM grupos_musculares WHERE es_catalogo_sistema",Integer.class));
        assertEquals(17,jdbc.queryForObject("SELECT count(*) FROM equipamientos",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM ejercicios e WHERE es_catalogo_sistema AND (NOT EXISTS(SELECT 1 FROM ejercicios_musculos m WHERE m.id_ejercicio=e.id_ejercicio AND tipo_participacion='PRINCIPAL') OR NOT EXISTS(SELECT 1 FROM ejercicios_equipamientos q WHERE q.id_ejercicio=e.id_ejercicio))",Integer.class));
        mvc.perform(get("/api/v1/ejercicios/metadata").header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.grupos.length()").value(13)).andExpect(jsonPath("$.equipamientos.length()").value(17));
    }
    @Test void listadoPaginadoYDetalleSinInstruccionesEnCards() throws Exception {
        mvc.perform(get("/api/v1/ejercicios?tamano=5&pagina=1").header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.contenido.length()").value(5)).andExpect(jsonPath("$.total").value(118)).andExpect(jsonPath("$.pagina").value(1)).andExpect(jsonPath("$.contenido[0].instrucciones").isEmpty());
        long id=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.editable").value(false)).andExpect(jsonPath("$.principales[0].codigo").value("PECHO")).andExpect(jsonPath("$.secundarios.length()").value(2)).andExpect(jsonPath("$.instrucciones").isNotEmpty()).andExpect(header().string("Cache-Control","no-store"));
    }
    @ParameterizedTest @CsvSource({"texto,PRESS", "dificultad,AVANZADO", "origen,SISTEMA"})
    void filtrosIndividuales(String key,String value) throws Exception {
        mvc.perform(get("/api/v1/ejercicios").param(key,value).header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0]").exists());
    }
    @Test void grupoEquipamientoYFiltrosCombinados() throws Exception {
        for(String query:List.of("grupo="+group,"equipamiento="+equipment,"texto=PRESS&grupo="+group+"&equipamiento="+equipment+"&dificultad=INTERMEDIO&origen=SISTEMA"))
            mvc.perform(get("/api/v1/ejercicios?"+query).header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0]").exists());
        mvc.perform(get("/api/v1/ejercicios?texto=zzzz_no_matches").header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
    }
    @Test void crearActualizarArchivarIdempotente() throws Exception {
        long id=create(); String json=body();
        save("PUT",id,json).andExpect(status().isOk()).andExpect(jsonPath("$.editable").value(true)).andExpect(jsonPath("$.origen").value("PERSONALIZADO"));
        save("PUT",id,json).andExpect(status().isOk());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM ejercicios_musculos WHERE id_ejercicio=?",Integer.class,id));
        for(int i=0;i<2;i++) mvc.perform(delete("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/ejercicios?origen=PERSONALIZADO").header("Authorization",bearer)).andExpect(jsonPath("$.total").value(0));
        assertFalse(jdbc.queryForObject("SELECT activo FROM ejercicios WHERE id_ejercicio=?",Boolean.class,id));
    }
    @Test void archivoDeEjerciciosEsPrivadoYReversible() throws Exception {
        long id=create();
        String owner=bearer;
        mvc.perform(delete("/api/v1/ejercicios/"+id).header("Authorization",owner)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/ejercicios/archivados").header("Authorization",owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        String other=bearer(createUser());
        mvc.perform(get("/api/v1/ejercicios/archivados").header("Authorization",other))
            .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(put("/api/v1/ejercicios/"+id+"/restaurar").header("Authorization",other))
            .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/ejercicios/"+id+"/restaurar").header("Authorization",owner))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",owner)).andExpect(status().isOk());
    }
    @Test void usuarioAjenoNoPuedeVerEditarNiArchivar() throws Exception {
        long id=create(); bearer=bearer(createUser());
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isNotFound());
        save("PUT",id,body()).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/ejercicios?origen=PERSONALIZADO").header("Authorization",bearer)).andExpect(jsonPath("$.total").value(0));
        assertTrue(jdbc.queryForObject("SELECT activo FROM ejercicios WHERE id_ejercicio=?",Boolean.class,id));
    }
    @Test void noEditarNiArchivarSistemaYRequiereAutenticacion() throws Exception {
        long id=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        save("PUT",id,body()).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/ejercicios/"+id).header("Authorization",bearer)).andExpect(status().isNotFound());
        for(String path:List.of("/api/v1/ejercicios","/api/v1/ejercicios/metadata","/api/v1/ejercicios/"+id)) mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }
    @Test void validaCamposRelacionesYRollback() throws Exception {
        String b=body();
        for(String invalid:List.of(b.replaceFirst("Custom [^\"]+"," "),b.replace("INTERMEDIO","INVALIDO"),b.replace("\"principales\":["+group+"]","\"principales\":[]"),b.replace("\"secundarios\":[]","\"secundarios\":["+group+"]"),b.replace("\"equipamientos\":["+equipment+"]","\"equipamientos\":[99999999]"),b.replace("\"principales\":["+group+"]","\"principales\":[99999999]")))
            save("POST",null,invalid).andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM ejercicios WHERE id_creador_usuario=?",Integer.class,user));
    }
    @Test void noConfiaEnPropietarioYSistemaDelCliente() throws Exception {
        save("POST",null,body().replace("{","{\"idUsuario\":999,\"es_catalogo_sistema\":true,")).andExpect(status().isCreated()).andExpect(jsonPath("$.editable").value(true)).andExpect(jsonPath("$.origen").value("PERSONALIZADO"));
        assertEquals(user,jdbc.queryForObject("SELECT id_creador_usuario FROM ejercicios WHERE id_creador_usuario=?",Long.class,user));
    }
    @Test void nombreDuplicadoInsensibleAMayusculasInclusoArchivado() throws Exception {
        String b=body(); save("POST",null,b).andExpect(status().isCreated());
        save("POST",null,b.replace("Custom","CUSTOM")).andExpect(status().isConflict());
    }
    @Test void gruposPrivadosAjenosNoSePuedenUsar() throws Exception {
        long id=jdbc.queryForObject("INSERT INTO grupos_musculares(nombre,id_creador_usuario) VALUES ('Privado',?) RETURNING id_grupo_muscular",Long.class,createUser());
        save("POST",null,body().replace("\"principales\":["+group+"]","\"principales\":["+id+"]")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/ejercicios/metadata").header("Authorization",bearer)).andExpect(jsonPath("$.grupos[?(@.id == "+id+")]").isEmpty());
    }
    @Test void multimediaActivaOrdenadaYValidaURLs() throws Exception {
        String b=body().replace("\"multimedia\":[]","\"multimedia\":[{\"tipo\":\"GIF\",\"recursoUrl\":\"https://example.test/demo.gif\",\"descripcion\":\"Demo\"}]");
        save("POST",null,b).andExpect(status().isCreated()).andExpect(jsonPath("$.multimedia[0].orden").value(1));
        save("POST",null,b.replace("https://example.test/demo.gif","javascript:alert(1)")).andExpect(status().isBadRequest());
    }
    @ParameterizedTest @CsvSource({"pagina,-1","tamano,0","tamano,61","dificultad,INVALIDO","origen,INVALIDO","grupo,text"})
    void parametrosInvalidos(String key,String value) throws Exception {
        mvc.perform(get("/api/v1/ejercicios").param(key,value).header("Authorization",bearer)).andExpect(status().isBadRequest());
    }
    @Test void instalacionLimpiaYUpgradeV11AV12ConservanDatos() throws Exception {
        assertEquals(12,jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE success AND version::int<=12",Integer.class));
        for(boolean upgrade:List.of(false,true)) {
            String schema=SCHEMA+(upgrade ? "_upgrade" : "_clean");
            try {
                if(upgrade) {
                    Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(schema).defaultSchema(schema).target("11").load().migrate();
                    try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var statement=c.createStatement()) {
                        statement.execute("INSERT INTO "+schema+".ejercicios(nombre,es_catalogo_sistema) VALUES ('Legacy preserved',true)");
                    }
                }
                var f=flyway(schema); assertEquals(upgrade ? 1 : 12,f.migrate().migrationsExecuted); f.validate();
                try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement();var rs=s.executeQuery("SELECT count(*) FROM "+schema+".ejercicios WHERE es_catalogo_sistema")) { rs.next(); assertEquals(upgrade ? 49 : 48,rs.getInt(1)); }
            } finally { dropTestSchema(schema); }
        }
    }
    @Test void inglesTraduceCatalogoYBuscaNombresEnAmbosIdiomas() throws Exception {
        long id=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        mvc.perform(get("/api/v1/ejercicios/"+id+"?idioma=en").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Barbell bench press"))
            .andExpect(jsonPath("$.instrucciones").value(org.hamcrest.Matchers.containsString("Plant your feet")));
        for(String text:List.of("barbell bench press","press banca con barra"))
            mvc.perform(get("/api/v1/ejercicios").param("idioma","en").param("texto",text).header("Authorization",bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].nombre").value("Barbell bench press"));
    }

    @Test void cienIdentidadesFuenteYNuevasRelacionesCompletas() {
        assertEquals(100,jdbc.queryForObject("SELECT count(*) FROM ejercicios WHERE es_catalogo_sistema AND codigo_dataset IS NOT NULL",Integer.class));
        assertEquals(18,jdbc.queryForObject("SELECT count(*) FROM ejercicios WHERE es_catalogo_sistema AND codigo_dataset IS NULL",Integer.class));
        assertEquals(119,jdbc.queryForObject("SELECT count(*) FROM ejercicios_musculos m JOIN ejercicios e USING(id_ejercicio) WHERE e.codigo=e.codigo_dataset",Integer.class));
        assertEquals(86,jdbc.queryForObject("SELECT count(*) FROM ejercicios_equipamientos m JOIN ejercicios e USING(id_ejercicio) WHERE e.codigo=e.codigo_dataset",Integer.class));
        assertEquals(0,jdbc.queryForObject("""
            SELECT count(*) FROM ejercicios e WHERE e.codigo=e.codigo_dataset AND (
             (SELECT count(*) FROM ejercicios_musculos m WHERE m.id_ejercicio=e.id_ejercicio)<>jsonb_array_length(e.atributos_dataset->'MUSCULOS')
             OR (SELECT count(*) FROM ejercicios_equipamientos q WHERE q.id_ejercicio=e.id_ejercicio)<>jsonb_array_length(e.atributos_dataset->'EQUIPAMIENTO'))
            """,Integer.class));
        assertEquals("FT009",jdbc.queryForObject("SELECT codigo FROM ejercicios WHERE codigo_dataset='E001'",String.class));
        assertEquals("FT015",jdbc.queryForObject("SELECT codigo FROM ejercicios WHERE codigo_dataset='E061'",String.class));
    }

    @ParameterizedTest @CsvSource({"E001","E030","E061","E100"})
    void buscarAbrirFiltrarYUsarEnRutina(String codigo) throws Exception {
        var exercise=jdbc.queryForMap("SELECT id_ejercicio,nombre,nivel_dificultad FROM ejercicios WHERE codigo_dataset=?",codigo);
        long id=((Number)exercise.get("id_ejercicio")).longValue();
        long muscle=jdbc.queryForObject("SELECT id_grupo_muscular FROM ejercicios_musculos WHERE id_ejercicio=? AND tipo_participacion='PRINCIPAL' LIMIT 1",Long.class,id);
        long equip=jdbc.queryForObject("SELECT id_equipamiento FROM ejercicios_equipamientos WHERE id_ejercicio=? LIMIT 1",Long.class,id);
        mvc.perform(get("/api/v1/ejercicios").param("texto",exercise.get("nombre").toString())
                .param("grupo",""+muscle).param("equipamiento",""+equip).param("dificultad",exercise.get("nivel_dificultad").toString())
                .param("origen","SISTEMA").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[?(@.id == "+id+")]").isNotEmpty());
        mvc.perform(get("/api/v1/ejercicios/"+id).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.icono").isNotEmpty());
        mvc.perform(get("/api/v1/ejercicios/"+id).param("idioma","en").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").isNotEmpty());
        String body="""
            {"nombre":"Dataset %s","descripcion":"Prueba aislada","grupos":[%d],
             "ejercicios":[{"idEjercicio":%d,"series":3,"repsMin":8,"repsMax":12,"descanso":60,"unidad":"KG","notas":""}]}
            """.formatted(codigo,muscle,id);
        mvc.perform(post("/api/v1/rutinas").header("Authorization",bearer).contentType("application/json").content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.ejercicios[0].idEjercicio").value(id));
    }

    @Test void paginarTodosSinDuplicarYAislarPrivadosConMismoNombreFuente() throws Exception {
        long own=create();
        long other=jdbc.queryForObject("INSERT INTO ejercicios(nombre,id_creador_usuario) VALUES ('Plancha lateral',?) RETURNING id_ejercicio",Long.class,createUser());
        Set<Long> ids=new HashSet<>();
        var mapper=new tools.jackson.databind.ObjectMapper();
        for(int page=0;page<10;page++) {
            var response=mvc.perform(get("/api/v1/ejercicios").param("pagina",""+page).param("tamano","12").header("Authorization",bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(119)).andReturn().getResponse();
            for(var item:mapper.readTree(response.getContentAsString()).get("contenido")) assertTrue(ids.add(item.get("id").asLong()));
        }
        assertEquals(119,ids.size());assertTrue(ids.contains(own));assertFalse(ids.contains(other));
        mvc.perform(get("/api/v1/ejercicios/"+other).header("Authorization",bearer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/ejercicios").param("origen","SISTEMA").header("Authorization",bearer)).andExpect(jsonPath("$.total").value(118));
        mvc.perform(get("/api/v1/ejercicios").param("origen","PERSONALIZADO").header("Authorization",bearer)).andExpect(jsonPath("$.total").value(1));
    }

    @Test void v17LimpiaUpgradeIdempotenciaYChecksumHistorico() throws Exception {
        for(boolean upgrade:List.of(false,true)) {
            String schema=SCHEMA+(upgrade ? "_upgrade" : "_clean");
            var configuration=Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(schema).defaultSchema(schema);
            try {
                if(upgrade) configuration.target("16").load().migrate();
                Map<Long,String> originals=new HashMap<>();
                try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()) {
                    if(upgrade) try(var rs=s.executeQuery("SELECT id_ejercicio,row_to_json(e)::text FROM "+schema+".ejercicios e")) {
                        while(rs.next()) originals.put(rs.getLong(1),rs.getString(2));
                    }
                }
                var f=Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(schema).defaultSchema(schema).target("17").load();
                assertEquals(upgrade ? 1 : 17,f.migrate().migrationsExecuted);f.validate();
                assertEquals(0,f.migrate().migrationsExecuted);
                try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()) {
                    c.setAutoCommit(false);s.execute("SET search_path TO "+schema);
                    var script=java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/db/migration/V17__completar_catalogo_ejercicios_sistema.sql"));
                    s.execute(script);c.commit();
                    try(var rs=s.executeQuery("SELECT count(*) FROM "+schema+".ejercicios WHERE es_catalogo_sistema")) {rs.next();assertEquals(118,rs.getInt(1));}
                    if(upgrade) try(var rs=s.executeQuery("SELECT id_ejercicio,(to_jsonb(e)-'codigo_dataset'-'atributos_dataset')::text FROM "+schema+".ejercicios e WHERE codigo LIKE 'FT%'")) {
                        var mapper=new tools.jackson.databind.ObjectMapper();
                        while(rs.next()) assertEquals(mapper.readTree(originals.get(rs.getLong(1))),mapper.readTree(rs.getString(2)));
                    }
                }
            } finally {dropTestSchema(schema);}
        }
    }

}
