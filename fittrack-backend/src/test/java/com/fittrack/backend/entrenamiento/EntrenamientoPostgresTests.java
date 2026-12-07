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
class EntrenamientoPostgresTests {
    static final String SCHEMA = "flow_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String URL = System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER = System.getenv().getOrDefault("FITTRACK_TEST_DB_USER", "fittrack_app");
    static final String PASSWORD = System.getenv("FITTRACK_DB_PASSWORD");
    static Flyway flyway(String schema) {
        return Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(schema).defaultSchema(schema).target("13").load();
    }
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        // Exercise an existing V12 deployment upgrading at Boot startup.
        Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(SCHEMA).defaultSchema(SCHEMA)
                .target("12").load().migrate();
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
        if (!schema.matches("flow_test_[a-f0-9]{32}(_clean|_upgrade)?")) throw new IllegalArgumentException("Not a test schema");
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

    @Test
    @org.springframework.transaction.annotation.Transactional
    void planVigenteDesdeLaFechaLocalAunquePostgresYaEsteEnOtroDia() throws Exception {
        jdbc.queryForObject("SELECT set_config('TimeZone','Pacific/Kiritimati',true)",String.class);
        String zona = "?zona=Pacific/Pago_Pago";
        long rutina = routine();
        var hoy = java.time.LocalDate.now(java.time.ZoneId.of("Pacific/Pago_Pago"));
        var ayer = hoy.minusDays(1);
        var manana = hoy.plusDays(1);
        var dias = EntrenamientoDto.Dia.values();
        assertTrue(jdbc.queryForObject("SELECT CURRENT_DATE",java.time.LocalDate.class).isAfter(hoy));
        var mapper = new tools.jackson.databind.ObjectMapper();
        java.util.function.Function<java.time.LocalDate,EntrenamientoDto.Plan> planPara = fecha ->
                new EntrenamientoDto.Plan("Semana",Arrays.stream(dias).map(dia ->
                        dia == dias[fecha.getDayOfWeek().getValue()-1]
                                ? new EntrenamientoDto.DiaPlan(dia,rutina,false)
                                : new EntrenamientoDto.DiaPlan(dia,null,true)).toList());
        String planManana = mapper.writeValueAsString(planPara.apply(manana));
        write("PUT","/api/v1/plan-actual"+zona,planManana).andExpect(status().isOk());
        mvc.perform(get("/api/v1/entrenamiento-hoy"+zona).header("Authorization",bearer))
                .andExpect(jsonPath("$.estado").value("DESCANSO"));
        String planHoy = mapper.writeValueAsString(planPara.apply(hoy));
        write("PUT","/api/v1/plan-actual"+zona,planHoy).andExpect(status().isOk());
        assertEquals(hoy,jdbc.queryForObject("SELECT fecha_inicio FROM planes_entrenamiento WHERE id_usuario=? AND estado='ACTIVO'",java.time.LocalDate.class,user));
        var repo = context.getBean(EntrenamientoRepository.class);
        assertEquals("SIN_PLAN",repo.today(user,ayer).get("estado"));
        assertEquals("RUTINA",repo.today(user,hoy.plusWeeks(1)).get("estado"));
        mvc.perform(get("/api/v1/entrenamiento-hoy"+zona).header("Authorization",bearer))
                .andExpect(jsonPath("$.rutina.id").value(rutina));
        mvc.perform(get("/api/v1/entrenamiento-hoy"+zona).header("Authorization",bearer(createUser())))
                .andExpect(jsonPath("$.estado").value("SIN_PLAN"));
        long sesion = id(write("POST","/api/v1/sesiones"+zona,"{}").andExpect(status().isOk()));
        write("PUT",seriesPath(sesion,exercise(sesion),1),set()).andExpect(status().isOk());
        write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isBadRequest());
        completarRestantes(sesion);
        write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/entrenamiento-hoy"+zona).header("Authorization",bearer))
                .andExpect(jsonPath("$.estado").value("COMPLETADO")).andExpect(jsonPath("$.racha").value(1));
        write("POST","/api/v1/sesiones"+zona,"{}").andExpect(status().isConflict());
        write("PUT","/api/v1/plan-actual"+zona,planManana).andExpect(status().isConflict());

        var inicio = hoy.plusWeeks(2);
        repo.savePlan(user,planPara.apply(inicio),inicio);
        assertEquals("SIN_PLAN",repo.today(user,inicio.minusDays(1)).get("estado"));
        assertEquals("RUTINA",repo.today(user,inicio).get("estado"));
        assertEquals("DESCANSO",repo.today(user,inicio.plusDays(1)).get("estado"));
        assertEquals("RUTINA",repo.today(user,inicio.plusWeeks(1)).get("estado"));
    }
    long exercise(long session) { return jdbc.queryForObject("SELECT id_sesion_ejercicio FROM sesion_ejercicios WHERE id_sesion=?",Long.class,session); }
    String seriesPath(long s,long e,int number) { return "/api/v1/sesiones/"+s+"/ejercicios/"+e+"/series/"+number; }
    String set() { return "{\"repeticiones\":10,\"carga\":100,\"unidad\":\"LB\",\"duracion\":null}"; }
    private void completarRestantes(long sesion) throws Exception {
        long e=exercise(sesion);
        for(int i=2;i<=3;i++) write("PUT",seriesPath(sesion,e,i),"{\"repeticiones\":1,\"carga\":0,\"unidad\":\"KG\"}")
            .andExpect(status().isOk());
    }
    @Test void quitarSeriesSoloDeLaSesionEditable() throws Exception {
        long session=start(), exercise=exercise(session);
        write("PUT",seriesPath(session,exercise,1),set().replace("}",",\"segmentos\":[{\"repeticiones\":6,\"carga\":20,\"unidad\":\"KG\"}]}"))
                .andExpect(status().isOk());
        write("PUT",seriesPath(session,exercise,3),set()).andExpect(status().isOk());
        mvc.perform(delete(seriesPath(session,exercise,1))
                .header("Authorization",bearer(createUser()))).andExpect(status().isNotFound());
        mvc.perform(delete(seriesPath(session,exercise,1))
                .header("Authorization",bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].series").value(2))
                .andExpect(jsonPath("$.ejercicios[0].registros[0].numero").value(2));
        assertEquals(0,jdbc.queryForObject("""
                SELECT count(*) FROM serie_segmentos seg JOIN series_entrenamiento s USING (id_serie)
                WHERE s.id_sesion_ejercicio=?
                """,Integer.class,exercise));
        var deleteRemaining=delete(seriesPath(session,exercise,1))
                .header("Authorization",bearer);
        mvc.perform(deleteRemaining).andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].series").value(1));
        mvc.perform(deleteRemaining).andExpect(status().isBadRequest());
        write("PUT","/api/v1/sesiones/"+session+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        mvc.perform(deleteRemaining).andExpect(status().isConflict());
    }
    @Test void archivoMovilRespetaPlanYPropiedad() throws Exception {
        long r=routine();
        write("PUT","/api/v1/plan-actual",plan(r,false)).andExpect(status().isOk());
        write("PUT","/api/v1/rutinas/"+r+"/archivar","{}").andExpect(status().isConflict());
        write("PUT","/api/v1/plan-actual",plan(r,true)).andExpect(status().isOk());
        write("PUT","/api/v1/rutinas/"+r+"/archivar","{}").andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/rutinas/archivadas").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(r));
        String owner=bearer;
        bearer=bearer(createUser());
        write("PUT","/api/v1/rutinas/"+r+"/restaurar","{}").andExpect(status().isNotFound());
        bearer=owner;
        write("PUT","/api/v1/rutinas/"+r+"/restaurar","{}").andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/rutinas/"+r).header("Authorization",bearer))
            .andExpect(status().isOk());
    }
    @Test void listadoVacioYCRUD() throws Exception {
        mvc.perform(get("/api/v1/rutinas").header("Authorization",bearer)).andExpect(jsonPath("$.length()").value(0));
        long r=routine();
        mvc.perform(get("/api/v1/rutinas/"+r).header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].series").value(3));
        write("PUT","/api/v1/rutinas/"+r,routineBody()).andExpect(status().isOk());
        write("PUT","/api/v1/plan-actual",plan(r,false)).andExpect(status().isOk());
        for(int i=0;i<2;i++)mvc.perform(delete("/api/v1/rutinas/"+r).header("Authorization",bearer)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/rutinas").header("Authorization",bearer)).andExpect(jsonPath("$.length()").value(0));
        assertEquals(7,jdbc.queryForObject("SELECT count(*) FROM plan_dias WHERE es_descanso AND id_plan IN(SELECT id_plan FROM planes_entrenamiento WHERE id_usuario=?)",Integer.class,user));
    }
    @ParameterizedTest @CsvSource({"null,null","8,null","null,12","8,12"})
    void repeticionesPrevistasOpcionales(String min, String max) throws Exception {
        String body=routineBody().replace("\"repsMin\":8,\"repsMax\":12","\"repsMin\":"+min+",\"repsMax\":"+max);
        long routine=id(write("POST","/api/v1/rutinas",body).andExpect(status().isCreated()));
        String path="/api/v1/rutinas/"+routine;
        write("PUT",path,body).andExpect(status().isOk());
        var read=mvc.perform(get(path).header("Authorization",bearer)).andExpect(status().isOk());
        var mapper=new tools.jackson.databind.ObjectMapper();
        var exercise=mapper.readTree(read.andReturn().getResponse().getContentAsString()).get("ejercicios").get(0);
        assertEquals(min,exercise.get("repsMin").toString());
        assertEquals(max,exercise.get("repsMax").toString());
        write("PUT","/api/v1/plan-actual",plan(routine,false)).andExpect(status().isOk());
        var started=write("POST","/api/v1/sesiones","{}").andExpect(status().isOk());
        long session=id(started);
        var planned=mapper.readTree(started.andReturn().getResponse().getContentAsString()).get("ejercicios").get(0);
        assertEquals(min,planned.get("repsMin").toString());
        assertEquals(max,planned.get("repsMax").toString());
        started.andExpect(jsonPath("$.ejercicios[0].registros.length()").value(0));
        write("PUT",seriesPath(session,exercise(session),1),set()).andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].registros[0].repeticiones").value(10));
        completarRestantes(session);
        write("PUT","/api/v1/sesiones/"+session+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
    }

    @ParameterizedTest @CsvSource({"series,0","series,51","repsMin,0","repsMax,5","descanso,-1","descanso,3601"})
    void invalidRoutineNumbers(String field,String value) throws Exception {
        write("POST","/api/v1/rutinas",routineBody().replaceAll("\""+field+"\":[0-9]+","\""+field+"\":"+value)).andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM rutinas WHERE id_usuario=?",Integer.class,user));
    }
    @Test void nombreVacioSinGruposSinEjerciciosYDuplicado() throws Exception {
        String b=routineBody();
        write("POST","/api/v1/rutinas",b.replaceFirst("Routine [^\"]+"," ")).andExpect(status().isBadRequest());
        write("POST","/api/v1/rutinas",b.replace("\"grupos\":["+group+"]","\"grupos\":[]")).andExpect(status().isBadRequest());
        write("POST","/api/v1/rutinas",b.substring(0,b.indexOf("\"ejercicios\":"))+"\"ejercicios\":[]}").andExpect(status().isBadRequest());
        write("POST","/api/v1/rutinas",b).andExpect(status().isCreated());
        write("POST","/api/v1/rutinas",b.replace("Routine","ROUTINE")).andExpect(status().isConflict());
    }
    @Test void rutinaAjenaInvisibleYNoEditable() throws Exception {
        long r=routine(); bearer=bearer(createUser());
        mvc.perform(get("/api/v1/rutinas/"+r).header("Authorization",bearer)).andExpect(status().isNotFound());
        write("PUT","/api/v1/rutinas/"+r,routineBody()).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/rutinas/"+r).header("Authorization",bearer)).andExpect(status().isNotFound());
        write("PUT","/api/v1/plan-actual",plan(r,false)).andExpect(status().isNotFound());
    }
    @Test void ejercicioInactivoPrivadoAjenoEInexistenteRechazados() throws Exception {
        long privateId=jdbc.queryForObject("INSERT INTO ejercicios(nombre,id_creador_usuario) VALUES ('Private',?) RETURNING id_ejercicio",Long.class,createUser());
        long inactive=jdbc.queryForObject("INSERT INTO ejercicios(nombre,es_catalogo_sistema,activo) VALUES ('Inactive',true,false) RETURNING id_ejercicio",Long.class);
        String b=routineBody();long original=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        for(long bad:List.of(privateId,inactive,99999999L))write("POST","/api/v1/rutinas",b.replace("\"idEjercicio\":"+original,"\"idEjercicio\":"+bad)).andExpect(status().isBadRequest());
    }
    @Test void ordenSeDerivaDeListaYRepeticionesFijas() throws Exception {
        var mapper=new tools.jackson.databind.ObjectMapper();var node=(tools.jackson.databind.node.ObjectNode)mapper.readTree(routineBody());var array=(tools.jackson.databind.node.ArrayNode)node.get("ejercicios");var next=array.get(0).deepCopy();((tools.jackson.databind.node.ObjectNode)next).put("idEjercicio",jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT002'",Long.class));array.add(next);
        long r=id(write("POST","/api/v1/rutinas",mapper.writeValueAsString(node)).andExpect(status().isCreated()));
        assertEquals(List.of(1,2),jdbc.queryForList("SELECT orden_ejercicio::int FROM rutina_ejercicios WHERE id_rutina=? ORDER BY orden_ejercicio",Integer.class,r));
    }
    @Test void sinPlanDescansoYHoyConRutina() throws Exception {
        mvc.perform(get("/api/v1/entrenamiento-hoy").header("Authorization",bearer)).andExpect(jsonPath("$.estado").value("SIN_PLAN"));
        long r=routine();write("PUT","/api/v1/plan-actual",plan(r,true)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/entrenamiento-hoy").header("Authorization",bearer)).andExpect(jsonPath("$.estado").value("DESCANSO"));
        write("POST","/api/v1/sesiones","{}").andExpect(status().isConflict());
        write("PUT","/api/v1/plan-actual",plan(r,false)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/entrenamiento-hoy").header("Authorization",bearer)).andExpect(jsonPath("$.estado").value("RUTINA")).andExpect(jsonPath("$.rutina.id").value(r));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM planes_entrenamiento WHERE id_usuario=? AND estado='ACTIVO'",Integer.class,user));
    }
    @Test void planValidaDiasYRestriccionUnicoActivo() throws Exception {
        long r=routine();String p=plan(r,false);
        write("PUT","/api/v1/plan-actual",p.replace("MARTES","LUNES")).andExpect(status().isBadRequest());
        write("PUT","/api/v1/plan-actual",p.replace("LUNES","INVALIDO")).andExpect(status().isBadRequest());
        write("PUT","/api/v1/plan-actual",p.replace("\"descanso\":false","\"descanso\":true")).andExpect(status().isBadRequest());
        write("PUT","/api/v1/plan-actual",p).andExpect(status().isOk());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->jdbc.update("INSERT INTO planes_entrenamiento(id_usuario,nombre) VALUES (?,'Duplicate')",user));
    }
    @Test void inicioReanudableYSnapshotIndependiente() throws Exception {
        long s=start(), e=exercise(s);
        var result=mvc.perform(get("/api/v1/sesiones/"+s).header("Authorization",bearer)).andReturn().getResponse().getContentAsString();
        assertDoesNotThrow(() -> Instant.parse(new tools.jackson.databind.ObjectMapper().readTree(result).get("inicio").asText()));
        long r=jdbc.queryForObject("SELECT id_rutina_origen FROM sesiones_entrenamiento WHERE id_sesion=?",Long.class,s);
        assertEquals(s,id(write("POST","/api/v1/sesiones","{}").andExpect(status().isOk())));
        write("PUT","/api/v1/rutinas/"+r,routineBody().replace("\"series\":3","\"series\":5")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/sesiones/"+s).header("Authorization",bearer)).andExpect(jsonPath("$.ejercicios[0].series").value(3));
        assertEquals(3,jdbc.queryForObject("SELECT series_programadas::int FROM sesion_ejercicios WHERE id_sesion_ejercicio=?",Integer.class,e));
    }
    @Test void seriesNormalizanLibrasSonIdempotentesYFinalizan() throws Exception {
        long s=start(),e=exercise(s);
        for(int i=0;i<2;i++)write("PUT",seriesPath(s,e,1),set()).andExpect(status().isOk());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM series_entrenamiento WHERE id_sesion_ejercicio=?",Integer.class,e));
        assertEquals(new java.math.BigDecimal("45.36"),jdbc.queryForObject("SELECT carga_kg_normalizada FROM series_entrenamiento WHERE id_sesion_ejercicio=?",java.math.BigDecimal.class,e));
        completarRestantes(s);
        jdbc.update("UPDATE sesiones_entrenamiento SET hora_inicio=CURRENT_TIMESTAMP-interval '5 minutes' WHERE id_sesion=?",s);
        for(int i=0;i<2;i++)write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("COMPLETADO"));
        assertTrue(jdbc.queryForObject("SELECT duracion_segundos FROM sesiones_entrenamiento WHERE id_sesion=?",Integer.class,s)>=300);
        write("PUT",seriesPath(s,e,2),set()).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.completados").value(1)).andExpect(jsonPath("$.volumen").value(453.6)).andExpect(jsonPath("$.semana").value(1));
    }
    @ParameterizedTest @CsvSource({"repeticiones,0","repeticiones,51","repeticiones,1000","repeticiones,1.5","repeticiones,1e1","repeticiones,null","carga,null","carga,1e2","carga,-1","carga,1.123","duracion,0","unidad,INVALIDO"})
    void seriesInvalidas(String field,String value) throws Exception {
        long s=start(),e=exercise(s);String body=set();
        if(field.equals("unidad")) body=body.replace("LB",value);else body=body.replaceAll("\""+field+"\":(?:[0-9]+|null)","\""+field+"\":"+value);
        write("PUT",seriesPath(s,e,1),body).andExpect(status().isBadRequest());
    }
    @Test void cancelarNoSumaMetricasYCompletarSinSeriesNoSePermite() throws Exception {
        long s=start();write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isBadRequest());
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"CANCELADO\"}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.completados").value(0)).andExpect(jsonPath("$.volumen").value(0)).andExpect(jsonPath("$.historial[0].estado").value("CANCELADO"));
    }
    @Test void sesionAjenaNoSeConsultaRegistraSustituyeNiCierra() throws Exception {
        long s=start(),e=exercise(s);bearer=bearer(createUser());
        mvc.perform(get("/api/v1/sesiones/"+s).header("Authorization",bearer)).andExpect(status().isNotFound());
        write("PUT",seriesPath(s,e,1),set()).andExpect(status().isNotFound());
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"CANCELADO\"}").andExpect(status().isNotFound());
        write("PUT","/api/v1/sesiones/"+s+"/ejercicios/"+e+"/sustitucion","{\"idEjercicio\":1}").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.historial.length()").value(0));
    }
    @Test void sustitucionNoAlteraPlantillaYNuncaBorraSeries() throws Exception {
        long s=start(),e=exercise(s), replacement=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT002'",Long.class);
        write("PUT","/api/v1/sesiones/"+s+"/ejercicios/"+e+"/sustitucion","{\"idEjercicio\":"+replacement+"}").andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].sustitucion").value(true));
        assertNotEquals(replacement,jdbc.queryForObject("SELECT id_ejercicio FROM rutina_ejercicios WHERE id_rutina=(SELECT id_rutina_origen FROM sesiones_entrenamiento WHERE id_sesion=?)",Long.class,s));
        write("PUT",seriesPath(s,e,1),set()).andExpect(status().isOk());
        write("PUT","/api/v1/sesiones/"+s+"/ejercicios/"+e+"/sustitucion","{\"idEjercicio\":"+replacement+"}").andExpect(status().isConflict());
    }
    @Test void progresoVacioAutenticacionYZonaInvalida() throws Exception {
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.completados").value(0)).andExpect(jsonPath("$.evolucion.length()").value(0));
        for(String path:List.of("rutinas","plan-actual","entrenamiento-hoy","sesiones/actual","progreso"))mvc.perform(get("/api/v1/"+path)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/entrenamiento-hoy?zona=INVALIDO").header("Authorization",bearer)).andExpect(status().isBadRequest());
    }
    @Test void limpiaV1AV13YActualizaV12AV13() throws Exception {
        assertEquals(13,jdbc.queryForObject("SELECT max(version::int) FROM flyway_schema_history WHERE version::int<=13",Integer.class));
        String clean=SCHEMA+"_clean";
        try { assertEquals(13,flyway(clean).migrate().migrationsExecuted);flyway(clean).validate(); } finally { dropTestSchema(clean); }
    }
    @Test void snapshotEnInglesConservaNombreLocalizado() throws Exception {
        long r=routine();write("PUT","/api/v1/plan-actual",plan(r,false)).andExpect(status().isOk());
        write("POST","/api/v1/sesiones?idioma=en","{}").andExpect(status().isOk())
            .andExpect(jsonPath("$.ejercicios[0].nombre").value("Barbell bench press"));
    }

}
