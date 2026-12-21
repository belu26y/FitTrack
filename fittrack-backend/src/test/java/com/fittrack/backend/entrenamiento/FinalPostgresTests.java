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
class FinalPostgresTests {
    static final String SCHEMA = "final_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String URL = System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER = System.getenv().getOrDefault("FITTRACK_TEST_DB_USER", "fittrack_app");
    static final String PASSWORD = System.getenv("FITTRACK_DB_PASSWORD");
    static Flyway flyway(String schema) {
        return Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(schema).defaultSchema(schema).target("15").load();
    }
    static final java.nio.file.Path UPLOAD=java.nio.file.Path.of("target","uploads-"+SCHEMA).toAbsolutePath();
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        // Exercise an existing V14 deployment upgrading at Boot startup.
        Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(SCHEMA).defaultSchema(SCHEMA)
                .target("14").load().migrate();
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
        if (!schema.matches("final_test_[a-f0-9]{32}(_clean|_upgrade)?")) throw new IllegalArgumentException("Not a test schema");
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
    @Test
    @EnabledIfEnvironmentVariable(named="FITTRACK_V37_QA",matches="true")
    void v37ConcedePermisosMinimosAlActualizarDesdeV36() throws Exception {
        assertTrue(URL.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/postgres"));
        String schema=SCHEMA+"_upgrade";
        try {
            Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(schema).defaultSchema(schema)
                .target("36").load().migrate();
            var actual=Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(schema).defaultSchema(schema).target("37").load();
            assertEquals(1,actual.migrate().migrationsExecuted);
            actual.validate();
            var checks=jdbc.queryForMap("""
                SELECT has_column_privilege('fittrack_app_render', ?, 'id_solicitud_ia', 'INSERT') AS vincular,
                       has_column_privilege('fittrack_app_render', ?, 'rutina_aceptada', 'UPDATE') AS guardar,
                       has_column_privilege('fittrack_app_render', ?, 'revocada_en', 'UPDATE') AS revocar,
                       has_column_privilege('fittrack_app_render', ?, 'estrellas', 'UPDATE') AS editar_opinion,
                       has_table_privilege('fittrack_app_render', ?, 'INSERT') AS evaluar_ejercicio,
                       has_table_privilege('fittrack_app_render', ?, 'UPDATE') AS revisar,
                       has_table_privilege('fittrack_app_render', ?, 'SELECT') AS leer_autorizadas,
                       has_table_privilege('fittrack_app_render', ?, 'DELETE') AS borrar
                """,schema+".sesiones_entrenamiento",schema+".solicitudes_rutina_ia",
                schema+".evaluaciones_experiencia_ia",schema+".evaluaciones_experiencia_ia",
                schema+".evaluaciones_ejercicio_ia",schema+".revisiones_experiencia_ia",
                schema+".experiencias_ia_autorizadas",schema+".evaluaciones_experiencia_ia");
            assertEquals(Map.of("vincular",true,"guardar",true,"revocar",true,"editar_opinion",false,
                "evaluar_ejercicio",true,"revisar",true,"leer_autorizadas",true,"borrar",false),checks);
        } finally {
            dropTestSchema(schema);
        }
    }

    @Test void perfilEntrenamientoPersisteSinCambiarOtroUsuario() throws Exception {
        String path="/api/v1/perfil/entrenamiento";
        String input="""
            {"antiguedad":"DE_1_A_2","constancia":"INTERMITENTE","lugar":"CASA",
             "habitual":{"MONDAY":30,"FRIDAY":90},"flexible":true,
             "semanas":{"2026-12-21":{"TUESDAY":45}},
             "casa":{"ids":[],"otro":"TRX"},"prioridades":[],"modalidad":"SIN_PREFERENCIA",
             "variedad":"EQUILIBRIO","organizacion":"COMPLETO","favoritos":[],"evitar":[],"desconocidos":[]}
            """;
        write("PUT",path,input).andExpect(status().isOk());
        mvc.perform(get(path).header("Authorization",bearer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.configuracion.habitual.MONDAY").value(30))
            .andExpect(jsonPath("$.configuracion.semanas['2026-12-21'].TUESDAY").value(45))
            .andExpect(jsonPath("$.configuracion.casa.otro").value("TRX"));
        write("PUT",path,input.replace("2026-12-21","2026-12-22")).andExpect(status().isBadRequest());
        mvc.perform(get(path).header("Authorization",bearer(createUser()))).andExpect(status().isOk())
            .andExpect(jsonPath("$.configuracion").doesNotExist());
    }

    @Test void experienciaIaAislaConsentimientoRevisionYDuplicados() throws Exception {
        long sesion=start(1), realizado=exercise(sesion);
        long recomendado=jdbc.queryForObject("select id_ejercicio_planificado from sesion_ejercicios where id_sesion_ejercicio=?",Long.class,realizado);
        write("PUT",seriesPath(sesion,realizado,1),set()).andExpect(status().isOk());
        completarFaltantes(sesion);
        write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        String path="/api/v1/sesiones/"+sesion+"/evaluacion-ia";
        mvc.perform(get(path).header("Authorization",bearer)).andExpect(status().isNotFound());
        long solicitud=jdbc.queryForObject("""
            INSERT INTO solicitudes_rutina_ia(id_usuario,datos_entrada,estado,decision_usuario,
                id_rutina_guardada,decision_en,fecha_finalizacion,resultado_generado)
            SELECT id_usuario,'{}','GENERADA','GUARDADA',id_rutina_origen,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,
                jsonb_build_object('rutina',jsonb_build_object('ejercicios',jsonb_build_array(
                    jsonb_build_object('idEjercicio',cast(? as bigint),'nombre','Ejercicio de prueba'))),
                    'ml',jsonb_build_object('version',repeat('a',64),'datasetSha256',repeat('b',64),'trazaRanking',
                    jsonb_build_array(jsonb_build_object('idEjercicio',cast(? as bigint),'entradasModelo',
                    jsonb_build_array(jsonb_build_object('OBJETIVO','FUERZA','NIVEL_EXPERIENCIA','INTERMEDIO'))))))
            FROM sesiones_entrenamiento WHERE id_sesion=? RETURNING id_solicitud
            """,Long.class,recomendado,recomendado,sesion);
        jdbc.update("UPDATE sesiones_entrenamiento SET id_solicitud_ia=? WHERE id_sesion=?",solicitud,sesion);
        mvc.perform(get(path).header("Authorization",bearer(createUser()))).andExpect(status().isNotFound());
        mvc.perform(get(path).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.registrada").value(false))
            .andExpect(jsonPath("$.ejercicios[0].id").value(recomendado));
        write("PUT",path,"{\"estrellas\":6,\"autorizar\":true,\"ejercicios\":{}}").andExpect(status().isBadRequest());
        write("PUT",path,"{\"estrellas\":4,\"autorizar\":true,\"ejercicios\":{\""+recomendado+"\":\"ADECUADO\"}}")
            .andExpect(status().isNoContent());
        write("PUT",path,"{\"estrellas\":1,\"autorizar\":false,\"ejercicios\":{}}").andExpect(status().isNoContent());
        assertEquals(4,jdbc.queryForObject("SELECT estrellas FROM evaluaciones_experiencia_ia WHERE id_sesion=?",Integer.class,sesion));
        String adminPath="/api/v1/admin/experiencias-ia";
        mvc.perform(get(adminPath).header("Authorization",bearer)).andExpect(status().isForbidden());
        long admin=createUser();
        jdbc.update("UPDATE usuarios SET id_rol=(SELECT id_rol FROM roles WHERE nombre='ADMINISTRADOR') WHERE id_usuario=?",admin);
        String owner=bearer;
        bearer=bearer(admin);
        mvc.perform(get(adminPath).header("Authorization",bearer)).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].estrellas").value(4)).andExpect(jsonPath("$[0].id_usuario").doesNotExist());
        write("PUT",adminPath+"/"+sesion+"/"+recomendado,
            "{\"estado\":\"ACEPTADO\",\"prioridad\":\"ALTA\",\"fundamento\":\"COMPATIBILIDAD_LIMITADA\"}")
            .andExpect(status().isBadRequest());
        String revision="{\"estado\":\"ACEPTADO\",\"prioridad\":\"MEDIA\",\"fundamento\":\"COMPATIBILIDAD_CON_AJUSTES\"}";
        write("PUT",adminPath+"/"+sesion+"/"+recomendado,revision).andExpect(status().isUnprocessableContent());
        jdbc.update("""
            UPDATE solicitudes_rutina_ia SET resultado_generado = resultado_generado || jsonb_build_object(
              'ml', resultado_generado->'ml' || jsonb_build_object(
                'version','dd4d4172365e744c7cf5871a6abc976e0946467cc7c76a8666ad9e7aa7e4926f',
                'datasetSha256','06ec4ed8858f399387db2395f5106f852524cb07e6c6ae3f2f8575a15e7297fd',
                'trazaRanking',jsonb_build_array(jsonb_build_object('idEjercicio',cast(? as bigint),'entradasModelo',
                  '[{"OBJETIVO":"FUERZA","NIVEL_EXPERIENCIA":"INTERMEDIO","GRUPO_MUSCULAR":"PECHO","TIPO_EJERCICIO":"COMPUESTO",
                     "DIFICULTAD_EJERCICIO":"INTERMEDIA","PATRON_MOVIMIENTO":"EMPUJE_HORIZONTAL","MODALIDAD":"PESO_LIBRE",
                     "LATERALIDAD":"BILATERAL","DEMANDA_ESTABILIDAD":"MEDIA"}]'::jsonb)))) WHERE id_solicitud=?
            """,recomendado,solicitud);
        jdbc.update("""
            UPDATE solicitudes_rutina_ia SET resultado_generado=jsonb_set(resultado_generado,
                '{ml,trazaRanking,0,entradasModelo,0,DEMANDA_ESTABILIDAD}',to_jsonb(chr(9)||'MEDIA')) WHERE id_solicitud=?
            """,solicitud);
        write("PUT",adminPath+"/"+sesion+"/"+recomendado,revision).andExpect(status().isNoContent());
        guardarFixtureExperimental(sesion,"AUTORIZADA");
        bearer=owner;
        mvc.perform(delete("/api/v1/experiencias-ia/consentimiento").header("Authorization",bearer)).andExpect(status().isNoContent());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM experiencias_ia_autorizadas WHERE id_sesion=?",Integer.class,sesion));
        guardarFixtureExperimental(sesion,"REVOCADA");
        assertEquals("COMPLETADO",jdbc.queryForObject("SELECT estado FROM sesiones_entrenamiento WHERE id_sesion=?",String.class,sesion));
    }

    private void guardarFixtureExperimental(long sesion,String estado) throws java.io.IOException {
        var directorio=System.getenv("FITTRACK_ETAPA6_EVIDENCIA");
        if(directorio==null) return;
        String payload=jdbc.queryForObject("""
            SELECT coalesce(jsonb_agg(to_jsonb(e)),'[]')::text FROM (
                SELECT id_sesion,id_usuario,id_solicitud,id_recomendado,modelo,dataset,predictores,
                    ejecucion,estrellas,valor,revision,prioridad,fundamento,series_registradas,
                    true AS autorizado,false AS revocado
                FROM experiencias_ia_autorizadas WHERE id_sesion=?
            ) e
            """,String.class,sesion);
        java.nio.file.Files.writeString(java.nio.file.Path.of(directorio,"FIXTURE-SPRING-"+estado+".json"),payload);
    }

    @Test void historialSinteticoV2VerificaExtremosTiempoYBaseCero() throws Exception {
        var ruta=java.nio.file.Path.of("../entregables/postdefensa/etapa-05/HISTORIAL-SINTETICO-V2.json");
        var delta=new tools.jackson.databind.ObjectMapper().readTree(java.nio.file.Files.readString(ruta)).path("delta");
        var sesiones=new HashMap<String,tools.jackson.databind.JsonNode>();
        delta.path("sesiones").forEach(s -> sesiones.put(s.path("id").asText(),s));
        String dashboard="/api/v1/progreso/dashboard";
        for (String perfil:List.of("S05-01","S05-04","S05-06","S05-07","S05-09")) {
            long cuenta=createUser();
            long ejercicio=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo_dataset=?",Long.class,
                perfil.equals("S05-06")?"E099":"E044");
            for (var fila:delta.path("ejecuciones")) {
                var origen=sesiones.get(fila.path("sesion").asText());
                if (!perfil.equals(origen.path("perfil").asText())) continue;
                var fecha=LocalDate.parse(origen.path("fecha").asText());
                var hora=fecha.atTime(12,0).atOffset(ZoneOffset.ofHours(-4));
                long sesion=jdbc.queryForObject("""
                    INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,
                        estado,nombre_rutina_snapshot,zona_entrenamiento)
                    VALUES (?,?,?,?,'COMPLETADO','Caso sintético V2','America/La_Paz') RETURNING id_sesion
                    """,Long.class,cuenta,fecha,hora,hora.plusMinutes(10));
                long realizado=jdbc.queryForObject("""
                    INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_planificado,id_ejercicio_realizado,
                        orden_ejercicio,nombre_planificado_snapshot,nombre_realizado_snapshot,series_programadas)
                    VALUES (?,?,?,1,'Ejercicio de prueba','Ejercicio de prueba',2) RETURNING id_sesion_ejercicio
                    """,Long.class,sesion,ejercicio,ejercicio);
                var kg=fila.path("carga_kg");
                var reps=fila.path("repeticiones_por_serie");
                var tiempo=fila.path("segundos_por_serie");
                for(int i=1;i<=fila.path("series").asInt();i++) jdbc.update("""
                    INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones,
                        carga,unidad_carga,carga_kg_normalizada,duracion_segundos)
                    VALUES (?,?,?,?,?,?,?)
                    """,realizado,i,reps.isNull()?null:reps.asInt(),kg.isNull()?null:kg.asDouble(),
                    kg.isNull()?null:"KG",kg.isNull()?null:kg.asDouble(),tiempo.isNull()?null:tiempo.asInt());
            }
            var response=mvc.perform(get(dashboard).param("periodo","HISTORICO").param("ejercicio",Long.toString(ejercicio))
                .header("Authorization",bearer(cuenta))).andExpect(status().isOk());
            if(perfil.equals("S05-01")) response.andExpect(jsonPath("$.comparacionHistorica.inicial.carga").value(45.0))
                .andExpect(jsonPath("$.comparacionHistorica.actual.carga").value(80.0));
            if(perfil.equals("S05-04")) mvc.perform(post("/api/v1/progreso/tendencias")
                    .header("Authorization",bearer(cuenta))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.metrica == 'CARGA')].estado",
                    org.hamcrest.Matchers.hasItem("POSIBLE_ESTANCAMIENTO")));
            if(perfil.equals("S05-06")) response.andExpect(jsonPath("$.comparacionHistorica.actual.duracion").value(64));
            if(perfil.equals("S05-07")) response.andExpect(jsonPath("$.comparacionHistorica.medidas[0].diferencia").value(20.0))
                .andExpect(jsonPath("$.comparacionHistorica.medidas[0].porcentaje").isEmpty());
            if(perfil.equals("S05-09")) response.andExpect(jsonPath("$.comparacionHistorica.registros").value(0));
        }
    }

    @Test void rirOpcionalPreservaCeroDesconocidoYContratoAntiguo() throws Exception {
        long sesion=start(),e=exercise(sesion);String path=seriesPath(sesion,e,1);
        String normal=set();String cero=normal.substring(0,normal.length()-1)+",\"rir\":0}";
        write("PUT",path,cero).andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].registros[0].rir").value(0));
        write("PUT",path,normal).andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].registros[0].rir").value(0));
        for(String invalido:List.of("-1","11","1.5","1.0","\"3\"","true"))
            write("PUT",path,normal.substring(0,normal.length()-1)+",\"rir\":"+invalido+"}").andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("SELECT rir FROM series_entrenamiento WHERE id_sesion_ejercicio=? AND numero_serie=1",Integer.class,e));
        write("PUT",path,normal.substring(0,normal.length()-1)+",\"rir\":null}").andExpect(status().isOk())
            .andExpect(jsonPath("$.ejercicios[0].registros[0].rir").value(org.hamcrest.Matchers.nullValue()));
        assertNull(jdbc.queryForObject("SELECT rir FROM series_entrenamiento WHERE id_sesion_ejercicio=? AND numero_serie=1",Integer.class,e));
        write("PUT",seriesPath(sesion,e,2),"{\"rir\":0}").andExpect(status().isBadRequest());
        String owner=bearer;bearer=bearer(createUser());
        write("PUT",path,cero).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/sesiones/"+sesion).header("Authorization",bearer)).andExpect(status().isNotFound());
        bearer=owner;
        write("PUT",path,normal.substring(0,normal.length()-1)+",\"rir\":10}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/sesiones/"+sesion).header("Authorization",bearer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.ejercicios[0].registros[0].rir").value(10));
    }

    @Test void fotografiaPrivadaSeOptimizaYSeEliminaSinCambiarOtraCuenta() throws Exception {
        String ruta="/api/v1/perfil/foto";
        var png=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(640,320,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",png);
        var archivo=new org.springframework.mock.web.MockMultipartFile("archivo","foto.png","image/png",png.toByteArray());
        var otraCuenta=bearer(createUser());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT,ruta).file(archivo).header("Authorization",bearer))
            .andExpect(status().isNoContent());
        var foto=mvc.perform(get(ruta).header("Authorization",bearer)).andExpect(status().isOk())
            .andExpect(content().contentType("image/jpeg")).andReturn().getResponse().getContentAsByteArray();
        var imagen=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(foto));
        assertEquals(256,imagen.getWidth());
        assertEquals(128,imagen.getHeight());
        mvc.perform(get(ruta).header("Authorization",otraCuenta)).andExpect(status().isNoContent());
        mvc.perform(delete(ruta).header("Authorization",otraCuenta)).andExpect(status().isNoContent());
        var invalida=new org.springframework.mock.web.MockMultipartFile("archivo","foto.png","image/png",new byte[]{1,2,3});
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT,ruta).file(invalida).header("Authorization",bearer))
            .andExpect(status().isBadRequest());
        mvc.perform(get(ruta).header("Authorization",bearer)).andExpect(content().bytes(foto));
        mvc.perform(delete(ruta).header("Authorization",bearer)).andExpect(status().isNoContent());
        mvc.perform(get(ruta).header("Authorization",bearer)).andExpect(status().isNoContent());
    }

    @Test void rachaDistingueDescansoCierreTardioYFechaLocalEnAnoNuevo() {
        var lunes=LocalDate.of(2025,12,29);
        var miercoles=lunes.plusDays(2);
        var jueves=lunes.plusDays(3);
        var repo=context.getBean(EntrenamientoRepository.class);
        var martes=lunes.plusDays(1);
        long plan=jdbc.queryForObject("""
            INSERT INTO planes_entrenamiento(id_usuario,nombre,fecha_inicio) VALUES (?,'Racha',?) RETURNING id_plan
            """,Long.class,user,lunes);
        jdbc.update("INSERT INTO plan_dias(id_plan,dia_semana,es_descanso) VALUES (?,'MARTES',true)",plan);
        for(var fecha:List.of(lunes,miercoles)) {
            var inicio=fecha.atTime(23,30).atZone(ZONA_RACHA).toOffsetDateTime();
            long sesion=sesionRacha(user,fecha,"COMPLETADO",inicio,ZONA_RACHA.getId());
            jdbc.update("UPDATE sesiones_entrenamiento SET finalizado_en=? WHERE id_sesion=?",inicio.plusMinutes(15),sesion);
        }
        assertEquals(1,repo.streak(user,martes));
        assertEquals(2,repo.streak(user,jueves));
        var inicioTardio=jueves.atTime(23,50).atZone(ZONA_RACHA).toOffsetDateTime();
        long tardio=sesionRacha(user,jueves,"COMPLETADO",inicioTardio,ZONA_RACHA.getId());
        jdbc.update("UPDATE sesiones_entrenamiento SET finalizado_en=? WHERE id_sesion=?",inicioTardio.plusMinutes(20),tardio);
        assertEquals(0,repo.streak(user,jueves.plusDays(1)));
        assertEquals(0,repo.streak(createUser(),jueves));
    }
    @Test void comparteSeriesPreviasPorCuentaYEjercicioRealizado() throws Exception {
        long previous = start();
        long previousExercise = exercise(previous);
        String web = bearer;
        String android = bearer(user);
        mvc.perform(get("/api/v1/sesiones/actual").header("Authorization", android))
            .andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].registrosAnteriores").isEmpty());
        write("PUT", seriesPath(previous, previousExercise, 1), set()).andExpect(status().isOk());
        bearer = android;
        write("PUT", seriesPath(previous, previousExercise, 2), "{\"repeticiones\":8,\"carga\":0,\"unidad\":\"KG\"}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/sesiones/" + previous + "/resumen").header("Authorization", web))
            .andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios[0].registros[1].repeticiones").value(8));
        completarFaltantes(previous);
        write("PUT", "/api/v1/sesiones/" + previous + "/cierre", "{\"estado\":\"COMPLETADO\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("COMPLETADO"));
        jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=fecha_entrenamiento-1 WHERE id_sesion=?",previous);

        bearer = bearer(createUser());
        long foreign = start();
        write("PUT", seriesPath(foreign, exercise(foreign), 1), "{\"repeticiones\":50,\"carga\":0,\"unidad\":\"KG\"}").andExpect(status().isOk());
        completarFaltantes(foreign);
        write("PUT", "/api/v1/sesiones/" + foreign + "/cierre", "{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());

        bearer = web;
        long current = start();
        long currentExercise = exercise(current);
        mvc.perform(get("/api/v1/sesiones/actual").header("Authorization", android))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(current))
            .andExpect(jsonPath("$.ejercicios[0].registros").isEmpty())
            .andExpect(jsonPath("$.ejercicios[0].registrosAnteriores.length()").value(3))
            .andExpect(jsonPath("$.ejercicios[0].registrosAnteriores[0].carga").value(100))
            .andExpect(jsonPath("$.ejercicios[0].registrosAnteriores[0].unidad").value("LB"))
            .andExpect(jsonPath("$.ejercicios[0].registrosAnteriores[1].repeticiones").value(8))
            .andExpect(jsonPath("$.ejercicios[0].registrosAnteriores[1].carga").value(0));
        long replacement = jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT002'", Long.class);
        write("PUT", "/api/v1/sesiones/" + current + "/ejercicios/" + currentExercise + "/sustitucion",
            "{\"idEjercicio\":" + replacement + "}").andExpect(status().isOk())
            .andExpect(jsonPath("$.ejercicios[0].realizado").value(replacement))
            .andExpect(jsonPath("$.ejercicios[0].registrosAnteriores").isEmpty());
    }

    @Test void constanciaRespetaMesDescansoYCuenta() throws Exception {
        var repo=context.getBean(EntrenamientoRepository.class);
        var first=LocalDate.of(2026,1,1);
        var today=first.plusDays(4);
        jdbc.update("UPDATE usuarios SET fecha_creacion=? WHERE id_usuario=?",
            first.atStartOfDay(ZONA_RACHA).toOffsetDateTime(),user);
        long plan=jdbc.queryForObject("""
            INSERT INTO planes_entrenamiento(id_usuario,nombre,fecha_inicio) VALUES (?,'Calendario',?) RETURNING id_plan
            """,Long.class,user,first);
        jdbc.update("INSERT INTO plan_dias(id_plan,dia_semana,es_descanso) VALUES (?,'VIERNES',true)",plan);
        for (var fecha : List.of(first,first.plusDays(2))) {
            var inicio=fecha.atTime(10,0).atZone(ZONA_RACHA).toOffsetDateTime();
            long sesion=sesionRacha(user,fecha,"COMPLETADO",inicio,ZONA_RACHA.getId());
            jdbc.update("UPDATE sesiones_entrenamiento SET finalizado_en=? WHERE id_sesion=?",inicio.plusMinutes(1),sesion);
        }
        var calendario=context.getBean(tools.jackson.databind.ObjectMapper.class)
            .valueToTree(repo.constancy(user,today,first,ZONA_RACHA.getId()));
        assertEquals(1,calendario.path("mejor").asInt());
        assertEquals(0,calendario.path("actual").asInt());
        assertEquals("COMPLETADO",calendario.path("dias").get(0).path("estado").asText());
        assertEquals("DESCANSO",calendario.path("dias").get(1).path("estado").asText());
        assertEquals("FUTURO",calendario.path("dias").get(5).path("estado").asText());
        mvc.perform(get("/api/v1/constancia").param("mes","2026-01-01")
            .header("Authorization",bearer(createUser())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.dias[0].estado").value("SIN_REGISTRO"));
    }

    @Test void recordsComparanUnidadesYExcluyenSesionesAbiertasYOtrasCuentas() throws Exception {
        var today=LocalDate.now(ZONA_RACHA);
        var repo=context.getBean(EntrenamientoRepository.class);
        var fechas=List.of(today.minusDays(3),today.minusDays(2),today.minusDays(1),today);
        for (int i=0;i<fechas.size();i++) {
            var fecha=fechas.get(i);
            var inicio=fecha.atTime(10,0).atZone(ZONA_RACHA).toOffsetDateTime();
            long sesion=sesionRacha(user,fecha,"EN_PROGRESO",inicio,ZONA_RACHA.getId());
            String carga=switch(i) {
                case 0 -> "\"repeticiones\":8,\"carga\":100,\"unidad\":\"LB\"";
                case 1 -> "\"repeticiones\":10,\"carga\":45.36,\"unidad\":\"KG\"";
                default -> "\"repeticiones\":12,\"carga\":50,\"unidad\":\"KG\"";
            };
            write("PUT",seriesPath(sesion,exercise(sesion),1),"{"+carga+"}").andExpect(status().isOk());
            if (i<3) completarRacha(sesion,fecha);
        }
        var records=repo.personalRecords(user);
        var carga=records.stream().filter(r -> "CARGA".equals(r.get("tipo"))).toList();
        assertEquals(2,carga.size());
        assertEquals(50.0,((Number)carga.getFirst().get("valor")).doubleValue());
        assertEquals(45.36,((Number)carga.getFirst().get("anterior")).doubleValue());
        assertTrue(records.stream().anyMatch(r -> "REPETICIONES".equals(r.get("tipo"))
            && r.get("anterior") instanceof Number n && n.intValue()==8));
        assertEquals(records,repo.personalRecords(user));
        mvc.perform(get("/api/v1/records-personales").header("Authorization",bearer(createUser())))
            .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }
    @Test void v24EsAditivaYConservaTodasLasSeriesHistoricasSinInferirRir() throws Exception {
        assertTrue(URL.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/postgres"));
        String schema="rir_upgrade_"+UUID.randomUUID().toString().replace("-","");
        try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var st=c.createStatement()) {
            try {
                Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(schema).defaultSchema(schema).target("23").load().migrate();
                c.setSchema(schema);
                st.execute("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) SELECT id_rol,'rir-migration@example.test','FICTITIOUS',true FROM roles WHERE nombre='USUARIO'");
                st.execute("INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,estado,nombre_rutina_snapshot) SELECT id_usuario,CURRENT_DATE,CURRENT_TIMESTAMP,'EN_PROGRESO','Historia sin RIR' FROM usuarios");
                st.execute("INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas) SELECT s.id_sesion,e.id_ejercicio,1,e.nombre,2 FROM sesiones_entrenamiento s CROSS JOIN ejercicios e WHERE e.codigo='FT001'");
                st.execute("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones) SELECT id_sesion_ejercicio,1,10 FROM sesion_ejercicios");
                String antes;try(var q=st.executeQuery("SELECT to_jsonb(s)::text FROM series_entrenamiento s")){q.next();antes=q.getString(1);}
                var f=Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(schema).defaultSchema(schema).target("24").load();
                assertEquals(1,f.migrate().migrationsExecuted);assertEquals(0,f.migrate().migrationsExecuted);f.validate();
                try(var q=st.executeQuery("SELECT (to_jsonb(s)-'rir')::text,rir FROM series_entrenamiento s")){assertTrue(q.next());assertEquals(antes,q.getString(1));assertNull(q.getObject(2));}
                assertThrows(java.sql.SQLException.class,()->st.execute("UPDATE series_entrenamiento SET rir=-1"));
                st.execute("UPDATE series_entrenamiento SET rir=0");
                try(var q=st.executeQuery("SELECT rir FROM series_entrenamiento")){q.next();assertEquals(0,q.getInt(1));assertFalse(q.wasNull());}
            } finally {c.setSchema("public");if(!schema.matches("rir_upgrade_[a-f0-9]{32}"))throw new IllegalArgumentException();st.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");}
        }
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
    long start(int series) throws Exception {
        long rutina=id(write("POST","/api/v1/rutinas",routineBody().replace("\"series\":3","\"series\":"+series))
            .andExpect(status().isCreated()));
        write("PUT","/api/v1/plan-actual",plan(rutina,false)).andExpect(status().isOk());
        return id(write("POST","/api/v1/sesiones","{}").andExpect(status().isOk()));
    }
    long exercise(long session) { return jdbc.queryForObject("SELECT id_sesion_ejercicio FROM sesion_ejercicios WHERE id_sesion=?",Long.class,session); }
    String seriesPath(long s,long e,int number) { return "/api/v1/sesiones/"+s+"/ejercicios/"+e+"/series/"+number; }
    String set() { return "{\"repeticiones\":10,\"carga\":100,\"unidad\":\"LB\",\"duracion\":null}"; }

    private void completarFaltantes(long sesion) throws Exception {
        var faltantes=jdbc.queryForList("""
            SELECT e.id_sesion_ejercicio AS ejercicio,n.numero FROM sesion_ejercicios e
            CROSS JOIN LATERAL generate_series(1,e.series_programadas+e.series_adicionales) n(numero)
            LEFT JOIN series_entrenamiento st ON st.id_sesion_ejercicio=e.id_sesion_ejercicio
                AND st.numero_serie=n.numero AND st.carga IS NOT NULL
            WHERE e.id_sesion=? AND st.id_serie IS NULL
            """,sesion);
        for(var serie:faltantes) write("PUT",seriesPath(sesion,((Number)serie.get("ejercicio")).longValue(),
            ((Number)serie.get("numero")).intValue()),"{\"repeticiones\":1,\"carga\":0,\"unidad\":\"KG\"}")
            .andExpect(status().isOk());
    }

    private static final ZoneId ZONA_RACHA=ZoneId.of("America/La_Paz");
    private static final String PREFERENCIA_RECUPERACION="/api/v1/notificaciones/preferencias/recuperacion";

    long sesionRacha(long propietario,LocalDate fecha,String estado,OffsetDateTime inicio,String zona) {
        OffsetDateTime fin=Set.of("COMPLETADO","CANCELADO").contains(estado)?inicio.plusMinutes(1):null;
        long sesion=jdbc.queryForObject("""
            INSERT INTO sesiones_entrenamiento
                (id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,estado,nombre_rutina_snapshot,zona_entrenamiento)
            VALUES (?,?,?,?,?,'Fixture recuperación',?) RETURNING id_sesion
            """,Long.class,propietario,fecha,inicio,fin,estado,zona);
        long ejercicio=jdbc.queryForObject("""
            INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas)
            SELECT ?,id_ejercicio,1,nombre,2 FROM ejercicios WHERE codigo='FT001' RETURNING id_sesion_ejercicio
            """,Long.class,sesion);
        jdbc.update("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones) VALUES (?,1,10)",ejercicio);
        return sesion;
    }

    long sesionRacha(LocalDate fecha,String estado) {
        var ahora=ZonedDateTime.now(ZONA_RACHA);
        return sesionRacha(user,fecha,estado,ZonedDateTime.of(fecha,ahora.toLocalTime().minusSeconds(5),ZONA_RACHA)
                .toOffsetDateTime(),ZONA_RACHA.getId());
    }

    private void completarRacha(long sesion,LocalDate fecha) throws Exception {
        completarFaltantes(sesion);
        write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("COMPLETADO"))
                .andExpect(jsonPath("$.fecha").value(fecha.toString()));
    }

    private List<LocalDate> recordatorios(long propietario) {
        return jdbc.query("""
            SELECT inicio_racha_recuperacion FROM notificaciones WHERE id_usuario=?
            AND inicio_racha_recuperacion IS NOT NULL ORDER BY inicio_racha_recuperacion
            """,(r,i)->r.getObject(1,LocalDate.class),propietario);
    }

    @ParameterizedTest
    @CsvSource({"-2,-1,1","-3,-2,0","0,0,0"})
    void cuentaDiasCompletadosDistintosYNoFechasSeparadas(int primero,int segundo,int cantidad) throws Exception {
        var hoy=LocalDate.now(ZONA_RACHA);
        sesionRacha(hoy.plusDays(primero),"COMPLETADO");
        sesionRacha(hoy.plusDays(segundo),"COMPLETADO");
        var tercera=sesionRacha(hoy,"EN_PROGRESO");
        assertTrue(recordatorios(user).isEmpty());
        if(primero==0) {
            completarFaltantes(tercera);
            write("PUT","/api/v1/sesiones/"+tercera+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isConflict());
            assertTrue(recordatorios(user).isEmpty());
            return;
        }
        completarRacha(tercera,hoy);
        assertEquals(cantidad==1?List.of(hoy.minusDays(2)):List.of(),recordatorios(user));
        completarRacha(tercera,hoy);
        assertEquals(cantidad,recordatorios(user).size());
    }

    @Test void noCuentaPlanPendientesCanceladasNiBorradas() throws Exception {
        var hoy=LocalDate.now(ZONA_RACHA);
        long rutina=routine();
        write("PUT","/api/v1/plan-actual",plan(rutina,false)).andExpect(status().isOk());
        sesionRacha(hoy.minusDays(2),"PENDIENTE_COMPLETAR");
        sesionRacha(hoy.minusDays(1),"CANCELADO");
        long eliminada=sesionRacha(hoy.minusDays(1),"COMPLETADO");
        jdbc.update("DELETE FROM sesiones_entrenamiento WHERE id_sesion=?",eliminada);
        completarRacha(sesionRacha(hoy,"EN_PROGRESO"),hoy);
        assertTrue(recordatorios(user).isEmpty());
    }

    @Test void puedeAvisarTrasUnCorteYConservaAvisosLeidosSiCambiaHistorial() throws Exception {
        var hoy=LocalDate.now(ZONA_RACHA);
        for(int dia : List.of(-6,-5,-4,-2,-1)) sesionRacha(hoy.plusDays(dia),"COMPLETADO");
        jdbc.update("""
            INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje,canal,inicio_racha_recuperacion,leida,fecha_lectura)
            VALUES (?,'RECORDATORIO','Anterior','Anterior','WEB',?,true,CURRENT_TIMESTAMP)
            """,user,hoy.minusDays(6));
        var tercera=sesionRacha(hoy,"EN_PROGRESO");
        completarRacha(tercera,hoy);
        assertEquals(List.of(hoy.minusDays(6),hoy.minusDays(2)),recordatorios(user));
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[?(@.inicioRachaRecuperacion == '"+hoy.minusDays(2)+"')]").isNotEmpty());
        long aviso=jdbc.queryForObject("""
            SELECT id_notificacion FROM notificaciones WHERE id_usuario=? AND NOT leida
                AND inicio_racha_recuperacion=?
            """,Long.class,user,hoy.minusDays(2));
        long otro=createUser();
        mvc.perform(put("/api/v1/notificaciones/"+aviso+"/lectura").header("Authorization",bearer(otro))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/notificaciones/no-leidas").header("Authorization",bearer(otro))).andExpect(jsonPath("$.noLeidas").value(0));
        write("PUT","/api/v1/notificaciones/"+aviso+"/lectura","{}").andExpect(status().isNoContent());
        jdbc.update("DELETE FROM sesiones_entrenamiento WHERE id_sesion=?",tercera);
        assertTrue(jdbc.queryForObject("SELECT leida FROM notificaciones WHERE id_notificacion=?",Boolean.class,aviso));
        assertEquals(2,recordatorios(user).size());
    }

    @Test void cuartaFechaYConfirmacionRetroactivaNoGeneranAviso() throws Exception {
        var hoy=LocalDate.now(ZONA_RACHA);
        long inicioRacha=sesionRacha(hoy.minusDays(3),"COMPLETADO");
        for(int dia : List.of(-2,-1)) sesionRacha(hoy.plusDays(dia),"COMPLETADO");
        jdbc.update("""
            INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje,canal,inicio_racha_recuperacion)
            VALUES (?,'RECORDATORIO','Anterior','Anterior','WEB',?)
            """,user,hoy.minusDays(3));
        completarRacha(sesionRacha(hoy,"EN_PROGRESO"),hoy);
        assertEquals(List.of(hoy.minusDays(3)),recordatorios(user));
        jdbc.update("DELETE FROM sesiones_entrenamiento WHERE id_sesion=?",inicioRacha);
        long duplicada=sesionRacha(hoy,"EN_PROGRESO");
        completarFaltantes(duplicada);
        write("PUT","/api/v1/sesiones/"+duplicada+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isConflict());
        assertEquals(List.of(hoy.minusDays(3)),recordatorios(user),"La corrección solapa una racha ya notificada.");
        sesionRacha(hoy.minusDays(11),"COMPLETADO");
        sesionRacha(hoy.minusDays(10),"COMPLETADO");
        completarRacha(sesionRacha(hoy.minusDays(9),"PENDIENTE_COMPLETAR"),hoy.minusDays(9));
        assertEquals(List.of(hoy.minusDays(3)),recordatorios(user));
    }

    @Test void preferenciaDesactivadaNoAfectaOtrosAvisosNiElCierre() throws Exception {
        var hoy=LocalDate.now(ZONA_RACHA);
        mvc.perform(get(PREFERENCIA_RECUPERACION).header("Authorization",bearer)).andExpect(jsonPath("$.activa").value(true));
        write("PUT",PREFERENCIA_RECUPERACION,"{}").andExpect(status().isBadRequest());
        write("PUT",PREFERENCIA_RECUPERACION,"{\"activa\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.activa").value(false));
        jdbc.update("INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje) VALUES (?,'SISTEMA','Sistema','Sistema')",user);
        for(int dia : List.of(-2,-1)) sesionRacha(hoy.plusDays(dia),"COMPLETADO");
        completarRacha(sesionRacha(hoy,"EN_PROGRESO"),hoy);
        assertTrue(recordatorios(user).isEmpty());
        assertEquals(1,jdbc.queryForObject("""
                SELECT count(*) FROM notificaciones WHERE id_usuario=? AND tipo='SISTEMA' AND titulo='Sistema'
                """,Integer.class,user));
    }

    @Test void finalizacionesConcurrentesTienenUnaSolaClaveDeRacha() throws Exception {
        var hoy=LocalDate.now(ZONA_RACHA);
        for(int dia : List.of(-2,-1)) sesionRacha(hoy.plusDays(dia),"COMPLETADO");
        var primera=sesionRacha(hoy,"EN_PROGRESO");
        var segunda=sesionRacha(hoy,"PENDIENTE_COMPLETAR");
        completarFaltantes(primera);
        completarFaltantes(segunda);
        try(var ejecutor=Executors.newVirtualThreadPerTaskExecutor()) {
            var puerta=new CountDownLatch(1);
            var uno=ejecutor.submit(() -> { puerta.await(); return write("PUT","/api/v1/sesiones/"+primera+"/cierre","{\"estado\":\"COMPLETADO\"}").andReturn().getResponse().getStatus(); });
            var dos=ejecutor.submit(() -> { puerta.await(); return write("PUT","/api/v1/sesiones/"+segunda+"/cierre","{\"estado\":\"COMPLETADO\"}").andReturn().getResponse().getStatus(); });
            puerta.countDown();
            assertEquals(Set.of(200,409),Set.of(uno.get(15,TimeUnit.SECONDS),dos.get(15,TimeUnit.SECONDS)));
        }
        assertEquals(List.of(hoy.minusDays(2)),recordatorios(user));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM sesiones_entrenamiento WHERE id_usuario=? AND fecha_entrenamiento=? AND estado='COMPLETADO'",Integer.class,user,hoy));
    }

    @Test void rechazoDeInsercionDelAvisoNoRevierteElEntrenamiento() throws Exception {
        var hoy=LocalDate.now(ZONA_RACHA);
        for(int dia : List.of(-2,-1)) sesionRacha(hoy.plusDays(dia),"COMPLETADO");
        var tercera=sesionRacha(hoy,"EN_PROGRESO");
        jdbc.execute("ALTER TABLE notificaciones ADD CONSTRAINT qa_fallo_recordatorio CHECK (id_usuario<>"+user+")");
        try {
            completarRacha(tercera,hoy);
            assertEquals("COMPLETADO",jdbc.queryForObject("SELECT estado FROM sesiones_entrenamiento WHERE id_sesion=?",String.class,tercera));
            assertTrue(recordatorios(user).isEmpty());
        } finally {
            jdbc.execute("ALTER TABLE notificaciones DROP CONSTRAINT qa_fallo_recordatorio");
        }
    }

    @Test void cierreTrasMedianocheUsaFechaLocalPersistida() throws Exception {
        var reloj=ZonedDateTime.now(ZoneId.of("Asia/Tokyo"));
        var ayer=reloj.toLocalDate().minusDays(1);
        for(int dia : List.of(-2,-1)) {
            var fecha=ayer.plusDays(dia);
            sesionRacha(user,fecha,"COMPLETADO",fecha.atTime(23,50).atZone(reloj.getZone()).toOffsetDateTime(),reloj.getZone().getId());
        }
        var tercera=sesionRacha(user,ayer,"EN_PROGRESO",ayer.atTime(23,59,59).atZone(reloj.getZone()).toOffsetDateTime(),reloj.getZone().getId());
        completarRacha(tercera,ayer);
        assertEquals(List.of(ayer.minusDays(2)),recordatorios(user));
    }

    String dropSet() { return "{\"repeticiones\":10,\"carga\":8,\"unidad\":\"KG\",\"segmentos\":[{\"repeticiones\":8,\"carga\":6,\"unidad\":\"KG\"},{\"repeticiones\":5,\"carga\":3,\"unidad\":\"KG\"}]}"; }
    long custom() throws Exception {
        long eq=jdbc.queryForObject("SELECT min(id_equipamiento) FROM equipamientos",Long.class);
        String b="{\"nombre\":\"Custom "+UUID.randomUUID()+"\",\"dificultad\":\"PRINCIPIANTE\",\"principales\":["+group+"],\"secundarios\":[],\"equipamientos\":["+eq+"],\"multimedia\":[]}";
        return id(write("POST","/api/v1/ejercicios",b).andExpect(status().isCreated()));
    }
    byte[] png() throws Exception { var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",out);return out.toByteArray(); }
    org.springframework.test.web.servlet.ResultActions upload(long id,String name,String type,byte[] bytes) throws Exception {
        return mvc.perform(multipart("/api/v1/ejercicios/"+id+"/imagen").file(new org.springframework.mock.web.MockMultipartFile("archivo",name,type,bytes)).header("Authorization",bearer));
    }

    @ParameterizedTest
    @CsvSource({"FT002,MANCUERNAS,POR_MANCUERNA,12", "FT002,MANCUERNAS,TOTAL,24",
            "FT005,MAQUINA,TOTAL,30", "FT006,CORPORAL,CORPORAL,0"})
    void registraConfiguracionDelEjercicioRealizadoYConservaContratoLegado(
            String codigo,String equipo,String convencion,String carga) throws Exception {
        long sesion=start(), ejercicio=exercise(sesion);
        long realizado=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo=?",Long.class,codigo);
        write("PUT","/api/v1/sesiones/"+sesion+"/ejercicios/"+ejercicio+"/sustitucion",
                "{\"idEjercicio\":"+realizado+"}").andExpect(status().isOk());
        String ruta=seriesPath(sesion,ejercicio,1);
        boolean corporal="CORPORAL".equals(equipo);
        String solicitud="""
            {"repeticiones":12,"carga":%s,"unidad":%s,"contextoCarga":{
                "equipo":"%s","identificacion":%s,"configuracion":"Configuracion QA","convencion":"%s",
                "asistenciaKg":%s,"pesoCorporalKg":%s}}
            """.formatted(carga,"\"KG\"",equipo,
                "MAQUINA".equals(equipo)?"\"Prensa 01\"":"null",convencion,corporal?"8":"null",corporal?"68.5":"null");
        var guardada=write("PUT",ruta,solicitud).andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].realizado").value(realizado))
                .andExpect(jsonPath("$.ejercicios[0].registros[0].contextoCarga.convencion").value(convencion));
        if(corporal) guardada.andExpect(jsonPath("$.ejercicios[0].registros[0].contextoCarga.pesoCorporalKg").value(68.5))
                .andExpect(jsonPath("$.ejercicios[0].registros[0].contextoCarga.asistenciaKg").value(8));
        mvc.perform(put(ruta).header("Authorization",bearer(createUser())).contentType("application/json").content(solicitud))
                .andExpect(status().isNotFound());
        String legado=solicitud.substring(0,solicitud.indexOf(",\"contextoCarga\""))+"}";
        write("PUT",ruta,legado.replace("\"repeticiones\":12","\"repeticiones\":11")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].registros[0].contextoCarga.convencion").value(convencion));
        write("PUT",ruta,legado.substring(0,legado.length()-1)+",\"contextoCarga\":null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].registros[0].contextoCarga").doesNotExist());
        write("PUT",ruta,solicitud).andExpect(status().isOk());
        write("PUT",ruta,set()).andExpect(status().isOk())
                .andExpect(jsonPath("$.ejercicios[0].registros[0].contextoCarga").doesNotExist())
                .andExpect(jsonPath("$.ejercicios[0].registros[0].unidad").value("LB"));
    }

    void perfilIaCompleto(long usuario) {
        jdbc.update("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento,nivel_experiencia,estatura_cm,genero) VALUES (?,'Fixture avanzada','1990-01-01','AVANZADO',165,'MUJER')",usuario);
        jdbc.update("INSERT INTO mediciones_corporales(id_usuario,peso_kg) VALUES (?,70)",usuario);
    }

    @Test void generacionRechazaPerfilIncompletoAntesDeCrearSolicitud() throws Exception {
        long goal=jdbc.queryForObject("SELECT min(id_objetivo) FROM objetivos",Long.class);
        write("POST","/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz",
                "{\"objetivo\":"+goal+",\"minutos\":45,\"nivel\":\"INTERMEDIO\"}")
                .andExpect(status().isPreconditionRequired())
                .andExpect(jsonPath("$.detail").value("fechaNacimiento,pesoKg,estaturaCm,genero,nivelExperiencia"));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM solicitudes_rutina_ia WHERE id_usuario=?",Integer.class,user));
    }

    @Test @EnabledIfEnvironmentVariable(named="FITTRACK_JORNADA_QA",matches="true")
    void ayerDistingueProgramadoIncompletoCompletadoYCoincidenciaParcial() throws Exception {
        perfilIaCompleto(user);
        long rutina=id(write("POST","/api/v1/rutinas",routineBody()).andExpect(status().isCreated()));
        write("PUT","/api/v1/plan-actual",plan(rutina,false)).andExpect(status().isOk());
        var ayer=LocalDate.now(ZoneId.of("America/La_Paz")).minusDays(1);
        jdbc.update("UPDATE planes_entrenamiento SET fecha_inicio=? WHERE id_usuario=?",ayer,user);
        long ajeno=jdbc.queryForObject("SELECT id_grupo_muscular FROM grupos_musculares WHERE codigo='GLUTEOS'",Long.class);
        String avisos="/api/v1/rutinas/propuestas-ia/avisos-ayer?zona=America/La_Paz&grupos="+group+","+ajeno;
        mvc.perform(get(avisos).header("Authorization",bearer)).andExpect(jsonPath("$[0].estado").value("PROGRAMADO"))
                .andExpect(jsonPath("$[0].grupos.length()").value(1));
        long sesion=id(write("POST","/api/v1/sesiones","{}").andExpect(status().isOk()));
        write("PUT",seriesPath(sesion,exercise(sesion),1),set()).andExpect(status().isOk());
        jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=?,id_plan_dia_origen=(SELECT d.id_plan_dia FROM plan_dias d JOIN planes_entrenamiento p USING(id_plan) WHERE p.id_usuario=? AND p.estado='ACTIVO' AND d.dia_semana=?) WHERE id_sesion=?",
                ayer,user,EntrenamientoDto.Dia.values()[ayer.getDayOfWeek().getValue()-1].name(),sesion);
        mvc.perform(get(avisos).header("Authorization",bearer)).andExpect(jsonPath("$[0].estado").value("INCOMPLETO"))
                .andExpect(jsonPath("$[0].sesion").value(sesion));
        write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"PENDIENTE_COMPLETAR\"}").andExpect(status().isOk());
        mvc.perform(get(avisos).header("Authorization",bearer)).andExpect(jsonPath("$[0].sesion").value(sesion));
        long goal=jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='AUMENTAR_FUERZA'",Long.class);
        write("POST","/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz",
                "{\"objetivo\":"+goal+",\"minutos\":45,\"nivel\":\"INTERMEDIO\",\"grupos\":["+group+"]}")
                .andExpect(status().isConflict());
        write("POST","/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz",
                "{\"objetivo\":"+goal+",\"minutos\":45,\"nivel\":\"INTERMEDIO\",\"grupos\":["+group+"],\"sesionesReconocidas\":["+sesion+"]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.dias[0].grupos[0]").value(group));
        assertEquals("PENDIENTE_COMPLETAR",jdbc.queryForObject("SELECT estado FROM sesiones_entrenamiento WHERE id_sesion=?",String.class,sesion));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM series_entrenamiento WHERE id_sesion_ejercicio=?",Integer.class,exercise(sesion)));
        completarFaltantes(sesion);
        write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        mvc.perform(get(avisos).header("Authorization",bearer)).andExpect(jsonPath("$[0].estado").value("COMPLETADO"));
        mvc.perform(get(avisos).header("Authorization",bearer(createUser()))).andExpect(jsonPath("$.length()").value(0));
        jdbc.update("UPDATE sesiones_entrenamiento SET estado='CANCELADO' WHERE id_sesion=?",sesion);
        mvc.perform(get(avisos).header("Authorization",bearer)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test void jornadaCorporalUsaPesoDeLaSesionYAislaElHistorial() throws Exception {
        perfilIaCompleto(user);
        long ejercicio=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT006'",Long.class);
        long objetivo=jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'",Long.class);
        for(int dias : List.of(9,7)) {
            long sesion=start(2), ejecutado=exercise(sesion);
            write("PUT","/api/v1/sesiones/"+sesion+"/ejercicios/"+ejecutado+"/sustitucion",
                "{\"idEjercicio\":"+ejercicio+"}").andExpect(status().isOk());
            String serie="""
                {"repeticiones":12,"carga":0,"unidad":"KG","contextoCarga":{"equipo":"CORPORAL","configuracion":"flexion suelo",
                 "convencion":"CORPORAL","asistenciaKg":0,"pesoCorporalKg":65}}
                """;
            for(int i : List.of(1,2)) write("PUT",seriesPath(sesion,ejecutado,i),serie).andExpect(status().isOk());
            completarFaltantes(sesion);
            write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
            jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=fecha_entrenamiento-? WHERE id_sesion=?",dias,sesion);
        }
        var ml=org.mockito.Mockito.mock(com.fittrack.backend.ml.MlClient.class);
        var mapper=new tools.jackson.databind.ObjectMapper();
        org.mockito.Mockito.when(ml.generarJornada(org.mockito.ArgumentMatchers.anyMap())).thenReturn(mapper.readTree("""
            {"modelo":"random_forest_prioridad","version":"%s","reglas":"jornada-v1","modeloAplicado":true,
             "cantidadSolicitada":1,"cantidadGenerada":1,"minutosEstimados":12,"gruposSinCobertura":[],
             "ejercicios":[{"idEjercicio":%d,"series":3,"repsMin":8,"repsMax":12,"descanso":90}]}
            """.formatted("a".repeat(64),ejercicio)));
        var controller=new RutinaIaController(context.getBean(EntrenamientoService.class),ml,jdbc,mapper,context.getBean(com.fittrack.backend.perfiles.PerfilEntrenamientoController.class));
        var request=new RutinaIaController.JornadaAutomatica(objetivo,90,"AVANZADO",null,null,null);
        var identidad=new LoginResponse.UsuarioResumen(user,"fixture@example.test","USUARIO");
        var respuesta=mapper.valueToTree(controller.jornadaAutomatica(identidad,request,"America/La_Paz"));
        var revision=respuesta.path("revisionCargas").path(Long.toString(ejercicio));
        assertEquals("EVIDENCIA_CORPORAL",revision.path("estado").asString());
        assertEquals(2,revision.path("diasConRepeticiones").asInt());
        assertTrue(respuesta.path("cargasOrientativas").isEmpty());
        assertTrue(jdbc.queryForObject("""
            SELECT datos_entrada->'revisionCargas'->?->>'estado'='EVIDENCIA_CORPORAL'
            FROM solicitudes_rutina_ia WHERE id_solicitud=?
            """,Boolean.class,Long.toString(ejercicio),respuesta.path("id").asLong()));
        jdbc.update("""
            UPDATE configuraciones_carga_serie SET peso_corporal_kg=66 WHERE id_serie IN (
                SELECT st.id_serie FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio)
                JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario=?
                AND s.fecha_entrenamiento=(SELECT max(fecha_entrenamiento) FROM sesiones_entrenamiento WHERE id_usuario=?))
            """,user,user);
        var distinto=mapper.valueToTree(controller.jornadaAutomatica(identidad,request,"America/La_Paz"));
        var sinEvidencia=distinto.path("revisionCargas").path(Long.toString(ejercicio));
        assertEquals("CONTEXTO_CORPORAL_DISTINTO",sinEvidencia.path("estado").asString());
        assertEquals(2,sinEvidencia.path("diasEjecucion").asInt());
        assertTrue(sinEvidencia.path("motivos").toString().contains("CORPORAL_PESO_DISTINTO"));
        long otro = createUser();
        perfilIaCompleto(otro);
        var nueva=mapper.valueToTree(controller.jornadaAutomatica(
            new LoginResponse.UsuarioResumen(otro,"other@example.test","USUARIO"),request,"America/La_Paz"));
        assertTrue(nueva.path("revisionCargas").path(Long.toString(ejercicio)).path("registrosEvaluados").isEmpty());
    }

    @Test void jornadaAutomaticaPersisteSoloReferenciasComparablesYManejaFallos() throws Exception {
        // Keep this load-reference scenario at the intended strength repetition range.
        perfilIaCompleto(user);
        long goal = jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='AUMENTAR_FUERZA'",Long.class);
        long ejercicio = jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        for (int dias : List.of(8, 10)) {
            long sesion = start(2);
            for (int i : List.of(1,2)) write("PUT",seriesPath(sesion,exercise(sesion),i),
                    "{\"repeticiones\":8,\"carga\":"+(dias==8?25:30)+",\"unidad\":\"KG\"}").andExpect(status().isOk());
            completarFaltantes(sesion);
            write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
            jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento = fecha_entrenamiento - ? WHERE id_sesion=?", dias,sesion);
        }
        var proveedor = org.mockito.Mockito.mock(com.fittrack.backend.ml.MlClient.class);
        var mapper = new tools.jackson.databind.ObjectMapper();
        var controller = new RutinaIaController(context.getBean(EntrenamientoService.class),proveedor,jdbc,mapper,context.getBean(com.fittrack.backend.perfiles.PerfilEntrenamientoController.class));
        var usuario = new LoginResponse.UsuarioResumen(user,"fixture@example.test","USUARIO");
        long hipertrofia = jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'",Long.class);
        var solicitud = new RutinaIaController.JornadaAutomatica(goal,90,"AVANZADO",null,null,List.of(hipertrofia));
        org.mockito.Mockito.when(proveedor.generarJornada(org.mockito.ArgumentMatchers.anyMap())).thenAnswer(invocacion -> {
            Map<String,Object> payload = invocacion.getArgument(0);
            assertEquals(Set.of("objetivos","grupos","nivel","minutos","candidatos"),payload.keySet());
            assertEquals(Set.of("FUERZA","HIPERTROFIA"),new HashSet<>((Collection<?>)payload.get("objetivos")));
            return mapper.readTree("""
              {"modelo":"random_forest_prioridad","version":"%s","reglas":"jornada-v1","modeloAplicado":true,
               "cantidadSolicitada":1,"cantidadGenerada":1,"minutosEstimados":14,"gruposSinCobertura":[],
               "ejercicios":[{"idEjercicio":%d,"series":3,"repsMin":5,"repsMax":8,"descanso":150}]}
              """.formatted("a".repeat(64),ejercicio));
        });
        var respuesta = mapper.valueToTree(controller.jornadaAutomatica(usuario,solicitud,"America/La_Paz"));
        assertTrue(respuesta.path("cargasOrientativas").isEmpty());
        var revision=respuesta.path("revisionCargas").path(Long.toString(ejercicio));
        assertEquals("ABSTENCION",revision.path("estado").asString());
        assertEquals(2,revision.path("diasConRepeticiones").asInt());
        assertTrue(revision.path("motivos").toString().contains("CONFIGURACION_NO_REGISTRADA"));
        assertEquals(4,revision.path("registrosEvaluados").size());
        assertTrue(jdbc.queryForObject("""
            SELECT datos_entrada->'revisionCargas'->?->>'estado'='ABSTENCION'
            FROM solicitudes_rutina_ia WHERE id_solicitud=?
            """,Boolean.class,Long.toString(ejercicio),respuesta.path("id").asLong()));
        for (int dias : List.of(9, 7)) {
            long sesion=start(2);
            String contexto="""
                {"repeticiones":8,"carga":%s,"unidad":"%s","contextoCarga":{
                    "equipo":"BARRA","configuracion":"Barra de 20 kg más discos","convencion":"TOTAL"}}
                """.formatted(dias==9?"100":"40",dias==9?"LB":"KG");
            for(int i : List.of(1,2)) {
                var ruta=seriesPath(sesion,exercise(sesion),i);
                write("PUT",ruta,contexto.replace("BARRA","MANCUERNAS")).andExpect(status().isBadRequest());
                write("PUT",ruta,contexto).andExpect(status().isOk())
                    .andExpect(jsonPath("$.ejercicios[0].registros["+ (i-1) +"].contextoCarga.convencion").value("TOTAL"));
            }
            completarFaltantes(sesion);
            write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
            jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=fecha_entrenamiento-? WHERE id_sesion=?",dias,sesion);
        }
        var compatible=mapper.valueToTree(controller.jornadaAutomatica(usuario,solicitud,"America/La_Paz"));
        var carga=compatible.path("cargasOrientativas").path(Long.toString(ejercicio));
        assertEquals(40,carga.path("kg").asInt());
        assertEquals("TOTAL",carga.path("convencion").asString());
        assertEquals(ejercicio,carga.path("idEjercicio").asLong());
        assertEquals(4,carga.path("series").size());
        assertEquals(LocalDate.now(ZoneId.of("America/La_Paz")).minusDays(7).toString(),carga.path("fechaReferencia").asString());
        assertTrue(jdbc.queryForObject("""
            SELECT resultado_generado->'cargasOrientativas'->?->>'convencion'='TOTAL'
            FROM solicitudes_rutina_ia WHERE id_solicitud=?
            """,Boolean.class,Long.toString(ejercicio),compatible.path("id").asLong()));

        long otro=createUser();
        perfilIaCompleto(otro);
        var ajena=mapper.valueToTree(controller.jornadaAutomatica(
            new LoginResponse.UsuarioResumen(otro,"other@example.test","USUARIO"),solicitud,"America/La_Paz"));
        assertTrue(ajena.path("revisionCargas").path(Long.toString(ejercicio)).path("registrosEvaluados").isEmpty());
        assertFalse(respuesta.path("contextoIndividual").toString().contains("fixture@example.test"));



        write("PUT","/api/v1/perfil/web/evaluacion","{\"ejercicios\":[{\"idEjercicio\":"+ejercicio+",\"experiencia\":\"PUEDO\",\"evitar\":false,\"equipo\":null}]}")
            .andExpect(status().isOk());
        assertEquals(502,assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> controller.jornadaAutomatica(usuario,solicitud,"America/La_Paz")).getStatusCode().value(),
            "An old ML service must not silently ignore contextual preferences");
        write("PUT","/api/v1/perfil/web/evaluacion","{\"ejercicios\":[]}").andExpect(status().isOk());

        var fallos = List.of(new org.springframework.web.client.ResourceAccessException("Conexión local"),
                new org.springframework.web.client.ResourceAccessException("Timeout",new java.net.SocketTimeoutException()),
                new org.springframework.web.client.RestClientException("JSON inválido"));
        for (var fallo : fallos) {
            org.mockito.Mockito.doThrow(fallo).when(proveedor).generarJornada(org.mockito.ArgumentMatchers.anyMap());
            var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                    () -> controller.jornadaAutomatica(usuario,solicitud,"America/La_Paz"));
            assertEquals(fallo instanceof org.springframework.web.client.ResourceAccessException ? 503 : 502,
                    error.getStatusCode().value());
        }
        org.mockito.Mockito.doReturn(mapper.readTree("""
            {"modelo":"random_forest_prioridad","version":"%s","reglas":"jornada-v1","modeloAplicado":false,
            "cantidadSolicitada":1,"cantidadGenerada":0,"minutosEstimados":0,"gruposSinCobertura":["PECHO"],"ejercicios":[]}
            """.formatted("a".repeat(64)))).when(proveedor).generarJornada(org.mockito.ArgumentMatchers.anyMap());
        assertEquals(422,assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.jornadaAutomatica(usuario,solicitud,"America/La_Paz")).getStatusCode().value());
        org.mockito.Mockito.doReturn(mapper.readTree("""
            {"modelo":"random_forest_prioridad","version":"%s","reglas":"jornada-v1","modeloAplicado":false,
            "cantidadSolicitada":1,"cantidadGenerada":0,"minutosEstimados":0,"ejercicios":[]}
            """.formatted("a".repeat(64)))).when(proveedor).generarJornada(org.mockito.ArgumentMatchers.anyMap());
        assertEquals(502,assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.jornadaAutomatica(usuario,solicitud,"America/La_Paz")).getStatusCode().value());
        assertEquals(6,jdbc.queryForObject("""
            SELECT count(*) FROM solicitudes_rutina_ia WHERE id_usuario=? AND estado='ERROR' AND resultado_generado IS NULL
            """,Integer.class,user));
    }

    @Test @EnabledIfEnvironmentVariable(named = "FITTRACK_JORNADA_QA", matches = "true")
    void preferenciasDePerfilCambianEquipoYVolumenSinCambiarElContratoAnterior() throws Exception {
        perfilIaCompleto(user);
        String ruta = "/api/v1/perfil/web/entrenamiento";
        mvc.perform(get(ruta).header("Authorization",bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.limitarEquipo").value(false));
        write("PUT",ruta,"{\"inicioGradual\":true,\"limitarEquipo\":true,\"equipos\":[999999]}")
                .andExpect(status().isBadRequest());
        String prefs = "{\"inicioGradual\":true,\"limitarEquipo\":true,\"equipos\":[]}";
        var mapper = new tools.jackson.databind.ObjectMapper();
        long goal = jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='AUMENTAR_FUERZA'",Long.class);
        String generar = "/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz";
        String entrada = "{\"objetivo\":"+goal+",\"minutos\":90,\"nivel\":\"AVANZADO\"}";
        var base = mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        write("PUT",ruta,prefs.replace("\"inicioGradual\":true","\"inicioGradual\":false"))
                .andExpect(status().isOk());
        var soloEquipo = mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertNotEquals(base.path("dias"),soloEquipo.path("dias"));
        assertEquals(2,soloEquipo.path("dias").get(0).path("ejercicios").get(0).path("series").asInt(),"Initial dosage without comparable history is capped at two sets");

        write("PUT",ruta,prefs).andExpect(status().isOk()).andExpect(jsonPath("$.inicioGradual").value(true));
        var adaptada = mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var original = base.path("dias").get(0).path("ejercicios");
        var ejercicios = adaptada.path("dias").get(0).path("ejercicios");
        assertNotEquals(original,ejercicios);
        for (var ejercicio : ejercicios) {
            assertEquals(2,ejercicio.path("series").asInt());
            assertEquals(0,jdbc.queryForObject("""
                SELECT count(*) FROM ejercicios_equipamientos q JOIN equipamientos e USING(id_equipamiento)
                WHERE q.id_ejercicio=? AND e.codigo IS DISTINCT FROM 'CORPORAL'
                """,Integer.class,ejercicio.path("idEjercicio").asLong()));
        }
        assertTrue(adaptada.path("motivos").toString().contains("EQUIPO_DISPONIBLE"));
        assertTrue(adaptada.path("minutosEstimados").asInt() <= soloEquipo.path("minutosEstimados").asInt());
        assertTrue(adaptada.path("dosificacion").toString().contains("INICIO_GRADUAL"));

        long barra = jdbc.queryForObject("SELECT id_equipamiento FROM equipamientos WHERE codigo='BARRA'",Long.class);
        write("PUT",ruta,prefs.replace("[]","["+barra+"]")).andExpect(status().isOk())
                .andExpect(jsonPath("$.equipos[0]").value(barra));
        String perfil = "{\"nombre\":\"Prueba\",\"fechaNacimiento\":\"1981-01-01\",\"estaturaCm\":%d,"
                + "\"pesoKg\":70,\"nivelExperiencia\":\"AVANZADO\",\"disponibilidadSemanal\":3,\"genero\":\"MUJER\"}";
        write("PUT","/api/v1/perfil/web",perfil.formatted(155)).andExpect(status().isOk());
        var personaBaja = mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        write("PUT","/api/v1/perfil/web",perfil.formatted(181)).andExpect(status().isOk());
        var personaAlta = mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(personaBaja.path("dias"),personaAlta.path("dias"));
        assertEquals(personaBaja.path("cargasOrientativas"),personaAlta.path("cargasOrientativas"));
        var credencial = bearer;
        bearer = bearer(createUser());
        mvc.perform(get(ruta).header("Authorization",bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.inicioGradual").value(false));
        bearer = credencial;
    }

    @Test @EnabledIfEnvironmentVariable(named = "FITTRACK_JORNADA_QA", matches = "true")
    void jornadaAutomaticaConModeloRealRespetaHistorialTiempoYAislamiento() throws Exception {
        perfilIaCompleto(user);
        long goal = jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='AUMENTAR_FUERZA'",Long.class);
        String auto = "/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz";
        String solicitud = "{\"objetivo\":" + goal + ",\"minutos\":30,\"nivel\":\"PRINCIPIANTE\"}";
        var mapper = new tools.jackson.databind.ObjectMapper();
        var corta = mapper.readTree(write("POST",auto,solicitud).andExpect(status().isOk())
                .andExpect(jsonPath("$.minutosEstimados").value(org.hamcrest.Matchers.lessThanOrEqualTo(30)))
                .andExpect(jsonPath("$.cargasOrientativas").isEmpty())
                .andExpect(jsonPath("$.reglasPersonalizacion").value("personalizacion-v6"))
                .andReturn().getResponse().getContentAsString());
        assertTrue(corta.get("modeloAplicado").asBoolean());
        for (var ejercicio : corta.path("dias").get(0).path("ejercicios")) {
            var razones = corta.path("explicacionesEjercicios").path(ejercicio.path("idEjercicio").asText());
            assertTrue(razones.toString().contains("NIVEL_GRUPOS_COMPATIBLES"));
            assertTrue(razones.toString().contains("PUNTO_INICIAL_SIN_EVIDENCIA_SUFICIENTE"));
            assertFalse(ejercicio.hasNonNull("carga"));
        }
        assertTrue(corta.path("explicacionesEjercicios").toString().contains("PRIORIDAD_MODELO"));
        assertTrue(corta.get("version").asString().matches("[a-f0-9]{64}"));
        String ownerBearer = bearer;
        bearer = bearer(createUser());
        long externo = start();
        write("PUT",seriesPath(externo,exercise(externo),1),set()).andExpect(status().isOk());
        completarFaltantes(externo);
        write("PUT","/api/v1/sesiones/"+externo+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        bearer = ownerBearer;
        var aislada = mapper.readTree(write("POST",auto,solicitud).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertEquals(corta.get("dias"),aislada.get("dias"));
        assertEquals(corta.get("motivos"),aislada.get("motivos"));

        var larga = mapper.readTree(write("POST",auto,solicitud.replace("30","90")).andExpect(status().isOk())
                .andExpect(jsonPath("$.minutosEstimados").value(org.hamcrest.Matchers.lessThanOrEqualTo(90)))
                .andReturn().getResponse().getContentAsString());
        assertTrue(larga.get("cantidadGenerada").asInt() > corta.get("cantidadGenerada").asInt());
        assertEquals("GENERADA",jdbc.queryForObject("SELECT estado FROM solicitudes_rutina_ia WHERE id_solicitud=?",String.class,larga.get("id").asLong()));
        assertNull(jdbc.queryForObject("SELECT id_grupo_muscular_solicitado FROM solicitudes_rutina_ia WHERE id_solicitud=?",Long.class,larga.get("id").asLong()));
        long rutinaIa = id(write("POST","/api/v1/rutinas/propuestas-ia/"+larga.get("id").asLong()+"/guardar",
                larga.get("dias").get(0).toString()).andExpect(status().isOk()));
        mvc.perform(get("/api/v1/entrenamiento-hoy").header("Authorization",bearer))
                .andExpect(jsonPath("$.estado").value("SIN_PLAN"));
        write("PUT","/api/v1/plan-actual",plan(rutinaIa,false)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/entrenamiento-hoy").header("Authorization",bearer))
                .andExpect(jsonPath("$.rutina.id").value(rutinaIa));
        long sesionIa = id(write("POST","/api/v1/sesiones","{}").andExpect(status().isOk()));
        assertEquals(larga.path("id").asLong(),jdbc.queryForObject(
            "SELECT id_solicitud_ia FROM sesiones_entrenamiento WHERE id_sesion=?",Long.class,sesionIa));
        assertEquals("06ec4ed8858f399387db2395f5106f852524cb07e6c6ae3f2f8575a15e7297fd",jdbc.queryForObject("""
            SELECT resultado_generado #>> '{ml,datasetSha256}' FROM solicitudes_rutina_ia WHERE id_solicitud=?
            """,String.class,larga.path("id").asLong()));
        assertTrue(jdbc.queryForObject("""
            SELECT rutina_aceptada #> '{ejercicios,0,notas}' IS NULL
                AND jsonb_array_length(rutina_aceptada->'ejercicios')>0
            FROM solicitudes_rutina_ia WHERE id_solicitud=?
            """,Boolean.class,larga.path("id").asLong()));
        write("PUT","/api/v1/sesiones/"+sesionIa+"/cierre","{\"estado\":\"CANCELADO\"}").andExpect(status().isOk());

        long rutinaReciente = id(write("POST","/api/v1/rutinas",routineBody().replace("\"series\":3","\"series\":6"))
                .andExpect(status().isCreated()));
        write("PUT","/api/v1/plan-actual",plan(rutinaReciente,false)).andExpect(status().isOk());
        long sesion = id(write("POST","/api/v1/sesiones","{}").andExpect(status().isOk()));
        for (int i=1;i<=6;i++) write("PUT",seriesPath(sesion,exercise(sesion),i),set()).andExpect(status().isOk());
        completarFaltantes(sesion);
        write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        var personal = mapper.readTree(write("POST",auto,solicitud.replace("30","90")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(personal.get("motivos").toString().contains("TRABAJO_RECIENTE"));
        assertNotEquals(larga.get("dias").get(0).get("grupos"),personal.get("dias").get(0).get("grupos"));

        String perfil = "{\"nombre\":\"Prueba\",\"fechaNacimiento\":\"1981-01-01\",\"estaturaCm\":175,"
                + "\"pesoKg\":70,\"nivelExperiencia\":\"PRINCIPIANTE\",\"disponibilidadSemanal\":3,"
                + "\"genero\":\"MUJER\",\"idsObjetivos\":["+goal+"]}";
        write("PUT","/api/v1/perfil",perfil).andExpect(status().isOk()).andExpect(jsonPath("$.genero").value("MUJER"));
        String anterior = "{\"objetivos\":["+goal+"],\"grupos\":["+group+"],\"minutos\":30}";
        long idAnterior = id(write("POST","/api/v1/rutinas/propuestas-ia/jornada",anterior).andExpect(status().isOk())
                .andExpect(jsonPath("$.reglasPersonalizacion").doesNotExist()));
        write("POST","/api/v1/rutinas/propuestas-ia/"+idAnterior+"/descartar","{}").andExpect(status().isNoContent());
        write("POST",auto.replace("America/La_Paz","NoExiste"),solicitud).andExpect(status().isBadRequest());
    }

    @Test void dashboardsUsanEntrenamientosCompletadosYAislanUsuarios() throws Exception {
        var base = LocalDate.now(java.time.ZoneId.of("America/La_Paz")).withDayOfMonth(1).minusMonths(4);
        var mes = base.plusMonths(1);
        var fechas = List.of(base.plusDays(1), base.plusDays(3), mes.plusDays(1), mes.plusDays(3), mes.plusDays(4), mes.plusDays(5));
        for (int i=0; i<fechas.size(); i++) {
            long sesion = start(1);
            int reps = i==2 || i==3 ? 12 : 10;
            String carga = i==4 ? "55.12" : i==5 ? "18" : "20";
            String unidad = i==4 ? "LB" : "KG";
            write("PUT", seriesPath(sesion, exercise(sesion), 1),
                "{\"repeticiones\":"+reps+",\"carga\":"+carga+",\"unidad\":\""+unidad+"\"}").andExpect(status().isOk());
            completarFaltantes(sesion);
            write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
            jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=? WHERE id_sesion=?", fechas.get(i),sesion);
            jdbc.update("""
                INSERT INTO configuraciones_carga_serie(id_serie,id_equipamiento,configuracion,convencion)
                SELECT id_serie,?,'Prueba','TOTAL' FROM series_entrenamiento WHERE id_sesion_ejercicio=?
                """,equipment,exercise(sesion));
        }
        String path="/api/v1/progreso/dashboard";
        mvc.perform(get(path).param("fecha",fechas.get(2).toString()).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totales.series").value(1))
            .andExpect(jsonPath("$.totales.repeticiones").value(12))
            .andExpect(jsonPath("$.totales.ejerciciosRealizados").value(1))
            .andExpect(jsonPath("$.musculos[0].series").value(1))
            .andExpect(jsonPath("$.ejercicios[0].codigosGrupos").isNotEmpty())
            .andExpect(jsonPath("$.evolucionMuscular[0].realizados").value(1))
            .andExpect(jsonPath("$.evolucionMuscular[0].carga").value(20))
            .andExpect(jsonPath("$.evolucionMuscular[0].volumen").value(240))
            .andExpect(jsonPath("$.ejerciciosDia[0].carga").value(20))
            .andExpect(jsonPath("$.cambiosDia[0].metrica").value("REPETICIONES"))
            .andExpect(jsonPath("$.cambiosDia[0].estado").value("PROGRESO"));
        mvc.perform(get(path).param("fecha",fechas.get(4).toString()).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.cambiosDia[0].metrica").value("CARGA"))
            .andExpect(jsonPath("$.cambiosDia[0].despues").value(25.0))
            .andExpect(jsonPath("$.cambiosDia[0].estado").value("PROGRESO"));
        mvc.perform(get(path).param("periodo","ULTIMO").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.cambiosDia[0].estado").value("DESCENSO"));
        jdbc.update("""
            UPDATE configuraciones_carga_serie SET configuracion='Otra'
            WHERE id_serie IN (SELECT t.id_serie FROM serie_tramos t JOIN sesion_ejercicios e USING(id_sesion_ejercicio)
            JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario=? AND s.fecha_entrenamiento=?)
            """,user,fechas.getLast());
        mvc.perform(get(path).param("periodo","ULTIMO").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.cambiosDia").isEmpty());
        mvc.perform(get(path).param("periodo","SEMANA").param("fecha",fechas.get(3).toString()).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.actividad").isNotEmpty());
        mvc.perform(get(path).param("periodo","MES").param("fecha",mes.toString()).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totales.sesiones").value(4))
            .andExpect(jsonPath("$.sesiones.length()").value(4))
            .andExpect(jsonPath("$.totales.ejerciciosRealizados").value(4))
            .andExpect(jsonPath("$.totales.ejercicios").value(1))
            .andExpect(jsonPath("$.ejercicios[0].mejorCarga").value(25.0))
            .andExpect(jsonPath("$.comparacion.ejercicios[0].estado").value("PROGRESO"));
        long exerciseId=jdbc.queryForObject("""
            SELECT e.id_ejercicio_realizado FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion)
            WHERE s.id_usuario=? ORDER BY s.fecha_entrenamiento LIMIT 1
            """,Long.class,user);
        long abierta = start(1);
        write("PUT", seriesPath(abierta, exercise(abierta), 1),
            "{\"repeticiones\":10,\"carga\":100,\"unidad\":\"KG\"}").andExpect(status().isOk());
        mvc.perform(get(path).param("periodo","HISTORICO").param("ejercicio",Long.toString(exerciseId)).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.evolucion.length()").value(6))
            .andExpect(jsonPath("$.evolucion[0].sesiones").value(1))
            .andExpect(jsonPath("$.evolucion[0].series").value(1))
            .andExpect(jsonPath("$.sesionesDetalle.length()").value(6))
            .andExpect(jsonPath("$.evolucion[0].volumen").value(200))
            .andExpect(jsonPath("$.evolucion[0].fecha").value(fechas.getFirst().toString()))
            .andExpect(jsonPath("$.comparacionHistorica.registros").value(6))
            .andExpect(jsonPath("$.comparacionHistorica.inicial.carga").value(20.0))
            .andExpect(jsonPath("$.comparacionHistorica.actual.carga").value(18.0))
            .andExpect(jsonPath("$.comparacionHistorica.medidas[0].estado").value("NO_COMPARABLE"));
        write("PUT","/api/v1/sesiones/"+abierta+"/cierre","{\"estado\":\"CANCELADO\"}").andExpect(status().isOk());
        mvc.perform(get(path).param("periodo","HISTORICO").param("ejercicio",Long.toString(exerciseId)).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.comparacionHistorica.registros").value(6));
        mvc.perform(get(path).param("periodo","HISTORICO").param("ejercicio",Long.toString(exerciseId))
                .header("Authorization",bearer(createUser())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.comparacionHistorica.registros").value(0));
        mvc.perform(get(path).param("periodo","HISTORICO").param("zona","Pacific/Kiritimati").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.hoy").value(LocalDate.now(java.time.ZoneId.of("Pacific/Kiritimati")).toString()))
            .andExpect(jsonPath("$.totales.primera").value(fechas.getFirst().toString()))
            .andExpect(jsonPath("$.actividad.length()").value(2));
        mvc.perform(get(path).param("periodo","HISTORICO").header("Authorization",bearer(createUser())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totales.sesiones").value(0))
            .andExpect(jsonPath("$.evolucionMuscular").isEmpty())
            .andExpect(jsonPath("$.actividad").isEmpty());
        long cursor=jdbc.queryForObject("SELECT max(id_sesion) FROM sesiones_entrenamiento WHERE id_usuario=? AND estado='COMPLETADO'",Long.class,user);
        mvc.perform(get(path).param("periodo","HISTORICO").param("antes",Long.toString(cursor)).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.historial.length()").value(5))
            .andExpect(jsonPath("$.totales").doesNotExist());
        mvc.perform(get(path).param("periodo","HISTORICO").param("antes",Long.toString(cursor)).header("Authorization",bearer(createUser())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.historial").isEmpty());
        mvc.perform(get(path).header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.sesiones").isEmpty());
    }

    @Test void comparativaHistoricaNormalizaLibrasYConservaRegistroUnico() throws Exception {
        var fecha = LocalDate.now(ZoneId.of("America/La_Paz")).minusDays(10);
        String path = "/api/v1/progreso/dashboard";
        long ejercicio = 0;
        for (int i=0; i<2; i++) {
            long sesion = start(1), realizado = exercise(sesion);
            write("PUT",seriesPath(sesion,realizado,1),i == 0
                ? "{\"repeticiones\":10,\"carga\":20,\"unidad\":\"KG\"}"
                : "{\"repeticiones\":10,\"carga\":55.12,\"unidad\":\"LB\"}").andExpect(status().isOk());
            completarFaltantes(sesion);
            write("PUT","/api/v1/sesiones/"+sesion+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
            jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=? WHERE id_sesion=?",fecha.plusDays(i),sesion);
            ejercicio = jdbc.queryForObject("SELECT id_ejercicio_realizado FROM sesion_ejercicios WHERE id_sesion_ejercicio=?",Long.class,realizado);
            if (i==0) mvc.perform(get(path).param("periodo","HISTORICO").param("ejercicio",Long.toString(ejercicio))
                    .header("Authorization",bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.comparacionHistorica.medidas[0].estado").value("UNICA"));
        }
        mvc.perform(get(path).param("periodo","HISTORICO").param("ejercicio",Long.toString(ejercicio))
                .header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.comparacionHistorica.actual.carga").value(25.0))
            .andExpect(jsonPath("$.comparacionHistorica.medidas[0].diferencia").value(5.0))
            .andExpect(jsonPath("$.comparacionHistorica.medidas[0].porcentaje").value(25.0));
        mvc.perform(get(path).param("periodo","SEMANA").param("fecha",fecha.toString()).param("ejercicio",Long.toString(ejercicio))
                .header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.comparacionHistorica").doesNotExist());
    }

    @Test void comparacionUsaFechasDistintasYCargaEquivalenteDelUsuario() throws Exception {
        var hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        var lunes = hoy.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
        for (int offset : List.of(14, 13, 7, 6, 6, 5)) {
            long sesion = start(1);
            write("PUT", seriesPath(sesion, exercise(sesion), 1),
                    "{\"repeticiones\":" + (offset >= 13 ? 10 : 12) + ",\"carga\":20,\"unidad\":\"KG\"}")
                    .andExpect(status().isOk());
            if(offset!=5) completarFaltantes(sesion);
            write("PUT", "/api/v1/sesiones/" + sesion + "/cierre",
                    offset == 5 ? "{\"estado\":\"PENDIENTE_COMPLETAR\"}" : "{\"estado\":\"COMPLETADO\"}")
                    .andExpect(status().isOk());
            jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=? WHERE id_sesion=?", lunes.minusDays(offset), sesion);
            jdbc.update("""
                INSERT INTO configuraciones_carga_serie(id_serie,id_equipamiento,configuracion,convencion)
                SELECT id_serie,?,'Prueba','TOTAL' FROM series_entrenamiento WHERE id_sesion_ejercicio=?
                """,equipment,exercise(sesion));
        }
        for (int intento=0; intento<2; intento++) {
            mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comparaciones[0].anterior.sesiones").value(2))
                .andExpect(jsonPath("$.comparaciones[0].reciente.sesiones").value(3))
                .andExpect(jsonPath("$.comparaciones[0].reciente.dias").value(2))
                .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].metrica").value("REPETICIONES"))
                .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("PROGRESO"));
        }
        var ids = jdbc.queryForList("""
            SELECT st.id_serie FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio)
            JOIN sesiones_entrenamiento s USING(id_sesion)
            WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.fecha_entrenamiento>=?
            """,Long.class,user,lunes.minusDays(7));
        for (long serie : ids) {
            jdbc.update("UPDATE series_entrenamiento SET repeticiones=10,carga=55.1156,unidad_carga='LB',carga_kg_normalizada=25 WHERE id_serie=?",serie);
        }
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].metrica").value("CARGA"))
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("PROGRESO"));
        long otroEquipo = jdbc.queryForObject(
            "SELECT min(id_equipamiento) FROM equipamientos WHERE id_equipamiento<>?",Long.class,equipment);
        for (long serie : ids) {
            jdbc.update("UPDATE configuraciones_carga_serie SET id_equipamiento=? WHERE id_serie=?",otroEquipo,serie);
        }
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("DATOS_INSUFICIENTES"));
        for (long serie : ids) {
            jdbc.update("UPDATE configuraciones_carga_serie SET id_equipamiento=?,convencion='POR_LADO' WHERE id_serie=?",equipment,serie);
        }
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("DATOS_INSUFICIENTES"));
        for (long serie : ids) {
            jdbc.update("UPDATE configuraciones_carga_serie SET convencion='TOTAL',configuracion='Otra' WHERE id_serie=?",serie);
        }
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("DATOS_INSUFICIENTES"));
        jdbc.update("""
            UPDATE series_entrenamiento st SET carga=NULL,unidad_carga=NULL,carga_kg_normalizada=NULL,
                repeticiones=CASE WHEN s.fecha_entrenamiento>=? THEN 12 ELSE 10 END
            FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion)
            WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio AND s.id_usuario=? AND s.estado='COMPLETADO'
            """,lunes.minusDays(7),user);
        jdbc.update("""
            UPDATE configuraciones_carga_serie c SET configuracion='Autocarga',convencion='CORPORAL',
                peso_corporal_kg=70,asistencia_kg=0
            FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio)
                JOIN sesiones_entrenamiento s USING(id_sesion)
            WHERE c.id_serie=st.id_serie AND s.id_usuario=? AND s.estado='COMPLETADO'
            """,user);
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].referencia").value(0))
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("PROGRESO"));
        mvc.perform(get("/api/v1/progreso/dashboard").param("fecha",lunes.minusDays(7).toString()).header("Authorization",bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cambiosDia[0].referencia").value(0))
            .andExpect(jsonPath("$.cambiosDia[0].estado").value("PROGRESO"))
            .andExpect(jsonPath("$.ejerciciosDia[0].asistencia").value(0));
        for (var configuracion : List.of("peso_corporal_kg=75,asistencia_kg=0",
                "peso_corporal_kg=70,asistencia_kg=5", "peso_corporal_kg=70,asistencia_kg=NULL")) {
            for (long serie : ids) jdbc.update("UPDATE configuraciones_carga_serie SET "+configuracion+" WHERE id_serie=?",serie);
            mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("DATOS_INSUFICIENTES"));
            mvc.perform(get("/api/v1/progreso/dashboard").param("fecha",lunes.minusDays(7).toString()).header("Authorization",bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cambiosDia").isEmpty());
        }
        for (long serie : ids) {
            jdbc.update("UPDATE configuraciones_carga_serie SET asistencia_kg=0 WHERE id_serie=?",serie);
            jdbc.update("""
                UPDATE sesion_ejercicios e SET id_ejercicio_realizado=(
                    SELECT min(id_ejercicio) FROM ejercicios WHERE id_ejercicio<>e.id_ejercicio_realizado),
                    es_sustitucion=(e.id_ejercicio_planificado IS NOT NULL)
                WHERE e.id_sesion_ejercicio=(SELECT id_sesion_ejercicio FROM series_entrenamiento WHERE id_serie=?)
                """,serie);
        }
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comparaciones[0].ejercicios.length()").value(2))
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[0].estado").value("DATOS_INSUFICIENTES"))
            .andExpect(jsonPath("$.comparaciones[0].ejercicios[1].estado").value("DATOS_INSUFICIENTES"));
        bearer = bearer(createUser());
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.comparaciones[0].reciente.sesiones").value(0))
            .andExpect(jsonPath("$.comparaciones[0].ejercicios").isEmpty());
    }

    @Test void contextoAutomaticoPermiteSeleccionarObjetivosSinCambiarContratoAnterior() throws Exception {
        mvc.perform(get("/api/v1/rutinas/contexto-ia").header("Authorization",bearer))
            .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/rutinas/contexto-ia").param("permitirSinObjetivos","true").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.objetivos").isEmpty())
            .andExpect(jsonPath("$.faltantes").isNotEmpty());
    }

    @Autowired TendenciaController tendencias;

    @Test void resumenMensualCierraDiciembreEnEneroYOmiteMesVacio() throws Exception {
        var medianoche = Instant.parse("2026-01-01T02:00:00Z");
        var utc = medianoche.atZone(ZoneOffset.UTC).toLocalDate();
        var local = medianoche.atZone(ZoneId.of("America/La_Paz")).toLocalDate();
        assertEquals(LocalDate.of(2026,1,1),utc);
        assertEquals(LocalDate.of(2025,12,31),local);
        long sesion = start();
        write("PUT", seriesPath(sesion, exercise(sesion), 1), set()).andExpect(status().isOk());
        completarFaltantes(sesion);
        write("PUT", "/api/v1/sesiones/" + sesion + "/cierre", "{\"estado\":\"COMPLETADO\"}")
            .andExpect(status().isOk());
        jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=? WHERE id_sesion=?",local,sesion);
        tendencias.guardarResumenes(user,local);
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido").isEmpty());
        tendencias.guardarResumenes(user,utc);
        tendencias.guardarResumenes(user,utc);
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM retroalimentaciones WHERE id_usuario=? AND modelo_ia='resumen-periodo-v1'
                 AND datos_contexto->>'tipo'='mesCerrado' AND datos_contexto->>'inicio'='2025-12-01'
                 AND datos_contexto->>'fin'='2025-12-31'
            """,Integer.class,user));
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].titulo").value("Resumen mensual"));
        bearer=bearer(createUser());
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido").isEmpty());
    }

    @Test void resumenSemanalSePersisteUnaVezYSiguePrivado() throws Exception {
        var hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        var domingo = hoy.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
            .minusDays(1);
        long sesion = start();
        write("PUT", seriesPath(sesion, exercise(sesion), 1), set()).andExpect(status().isOk());
        completarFaltantes(sesion);
        write("PUT", "/api/v1/sesiones/" + sesion + "/cierre", "{\"estado\":\"COMPLETADO\"}")
            .andExpect(status().isOk());
        jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=? WHERE id_sesion=?",domingo,sesion);
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido").isEmpty());
        for (int i=0; i<2; i++) {
            write("POST","/api/v1/progreso/tendencias/resumenes?zona=America/La_Paz","{}")
                .andExpect(status().isNoContent());
        }
        write("POST","/api/v1/progreso/tendencias?zona=America/La_Paz","{}").andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM retroalimentaciones WHERE id_usuario=? AND modelo_ia='resumen-periodo-v1'
                AND datos_contexto->>'tipo'='semanaCerrada'
            """, Integer.class,user));
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[?(@.titulo == 'Resumen semanal')].contexto").value("/app/progreso"));
        bearer=bearer(createUser());
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido").isEmpty());
    }

    @Test void sesionesNuevasSinPerfilActualizanTendenciaYNotificacion() throws Exception {
        String trends = "/api/v1/progreso/tendencias";
        write("POST", trends, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        for (int i = 0; i < 4; i++) {
            long session = start();
            write("PUT", seriesPath(session, exercise(session), 1),
                    "{\"repeticiones\":10,\"carga\":" + (i < 2 ? 20 : 25) + ",\"unidad\":\"KG\"}")
                    .andExpect(status().isOk());
            completarFaltantes(session);
            write("PUT", "/api/v1/sesiones/" + session + "/cierre", "{\"estado\":\"COMPLETADO\"}")
                    .andExpect(status().isOk());
            jdbc.update("UPDATE sesiones_entrenamiento SET fecha_entrenamiento=CURRENT_DATE-? WHERE id_sesion=?",
                    (3 - i) * 7, session);
            if (i == 0) {
                write("POST", trends, "{}").andExpect(status().isOk())
                        .andExpect(jsonPath("$[?(@.metrica == 'RENDIMIENTO' && @.estado == 'DATOS_INSUFICIENTES')]").isNotEmpty());
                mvc.perform(get("/api/v1/notificaciones").header("Authorization", bearer))
                        .andExpect(jsonPath("$.total").value(0));
            }
        }
        for (int i = 0; i < 2; i++) {
            write("POST", trends, "{}").andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.metrica == 'RENDIMIENTO' && @.estado == 'PROGRESO')]").isNotEmpty());
            mvc.perform(get("/api/v1/notificaciones").header("Authorization", bearer))
                    .andExpect(jsonPath("$.contenido[?(@.tipo == 'PROGRESO')]",
                        org.hamcrest.Matchers.hasSize(1)));
        }
        bearer = bearer(createUser());
        mvc.perform(get(trends).header("Authorization", bearer)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/notificaciones").header("Authorization", bearer))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test void iconosPersistenPersonalizadoAutomaticoYAislamiento() throws Exception {
        long c=custom();
        mvc.perform(get("/api/v1/ejercicios/"+c).header("Authorization",bearer)).andExpect(jsonPath("$.icono").value("PECHO")).andExpect(jsonPath("$.iconoElegido").isEmpty());
        String body="{\"nombre\":\"Icono QA\",\"icono\":\"MANCUERNAS\",\"dificultad\":\"PRINCIPIANTE\",\"principales\":["+group+"],\"secundarios\":[],\"equipamientos\":["+equipment+"],\"multimedia\":[]}";
        write("PUT","/api/v1/ejercicios/"+c,body).andExpect(status().isOk()).andExpect(jsonPath("$.icono").value("MANCUERNAS"));
        mvc.perform(get("/api/v1/ejercicios/"+c).header("Authorization",bearer)).andExpect(jsonPath("$.iconoElegido").value("MANCUERNAS"));
        write("PUT","/api/v1/ejercicios/"+c,body.replace("MANCUERNAS","INVALIDO")).andExpect(status().isBadRequest());
        bearer=bearer(createUser());write("PUT","/api/v1/ejercicios/"+c,body).andExpect(status().isNotFound());
        assertEquals("BARRA",com.fittrack.backend.ejercicios.IconoEjercicio.resolver(null,List.of("CUSTOM"),List.of("BARRA")));
        assertEquals("GENERAL",com.fittrack.backend.ejercicios.IconoEjercicio.resolver(null,List.of(),List.of()));
        for(var icon:com.fittrack.backend.ejercicios.IconoEjercicio.values()) assertEquals(icon.name(),com.fittrack.backend.ejercicios.IconoEjercicio.resolver(icon.name(),List.of("PECHO"),List.of()));
    }
    @Test void diasCanonicosDespuesDeGuardarEnOrdenInverso() throws Exception {
        long r=routine(); var all=new ArrayList<>(Arrays.asList(EntrenamientoDto.Dia.values()));Collections.reverse(all);
        String body="{\"nombre\":\"Semana QA\",\"dias\":["+all.stream().map(d->"{\"dia\":\""+d+"\",\"idRutina\":"+r+",\"descanso\":false}").collect(java.util.stream.Collectors.joining(","))+"]}";
        write("PUT","/api/v1/plan-actual",body).andExpect(status().isOk()).andExpect(jsonPath("$.dias[0].dia").value("LUNES")).andExpect(jsonPath("$.dias[6].dia").value("DOMINGO"));
        String json=mvc.perform(get("/api/v1/plan-actual").header("Authorization",bearer)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var data=new tools.jackson.databind.ObjectMapper().readTree(json).get("dias");
        var actual=new ArrayList<String>();for(var day:data)actual.add(day.get("dia").asText());
        assertEquals(List.of("LUNES","MARTES","MIERCOLES","JUEVES","VIERNES","SABADO","DOMINGO"),actual);
        mvc.perform(get("/api/v1/rutinas").header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$[0].dias").value("LUNES, MARTES, MIERCOLES, JUEVES, VIERNES, SABADO, DOMINGO"));
    }
    @Test void resumenPendienteCompletarCerradoDropsExtraEHistorialPrivado() throws Exception {
        long s=start(),e=exercise(s);
        write("PUT",seriesPath(s,e,1),dropSet()).andExpect(status().isOk());
        write("POST","/api/v1/sesiones/"+s+"/ejercicios/"+e+"/series","{}").andExpect(status().isOk());
        write("PUT",seriesPath(s,e,4),"{\"repeticiones\":10,\"carga\":10,\"unidad\":\"KG\"}").andExpect(status().isOk());
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"PENDIENTE_COMPLETAR\"}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/sesiones/"+s+"/resumen").header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PENDIENTE_COMPLETAR")).andExpect(jsonPath("$.resumen.series").value(2)).andExpect(jsonPath("$.resumen.seriesFaltantes").value(2)).andExpect(jsonPath("$.resumen.seriesAdicionales").value(1)).andExpect(jsonPath("$.resumen.volumen").value(243)).andExpect(jsonPath("$.resumen.ejercicios").value(1)).andExpect(jsonPath("$.ejercicios[0].icono").value("PECHO"));
        write("PUT",seriesPath(s,e,2),"{\"duracion\":30,\"repeticiones\":1,\"carga\":0,\"unidad\":\"KG\"}").andExpect(status().isOk());
        completarFaltantes(s);
        write("PUT","/api/v1/sesiones/"+s+"/cierre","{\"estado\":\"COMPLETADO\"}").andExpect(status().isOk());
        mvc.perform(get("/api/v1/sesiones/"+s+"/resumen").header("Authorization",bearer)).andExpect(jsonPath("$.estado").value("COMPLETADO")).andExpect(jsonPath("$.resumen.series").value(4)).andExpect(jsonPath("$.ejercicios[0].registros[0].segmentos.length()").value(2));
        write("PUT",seriesPath(s,e,2),set()).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/progreso").header("Authorization",bearer)).andExpect(jsonPath("$.historial[0].id").value(s));
        bearer=bearer(createUser());mvc.perform(get("/api/v1/sesiones/"+s+"/resumen").header("Authorization",bearer)).andExpect(status().isNotFound());
    }
    long notification(long owner,String title) { return jdbc.queryForObject("INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje) VALUES (?,'SISTEMA',?,'Mensaje QA') RETURNING id_notificacion",Long.class,owner,title); }
    @Test void referenciaVideoPersistenteValidadaYPrivada() throws Exception {
        long c=custom();
        String body="{\"nombre\":\"Video QA\",\"dificultad\":\"PRINCIPIANTE\",\"principales\":["+group+"],\"secundarios\":[],\"equipamientos\":["+equipment+"],\"multimedia\":[{\"tipo\":\"VIDEO\",\"recursoUrl\":\"https://example.test/tecnica\",\"descripcion\":\"Técnica de remo\"}]}";
        write("PUT","/api/v1/ejercicios/"+c,body).andExpect(status().isOk()).andExpect(jsonPath("$.multimedia[0].tipo").value("VIDEO"));
        mvc.perform(get("/api/v1/ejercicios/"+c).header("Authorization",bearer)).andExpect(jsonPath("$.multimedia[0].recursoUrl").value("https://example.test/tecnica"));
        for(String invalid:List.of("javascript:alert(1)","http://example.test/tecnica","https://user:password@example.test/tecnica","data:text/html,test"))
            write("PUT","/api/v1/ejercicios/"+c,body.replace("https://example.test/tecnica",invalid)).andExpect(status().isBadRequest());
        bearer=bearer(createUser());mvc.perform(get("/api/v1/ejercicios/"+c).header("Authorization",bearer)).andExpect(status().isNotFound());
        write("PUT","/api/v1/ejercicios/"+c,body).andExpect(status().isNotFound());
    }
    @Test void migracionV16SoloAmpliaTipoYConservaRecursos() throws Exception {
        String upgrade=SCHEMA+"_upgrade",clean=SCHEMA+"_clean";
        try {
            flyway(upgrade).migrate();
            try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var st=c.createStatement()) {
                st.execute("INSERT INTO "+upgrade+".ejercicios_multimedia(id_ejercicio,tipo,recurso_url) SELECT min(id_ejercicio),'GIF','https://example.test/old.gif' FROM "+upgrade+".ejercicios");
            }
            var upgraded=Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(upgrade).defaultSchema(upgrade).target("16").load();
            assertEquals(1,upgraded.migrate().migrationsExecuted);upgraded.validate();
            try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var st=c.createStatement()) {
                st.execute("INSERT INTO "+upgrade+".ejercicios_multimedia(id_ejercicio,tipo,recurso_url) SELECT min(id_ejercicio),'VIDEO','https://example.test/new' FROM "+upgrade+".ejercicios");
                try(var rs=st.executeQuery("SELECT count(*) FROM "+upgrade+".ejercicios_multimedia WHERE tipo IN ('GIF','VIDEO')")) { rs.next();assertEquals(2,rs.getInt(1)); }
            }
            var fresh=Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(clean).defaultSchema(clean).target("16").load();
            assertEquals(16,fresh.migrate().migrationsExecuted);fresh.validate();
        } finally { dropTestSchema(upgrade);dropTestSchema(clean); }
    }
    @Test void notificacionesPropiasContadorLecturaIdempotenteYAislamiento() throws Exception {
        long own=notification(user,"Propia"),other=createUser(),foreign=notification(other,"Privada");notification(user,"Segunda");
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.contenido[0].titulo").value("Segunda"));
        mvc.perform(get("/api/v1/notificaciones/no-leidas").header("Authorization",bearer)).andExpect(jsonPath("$.noLeidas").value(2));
        for(int i=0;i<2;i++)mvc.perform(put("/api/v1/notificaciones/"+own+"/lectura").header("Authorization",bearer)).andExpect(status().isNoContent());
        mvc.perform(put("/api/v1/notificaciones/"+foreign+"/lectura").header("Authorization",bearer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/notificaciones/no-leidas").header("Authorization",bearer)).andExpect(jsonPath("$.noLeidas").value(1));
        mvc.perform(put("/api/v1/notificaciones/lectura").header("Authorization",bearer)).andExpect(status().isNoContent());
        assertFalse(jdbc.queryForObject("SELECT leida FROM notificaciones WHERE id_notificacion=?",Boolean.class,foreign));
        mvc.perform(get("/api/v1/notificaciones/no-leidas").header("Authorization",bearer)).andExpect(jsonPath("$.noLeidas").value(0));
        bearer=bearer(createUser());mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer)).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/v1/notificaciones")).andExpect(status().isUnauthorized());
    }
    @Test void paginacionNoExponeAjenoYRechazaLimites() throws Exception {
        for(int i=0;i<23;i++)notification(user,"Aviso "+i);
        mvc.perform(get("/api/v1/notificaciones?pagina=1&tamano=20").header("Authorization",bearer)).andExpect(jsonPath("$.contenido.length()").value(3)).andExpect(jsonPath("$.total").value(23));
        for(String q:List.of("pagina=-1","tamano=0","tamano=51","pagina=x"))mvc.perform(get("/api/v1/notificaciones?"+q).header("Authorization",bearer)).andExpect(status().isBadRequest());
    }
    @Test void contextoSoloParaAnalisisPropioVisible() throws Exception {
        long analysis=jdbc.queryForObject("INSERT INTO analisis_progreso(id_usuario,tipo_alcance,metrica,fecha_inicio_periodo,fecha_fin_periodo,clasificacion) VALUES (?,'GLOBAL','VOLUMEN',CURRENT_DATE,CURRENT_DATE,'PROGRESO') RETURNING id_analisis",Long.class,user);
        long feedback=jdbc.queryForObject("INSERT INTO retroalimentaciones(id_usuario,id_analisis,tipo,titulo,mensaje,generado_por) VALUES (?,?,'PROGRESO','QA','QA','REGLAS') RETURNING id_retroalimentacion",Long.class,user,analysis);
        long n=notification(user,"Contexto propio");jdbc.update("UPDATE notificaciones SET id_retroalimentacion=? WHERE id_notificacion=?",feedback,n);
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer)).andExpect(jsonPath("$.contenido[0].tipo").value("PROGRESO")).andExpect(jsonPath("$.contenido[0].contexto").value("/app/progreso"));
        jdbc.update("UPDATE retroalimentaciones SET visible=false WHERE id_retroalimentacion=?",feedback);
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer)).andExpect(jsonPath("$.contenido[0].contexto").isEmpty());
        jdbc.update("UPDATE retroalimentaciones SET visible=true,id_usuario=? WHERE id_retroalimentacion=?",createUser(),feedback);
        mvc.perform(get("/api/v1/notificaciones").header("Authorization",bearer)).andExpect(jsonPath("$.contenido[0].contexto").isEmpty()).andExpect(jsonPath("$.contenido[0].tipo").value("SISTEMA"));
    }
    @Test void imagenConDimensionesExcesivasExplicaRechazo() throws Exception {
        var output=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4001,4000,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",output);
        upload(custom(),"large.png","image/png",output.toByteArray()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("IMAGEN_DIMENSIONES"));
    }
    @Test void uploadErroresEspecificosNoDeshacenEjercicio() throws Exception {
        long c=custom();
        upload(c,"photo.png","image/png",new byte[]{1,2,3}).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("IMAGEN_FORMATO"));
        upload(c,"photo.png","image/png",new byte[5*1024*1024+1]).andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.codigo").value("IMAGEN_TAMANO"));
        // A regular file used as storage root reproduces an invalid FITTRACK_UPLOAD_DIR without changing global configuration.
        var blocked=UPLOAD.resolveSibling("blocked-"+SCHEMA);java.nio.file.Files.writeString(blocked,"QA");
        try {
            var service=new com.fittrack.backend.ejercicios.ImagenService(context.getBean(com.fittrack.backend.ejercicios.EjercicioRepository.class),jdbc,blocked.toString());
            byte[] bytes=png();
            var error=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->tx.execute(status->service.upload(user,c,new org.springframework.mock.web.MockMultipartFile("archivo","photo.png","image/png",bytes))));
            assertEquals(500,error.getStatusCode().value());
            assertTrue(error.getReason().contains("almacenamiento"));
        } finally { java.nio.file.Files.delete(blocked); }
        mvc.perform(get("/api/v1/ejercicios/"+c).header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.multimedia.length()").value(0));
        upload(c,"photo.png","image/png",png()).andExpect(status().isOk());
    }
    @Test void migracionV15LimpiaYUpgradeConservaDatos() throws Exception {
        assertEquals(15,jdbc.queryForObject("SELECT max(version::int) FROM flyway_schema_history WHERE version::int<=15",Integer.class));
        String clean=SCHEMA+"_clean",upgrade=SCHEMA+"_upgrade";
        try {
            assertEquals(15,flyway(clean).migrate().migrationsExecuted);flyway(clean).validate();
            Flyway.configure().dataSource(URL,USER,PASSWORD).schemas(upgrade).defaultSchema(upgrade).target("14").load().migrate();
            assertEquals(1,flyway(upgrade).migrate().migrationsExecuted);flyway(upgrade).validate();
            try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var st=c.createStatement();var rs=st.executeQuery("SELECT count(*),count(icono) FROM "+upgrade+".ejercicios")) { rs.next();assertEquals(48,rs.getInt(1));assertEquals(0,rs.getInt(2)); }
        } finally { dropTestSchema(clean);dropTestSchema(upgrade); }
    }

    @Test void evaluacionValidaPropiedadCatalogoYRetiradaAtomica() throws Exception {
        String ruta="/api/v1/perfil/web/evaluacion";
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).header("Authorization",bearer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.ejercicios").isEmpty()).andExpect(jsonPath("$.catalogo").isNotEmpty());
        long e=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        String declaracion="{\"idEjercicio\":"+e+",\"experiencia\":\"PUEDO\",\"evitar\":false,\"equipo\":null}";
        write("PUT",ruta,"{\"ejercicios\":["+declaracion+"]}").andExpect(status().isOk())
            .andExpect(jsonPath("$.ejercicios[0].procedencia").value("AUTODECLARADO_WEB"))
            .andExpect(jsonPath("$.ejercicios[0].declaradoEn").isNotEmpty());
        for(String invalido:List.of("{\"ejercicios\":null}","{\"ejercicios\":[null]}",
                "{\"ejercicios\":["+declaracion+","+declaracion+"]}",
                "{\"ejercicios\":["+declaracion.replace("PUEDO","CERTIFICADO")+"]}",
                "{\"ejercicios\":["+declaracion.replace("\"idEjercicio\":"+e,"\"idEjercicio\":999999")+"]}")) {
            write("PUT",ruta,invalido).andExpect(status().isBadRequest());
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM evaluacion_entrenamiento_web WHERE id_usuario=?",Integer.class,user));
        }
        String owner=bearer;
        bearer=bearer(createUser());
        mvc.perform(get(ruta).header("Authorization",bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios").isEmpty());
        write("PUT",ruta,"{\"ejercicios\":[]}").andExpect(status().isOk());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM evaluacion_entrenamiento_web WHERE id_usuario=?",Integer.class,user));
        bearer=owner;
        write("PUT",ruta,"{\"ejercicios\":[]}").andExpect(status().isOk()).andExpect(jsonPath("$.ejercicios").isEmpty());
    }

    @Test void evaluacionFiltraSoloEjercicioVinculadoYVariantesVerificadas() throws Exception {
        String ruta="/api/v1/perfil/web/evaluacion";
        long e=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT001'",Long.class);
        long alt=jdbc.queryForObject("SELECT id_ejercicio FROM ejercicios WHERE codigo='FT003'",Long.class);
        long barra=jdbc.queryForObject("SELECT id_equipamiento FROM equipamientos WHERE codigo='BARRA'",Long.class);
        List<Map<String,Object>> catalogo=List.of(Map.of("id",e),Map.of("id",alt));
        String base="{\"idEjercicio\":"+e+",\"experiencia\":%s,\"evitar\":%s,\"equipo\":%s}";
        String equipo="{\"idEquipamiento\":"+barra+",\"identificacion\":\"Barra A\",\"ajuste\":\"%s\"}";
        for(String fit:List.of("DESCONOCIDO","COMPATIBLE","INCOMPATIBLE")) {
            write("PUT",ruta,"{\"ejercicios\":["+base.formatted("null","false",equipo.formatted(fit))+"]}").andExpect(status().isOk());
            var candidatos=EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now()).candidatos();
            assertEquals("INCOMPATIBLE".equals(fit)?1:2,candidatos.size());
            assertTrue(candidatos.stream().anyMatch(c->c.get("id").equals(alt)));
        }
        // Wrong equipment for this exercise must not erase the previous declaration.
        long corporal=jdbc.queryForObject("SELECT id_equipamiento FROM equipamientos WHERE codigo='CORPORAL'",Long.class);
        write("PUT",ruta,"{\"ejercicios\":["+base.formatted("null","false",equipo.formatted("COMPATIBLE").replace("\"idEquipamiento\":"+barra,"\"idEquipamiento\":"+corporal))+"]}")
            .andExpect(status().isBadRequest());
        assertEquals(1,EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now()).candidatos().size());
        write("PUT",ruta,"{\"ejercicios\":["+base.formatted("\"PUEDO\"","false","null")+"]}").andExpect(status().isOk());
        assertEquals(1,EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now()).candidatos().getFirst().get("preferencia"));
        jdbc.update("UPDATE evaluacion_entrenamiento_web SET declarado_en=CURRENT_TIMESTAMP+interval '1 day',evitar=true WHERE id_usuario=?",user);
        var futura=EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now());
        assertEquals(1,futura.candidatos().size(),"Future declaration must not remove an explicit restriction");
        assertTrue(futura.traza().toString().contains("FECHA_FUTURA"));
        jdbc.update("UPDATE evaluacion_entrenamiento_web SET evitar=false WHERE id_usuario=?",user);
        assertFalse(EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now()).candidatos().getFirst().containsKey("preferencia"),
                "Future capability is not usable as a positive preference");

        write("PUT",ruta,"{\"ejercicios\":["+base.formatted("\"NO_PROBADO\"","false","null")+"]}").andExpect(status().isOk());
        assertFalse(EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now()).candidatos().getFirst().containsKey("preferencia"));
        write("PUT",ruta,"{\"ejercicios\":["+base.formatted("\"VARIANTE\"","false","null")+"]}").andExpect(status().isOk());
        var sinRelacion=EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now());
        assertEquals(1,sinRelacion.candidatos().size());assertTrue(sinRelacion.motivos().contains("VARIANTE_SIN_RELACION"));
        // Synthetic relation for software verification only, not a production catalog recommendation.
        try {
            jdbc.update("INSERT INTO ejercicios_variantes VALUES (?,?,'FIXTURE SINTETICA DE PRUEBA',CURRENT_TIMESTAMP)",e,alt);
            var relacionada=EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now());
            assertEquals(2,relacionada.candidatos().getFirst().get("preferencia"));
            assertTrue(relacionada.motivos().contains("VARIANTE_SOLICITADA"));
            String evitarAlt="{\"idEjercicio\":"+alt+",\"experiencia\":null,\"evitar\":true,\"equipo\":null}";
            write("PUT",ruta,"{\"ejercicios\":["+base.formatted("\"VARIANTE\"","false","null")+","+evitarAlt+"]}").andExpect(status().isOk());
            assertTrue(EvaluacionJornada.aplicar(jdbc,user,catalogo,ZonedDateTime.now()).candidatos().isEmpty());
        } finally { jdbc.update("DELETE FROM ejercicios_variantes WHERE id_origen=? AND id_variante=?",e,alt); }
        assertEquals(2,EvaluacionJornada.aplicar(jdbc,createUser(),catalogo,ZonedDateTime.now()).candidatos().size());
    }

    @Test @EnabledIfEnvironmentVariable(named="FITTRACK_JORNADA_QA",matches="true")
    void evaluacionCambiaRutinaRealYNoSeOmiteSiNoQuedanCandidatos() throws Exception {
        perfilIaCompleto(user);
        String ruta="/api/v1/perfil/web/evaluacion";
        long goal=jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'",Long.class);
        String generar="/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz";
        String entrada="{\"objetivo\":"+goal+",\"minutos\":90,\"nivel\":\"AVANZADO\"}";
        var mapper=new tools.jackson.databind.ObjectMapper();
        var base=mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        long excluded=base.path("dias").get(0).path("ejercicios").get(0).path("idEjercicio").asLong();
        String excluir="{\"idEjercicio\":"+excluded+",\"experiencia\":null,\"evitar\":true,\"equipo\":null}";
        write("PUT",ruta,"{\"ejercicios\":["+excluir+"]}").andExpect(status().isOk());
        var filtrada=mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertNotEquals(base.path("dias"),filtrada.path("dias"));
        for(var e:filtrada.path("dias").get(0).path("ejercicios"))assertNotEquals(excluded,e.path("idEjercicio").asLong());
        assertTrue(filtrada.path("motivos").toString().contains("EJERCICIOS_EVITADOS"));
        write("PUT",ruta,"{\"ejercicios\":[]}").andExpect(status().isOk());
        var restaurada=mapper.readTree(write("POST",generar,entrada).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(base.path("dias"),restaurada.path("dias"));
        var todas=jdbc.queryForList("SELECT id_ejercicio FROM ejercicios WHERE activo AND es_catalogo_sistema",Long.class).stream()
            .map(id->"{\"idEjercicio\":"+id+",\"experiencia\":null,\"evitar\":true,\"equipo\":null}").toList();
        write("PUT",ruta,"{\"ejercicios\":["+String.join(",",todas)+"]}").andExpect(status().isOk());
        write("POST",generar,entrada).andExpect(status().isUnprocessableEntity());
        write("PUT","/api/v1/perfil","{\"nombre\":\"QA\",\"fechaNacimiento\":\"1990-01-01\",\"nivelExperiencia\":\"AVANZADO\",\"estaturaCm\":165,\"pesoKg\":70,\"genero\":\"MUJER\",\"idsObjetivos\":["+goal+"]}")
            .andExpect(status().isOk());
        // Android still uses its explicit groups and does not consume optional web declarations.
        write("POST","/api/v1/rutinas/propuestas-ia/jornada","{\"objetivos\":["+goal+"],\"grupos\":["+group+"],\"minutos\":90}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.dias[0].ejercicios").isNotEmpty());
    }
}
