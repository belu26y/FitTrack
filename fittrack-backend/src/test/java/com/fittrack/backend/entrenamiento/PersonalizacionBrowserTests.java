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
    "server.port=${FITTRACK_BROWSER_API_PORT:18080}", "server.address=127.0.0.1",
    "fittrack.cors.allowed-origins=http://127.0.0.1:${FITTRACK_BROWSER_WEB_PORT:18081}"})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="FITTRACK_PERSONALIZACION_BROWSER_QA",matches="true")
class PersonalizacionBrowserTests {
    static final String SCHEMA="personal_browser_"+UUID.randomUUID().toString().replace("-","");
    static final Path IMAGES=Path.of(System.getProperty("java.io.tmpdir"),"fittrack-browser-images-"+SCHEMA).toAbsolutePath();
    static final String URL=System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER=System.getenv().getOrDefault("FITTRACK_TEST_DB_USER","fittrack_app");
    static final String PASSWORD=System.getenv("FITTRACK_DB_PASSWORD");
    static final String API="http://127.0.0.1:"+System.getenv().getOrDefault("FITTRACK_BROWSER_API_PORT","18080");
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
    @Autowired TendenciaController tendencias;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    static final String DEMO_PASSWORD="FICTITIOUS-DEMO-ONLY-2026!";
    long user() { return jdbc.queryForObject("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) SELECT id_rol,?,'TEST-NOT-A-CREDENTIAL',true FROM roles WHERE nombre='USUARIO' RETURNING id_usuario",Long.class,UUID.randomUUID()+"@example.test"); }
    Map<String,Object> identity(long id) {
        return tx.execute(s -> {
            var u=usuarios.findById(id).orElseThrow();
            return Map.of("accessToken",com.fittrack.backend.usuarios.SesionFixture.access(tokens,jdbc,u),"refreshToken","BROWSER-QA-ONLY","tipoToken","Bearer",
                "usuario",Map.of("idUsuario",id,"correo",u.getCorreo(),"rol","USUARIO"));
        });
    }
    @Test void preferenciasYGeneracionEnNavegadorReal() throws Exception {
        long id=user(),other=user(),configurado=user(),recuperacion=user();
        for(long persona : List.of(id,other,configurado)) {
            jdbc.update("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento,genero,estatura_cm,nivel_experiencia) VALUES (?,'QA Física','1995-06-15','MUJER',165,'INTERMEDIO')",persona);
            jdbc.update("INSERT INTO mediciones_corporales(id_usuario,peso_kg) VALUES (?,70)",persona);
        }
        jdbc.update("UPDATE usuarios SET contrasena_hash=? WHERE id_usuario=?",encoder.encode(DEMO_PASSWORD),id);
        historial(other);
        historial(configurado);
        // This fixture isolates the bodyweight reference for an advanced exercise.
        jdbc.update("UPDATE perfiles SET nivel_experiencia='AVANZADO' WHERE id_usuario=?",configurado);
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
        var runtime=new LinkedHashMap<String,Object>(Map.of("primary",identity(id),"other",identity(other),"configured",identity(configurado),"recovery",identity(recuperacion),"login",Map.of("correo",usuarios.findById(id).orElseThrow().getCorreo(),"contrasena",DEMO_PASSWORD)));
        Map<String,Long> avisos=Map.of();
        if ("true".equals(System.getenv("FITTRACK_ANDROID_ONLY")) && System.getenv("FITTRACK_ANDROID_FLUTTER_PROJECT")!=null) {
            jdbc.update("""
                INSERT INTO ajustes_ergonomicos_equipo (id_equipamiento,identificacion,estatura_min_cm,estatura_max_cm,fuente)
                SELECT id_equipamiento,'equipo qa android',170,190,'Ficha sintética de prueba'
                FROM equipamientos WHERE codigo='BARRA'
                """);
            jdbc.update("""
                INSERT INTO evaluacion_entrenamiento_web (id_usuario,id_ejercicio,id_equipamiento,identificacion,ajuste)
                SELECT ?,e.id_ejercicio,eq.id_equipamiento,'Equipo QA Android','DESCONOCIDO'
                FROM ejercicios e CROSS JOIN equipamientos eq WHERE e.codigo='FT001' AND eq.codigo='BARRA'
                """,id);
            jdbc.update("UPDATE perfiles SET disponibilidad_semanal=3 WHERE id_usuario=?",id);
            var domingo=hoy.with(java.time.temporal.TemporalAdjusters.previous(DayOfWeek.SUNDAY));
            for (var fecha: new TreeSet<>(List.of(hoy.minusDays(1),hoy.minusDays(2),domingo,hoy.withDayOfMonth(1).minusDays(1)))) {
                jdbc.update("""
                    INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,estado,nombre_rutina_snapshot,zona_entrenamiento)
                    VALUES (?,?,CAST(? AS date)+time '12:00',CAST(? AS date)+time '12:30','COMPLETADO','QA historial','America/La_Paz')
                    """,id,fecha,fecha,fecha);
            }
            // Exercise the same monthly persistence path during its first-week window.
            tx.executeWithoutResult(status -> tendencias.guardarResumenes(id,hoy.withDayOfMonth(1)));
            long persona=user();
            jdbc.update("UPDATE usuarios SET contrasena_hash=? WHERE id_usuario=?",encoder.encode(DEMO_PASSWORD),persona);
            jdbc.update("""
                INSERT INTO perfiles(id_usuario,nombre,apellidos,nombre_usuario,fecha_nacimiento,genero,estatura_cm,nivel_experiencia,disponibilidad_semanal)
                VALUES (?,'QA Avisos','Android','qa_avisos_android','1995-06-15','MUJER',165,'INTERMEDIO',3)
                """,persona);
            jdbc.update("INSERT INTO usuarios_objetivos(id_usuario,id_objetivo,fecha_inicio) SELECT ?,id_objetivo,CURRENT_DATE FROM objetivos WHERE nombre='AUMENTAR_FUERZA'",persona);
            avisos=datosAvisosAndroid(persona,hoy.minusDays(1));
            runtime.put("noticeEmail",usuarios.findById(persona).orElseThrow().getCorreo());
        }
        Files.writeString(output.resolve("runtime.json"),new tools.jackson.databind.ObjectMapper().writeValueAsString(runtime));
        var process=new ProcessBuilder("node","fittrack-frontend/scripts/personalizacion-browser.cjs").directory(root.toFile())
            .redirectErrorStream(true).redirectOutput(output.resolve("browser.log").toFile()).start();
        long segundos = System.getenv("FITTRACK_ANDROID_SERIAL") == null ? 180 : 360;
        try { assertTrue(process.waitFor(segundos,TimeUnit.SECONDS),"Browser/Android timeout");assertEquals(0,process.exitValue(),Files.readString(output.resolve("browser.log"))); }
        finally { if(process.isAlive())process.destroyForcibly();Files.deleteIfExists(output.resolve("runtime.json")); }
        if ("true".equals(System.getenv("FITTRACK_ANDROID_EXPERIENCE_QA"))) {
            long session = jdbc.queryForObject("""
                SELECT id_sesion FROM evaluaciones_experiencia_ia e JOIN sesiones_entrenamiento s USING(id_sesion)
                WHERE s.id_usuario=? AND s.estado='COMPLETADO' AND s.id_solicitud_ia IS NOT NULL
                  AND e.estrellas=4 AND e.autorizada_en IS NOT NULL AND e.revocada_en IS NULL
                """, Long.class, id);
            long admin=user();
            jdbc.update("UPDATE usuarios SET id_rol=(SELECT id_rol FROM roles WHERE nombre='ADMINISTRADOR') WHERE id_usuario=?",admin);
            var request=java.net.http.HttpRequest.newBuilder(java.net.URI.create(API+"/api/v1/admin/experiencias-ia"))
                .header("Authorization","Bearer "+identity(admin).get("accessToken")).GET().build();
            var response=java.net.http.HttpClient.newHttpClient().send(request,java.net.http.HttpResponse.BodyHandlers.ofString());
            assertEquals(200,response.statusCode());
            var rows=new tools.jackson.databind.ObjectMapper().readTree(response.body());
            assertTrue(java.util.stream.StreamSupport.stream(rows.spliterator(),false)
                .anyMatch(row -> row.path("id_sesion").asLong()==session && row.path("estrellas").asInt()==4
                    && !row.has("id_usuario")));
            return;
        }
        if (!avisos.isEmpty()) {
            assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM sesiones_entrenamiento WHERE id_usuario=?",Integer.class,avisos.get("persona")));
            assertEquals("PENDIENTE_COMPLETAR",jdbc.queryForObject("SELECT estado FROM sesiones_entrenamiento WHERE id_sesion=?",String.class,avisos.get("pendiente")));
            assertEquals(13,jdbc.queryForObject("SELECT repeticiones FROM series_entrenamiento WHERE id_sesion_ejercicio=?",Integer.class,avisos.get("serie")));
        }
    }

    private Map<String,Long> datosAvisosAndroid(long persona,java.time.LocalDate ayer) {
        long rutina=jdbc.queryForObject("INSERT INTO rutinas(id_usuario,nombre) VALUES (?,'QA plan de ayer') RETURNING id_rutina",Long.class,persona);
        jdbc.update("INSERT INTO rutina_ejercicios(id_rutina,id_ejercicio,orden_ejercicio,series_programadas) SELECT ?,id_ejercicio,1,2 FROM ejercicios WHERE codigo='FT010'",rutina);
        long plan=jdbc.queryForObject("INSERT INTO planes_entrenamiento(id_usuario,nombre,fecha_inicio) VALUES (?,'QA plan de ayer',?) RETURNING id_plan",Long.class,persona,ayer);
        jdbc.update("INSERT INTO plan_dias(id_plan,dia_semana,id_rutina) VALUES (?,?,?)",plan,EntrenamientoDto.Dia.values()[ayer.getDayOfWeek().getValue()-1].name(),rutina);
        var ids=new HashMap<String,Long>();
        ids.put("persona",persona);
        for (String estado:List.of("COMPLETADO","PENDIENTE_COMPLETAR")) {
            boolean pendiente=estado.equals("PENDIENTE_COMPLETAR");
            long sesion=jdbc.queryForObject("""
                INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,estado,nombre_rutina_snapshot,zona_entrenamiento)
                VALUES (?,?,CURRENT_TIMESTAMP-interval '25 hours',CURRENT_TIMESTAMP-interval '24 hours',?,'QA aviso de ayer','America/La_Paz') RETURNING id_sesion
                """,Long.class,persona,ayer,estado);
            long ejercicio=jdbc.queryForObject("""
                INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas)
                SELECT ?,id_ejercicio,1,nombre,2 FROM ejercicios WHERE codigo=? RETURNING id_sesion_ejercicio
                """,Long.class,sesion,pendiente?"FT020":"FT045");
            jdbc.update("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones) VALUES (?,1,?)",ejercicio,pendiente?13:9);
            if (pendiente) { ids.put("pendiente",sesion); ids.put("serie",ejercicio); }
        }
        return ids;
    }
    @Test void cuatroEjemplosRealesConDosificacionYAislamiento() throws Exception {
        var mapper=new tools.jackson.databind.ObjectMapper();
        long objetivo=jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'",Long.class);
        var ejemplos=new LinkedHashMap<String,Object>();
        var resultados=new ArrayList<tools.jackson.databind.JsonNode>();
        for(String caso:List.of("nuevo","historial","equipo_limitado","capacidad_no_probada")) {
            long id=persona(caso);
            var entrada=Map.of("objetivo",objetivo,"minutos",45,"nivel","INTERMEDIO");
            var cliente=org.springframework.web.client.RestClient.create(API);
            var resultado=mapper.readTree(cliente.post().uri("/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz")
                .header("Authorization","Bearer "+identity(id).get("accessToken"))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(entrada).retrieve().body(String.class));
            assertEquals("dosificacion-v2",resultado.path("versionDosificacion").asString());
            assertEquals("LIMITE_MAXIMO",resultado.path("presupuestoTiempo").path("criterio").asString());
            assertEquals(45,resultado.path("presupuestoTiempo").path("disponibles").asInt());
            assertTrue(resultado.path("presupuestoTiempo").path("candidatosCompatibles").asInt()>=resultado.path("cantidadGenerada").asInt());
            assertTrue(resultado.path("minutosEstimados").asInt()<=45);assertFalse(resultado.path("dosificacion").isEmpty());
            var almacenada=mapper.readTree(jdbc.queryForObject("SELECT datos_entrada::text FROM solicitudes_rutina_ia WHERE id_usuario=? AND id_solicitud=?",String.class,id,resultado.path("id").asLong()));
            assertEquals(resultado.path("dosificacion"),almacenada.path("dosificacion"));
            if(!caso.equals("historial"))for(var d:resultado.path("dosificacion"))assertTrue(d.path("historial").path("registros").isEmpty(),"No history from another account");
            if(caso.equals("capacidad_no_probada"))for(var d:resultado.path("dosificacion"))assertEquals(1,d.path("series").asInt());
            if(caso.equals("historial"))assertTrue(resultado.path("dosificacion").toString().contains("CONSISTENTE"));
            if(caso.equals("equipo_limitado")) for(var e:resultado.path("dias").get(0).path("ejercicios"))
                assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento) WHERE q.id_ejercicio=? AND eq.codigo<>'CORPORAL'",Integer.class,e.path("idEjercicio").asLong()));
            var anterior=mapper.readTree(jdbc.queryForObject("SELECT resultado_generado->'ml' AS ml FROM solicitudes_rutina_ia WHERE id_solicitud=?",String.class,resultado.path("id").asLong()));
            ejemplos.put(caso,Map.of("entradas",entrada,"antesDosificacion",anterior,"despues",resultado,"contextoRecuperado",almacenada));resultados.add(resultado);
        }
        assertNotEquals(resultados.get(0).path("dias"),resultados.get(1).path("dias"));
        assertNotEquals(resultados.get(0).path("dias"),resultados.get(2).path("dias"));
        assertNotEquals(resultados.get(0).path("dias"),resultados.get(3).path("dias"));
        Path salida=Path.of("target/dosificacion-ejemplos.json");Files.writeString(salida,mapper.writerWithDefaultPrettyPrinter().writeValueAsString(ejemplos));
    }
    @Test void comparacionesDeUnaDimension() throws Exception {
        var matrix=new LinkedHashMap<String,Object>();
        for(String dimension:List.of("A_historial","B_declaracion","C_equipo","D_gradual","E_exposicion","F_carga","G_peso","H_edad","I_estatura","J_genero")) {
            long base=persona("historial"), variante=persona(dimension.equals("A_historial")?"nuevo":"historial");
            if(dimension.equals("G_peso"))for(long id:List.of(base,variante))jdbc.update("INSERT INTO preferencias_entrenamiento_web VALUES (?,false,true,ARRAY[]::bigint[])",id);
            switch(dimension) {
                case "B_declaracion" -> jdbc.update("UPDATE evaluacion_entrenamiento_web SET experiencia='NO_PROBADO' WHERE id_usuario=?",variante);
                case "C_equipo" -> jdbc.update("INSERT INTO preferencias_entrenamiento_web VALUES (?,false,true,ARRAY[]::bigint[])",variante);
                case "D_gradual" -> jdbc.update("INSERT INTO preferencias_entrenamiento_web VALUES (?,true,false,ARRAY[]::bigint[])",variante);
                case "E_exposicion" -> {
                    long sesion=jdbc.queryForObject("INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,estado,nombre_rutina_snapshot) VALUES (?,CURRENT_DATE,CURRENT_TIMESTAMP-interval '2 hours',CURRENT_TIMESTAMP-interval '1 hour','COMPLETADO','Exposicion aislada con descensos') RETURNING id_sesion",Long.class,variante);
                    long ejercicio=jdbc.queryForObject("INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas) SELECT ?,id_ejercicio,1,nombre,6 FROM ejercicios WHERE codigo='FT001' RETURNING id_sesion_ejercicio",Long.class,sesion);
                    jdbc.update("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones) SELECT ?,n,10 FROM generate_series(1,6) n",ejercicio);
                    // Drops remain exposure evidence but are excluded from the straight-set comparison query.
                    jdbc.update("INSERT INTO serie_segmentos(id_serie,orden,repeticiones) SELECT id_serie,2,5 FROM series_entrenamiento WHERE id_sesion_ejercicio=?",ejercicio);
                }
                case "F_carga" -> jdbc.update("UPDATE series_entrenamiento st SET carga=20,carga_kg_normalizada=20 FROM sesion_ejercicios e JOIN sesiones_entrenamiento se USING(id_sesion) WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio AND se.id_usuario=? AND st.carga>0",variante);
                case "G_peso" -> jdbc.update("UPDATE mediciones_corporales SET peso_kg=80 WHERE id_usuario=?",variante);
                case "H_edad" -> jdbc.update("UPDATE perfiles SET fecha_nacimiento='1960-06-15' WHERE id_usuario=?",variante);
                case "I_estatura" -> { for(long id:List.of(base,variante))jdbc.update("UPDATE perfiles SET estatura_cm=? WHERE id_usuario=?",id==base?155:190,id); }
                case "J_genero" -> jdbc.update("UPDATE perfiles SET genero='HOMBRE' WHERE id_usuario=?",variante);
                default -> { }
            }
            var antes=generarPersona(base);var despues=generarPersona(variante);
            boolean cambio=!decision(antes).equals(decision(despues));
            assertEquals(!Set.of("H_edad","I_estatura","J_genero").contains(dimension),cambio,dimension);
            if(dimension.equals("E_exposicion"))assertTrue(despues.path("motivos").toString().contains("TRABAJO_RECIENTE"));
            if(dimension.equals("G_peso"))assertTrue(despues.path("dosificacion").toString().contains("PESO_ACTUAL_DISTINTO"));
            matrix.put(dimension,Map.of("base",antes,"variante",despues,"cambio",cambio,
                "trazaBase",traza(antes),"trazaVariante",traza(despues)));
        }
        Files.writeString(Path.of("target/dosificacion-comparaciones-individuales.json"),new tools.jackson.databind.ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(matrix));
    }
    String decision(tools.jackson.databind.JsonNode r) {
        return r.path("dias").toString()+"|"+r.path("minutosEstimados")+"|"+r.path("cargasOrientativas").properties().stream()
            .map(e->e.getKey()+":"+e.getValue().path("kg")+":"+e.getValue().path("convencion")).sorted().toList();
    }
    Object traza(tools.jackson.databind.JsonNode r) throws Exception {
        return new tools.jackson.databind.ObjectMapper().readTree(jdbc.queryForObject("SELECT datos_entrada::text FROM solicitudes_rutina_ia WHERE id_solicitud=?",String.class,r.path("id").asLong()));
    }
    @Test void compararRirSinProgresionesYConTrazaPropia() throws Exception {
        var ejemplos=new LinkedHashMap<String,Object>();String decisionBase=null;
        for(String caso:List.of("sin_rir","rir_cero","rir_cuatro","respuesta_unica")) {
            long id=persona("historial");
            if(!caso.equals("sin_rir"))jdbc.update("UPDATE series_entrenamiento st SET rir=? FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion) WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio AND s.id_usuario=?"+(caso.equals("respuesta_unica")?" AND st.id_serie=(SELECT min(st2.id_serie) FROM series_entrenamiento st2 JOIN sesion_ejercicios e2 USING(id_sesion_ejercicio) JOIN sesiones_entrenamiento s2 USING(id_sesion) WHERE s2.id_usuario=?)":""),caso.equals("rir_cuatro")?new Object[]{4,id}:caso.equals("respuesta_unica")?new Object[]{0,id,id}:new Object[]{0,id});
            var r=generarPersona(id);
            if(decisionBase==null)decisionBase=decision(r);else assertEquals(decisionBase,decision(r),"RIR does not change dosage or kg");
            var dosis=r.path("dosificacion");
            for(var d:dosis) {
                var rir=d.path("rir");
                if(caso.equals("sin_rir"))assertEquals("SIN_RIR",rir.path("estado").asString());
                if(caso.equals("rir_cero") || caso.equals("rir_cuatro")){assertEquals("REFERENCIA_REPETIDA",rir.path("estado").asString());assertEquals(caso.equals("rir_cero")?0:4,rir.path("minimo").asInt());}
                for(var serie:rir.path("series"))assertEquals(id,jdbc.queryForObject("SELECT s.id_usuario FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio) JOIN sesiones_entrenamiento s USING(id_sesion) WHERE st.id_serie=?",Long.class,serie.asLong()));
            }
            if(caso.equals("respuesta_unica"))assertTrue(dosis.toString().contains("INSUFICIENTE"));
            var traza=new tools.jackson.databind.ObjectMapper().valueToTree(traza(r));assertEquals(dosis,traza.path("dosificacion"));
            ejemplos.put(caso,Map.of("respuesta",r,"traza",traza));
        }
        Files.writeString(Path.of("target/rir-comparaciones.json"),new tools.jackson.databind.ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(ejemplos));
    }
    @Test @EnabledIfEnvironmentVariable(named="FITTRACK_PREPARAR_DEMO",matches="true")
    void prepararDemostracionLocal() throws Exception {
        Path config=Path.of("target/demo-generador/entorno.json");
        assertFalse(Files.exists(config),"No sobrescribir una demostracion existente");
        var cuentas=new LinkedHashMap<String,Object>();
        for(String caso:List.of("nuevo","historial","equipo_limitado","capacidad_no_probada")) {
            long id=persona(caso);String correo="demo."+caso+"@example.test";
            jdbc.update("UPDATE usuarios SET correo=?,contrasena_hash=? WHERE id_usuario=?",correo,encoder.encode(DEMO_PASSWORD),id);
            jdbc.update("UPDATE perfiles SET apellidos='Local',nombre_usuario=?,estatura_cm=165 WHERE id_usuario=?","demo_"+id,id);
            jdbc.update("INSERT INTO usuarios_objetivos(id_usuario,id_objetivo,fecha_inicio) SELECT ?,id_objetivo,CURRENT_DATE FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'",id);
            cuentas.put(caso,Map.of("correo",correo,"contrasena",DEMO_PASSWORD));
        }
        Files.createDirectories(config.getParent());
        Files.writeString(config,new tools.jackson.databind.ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(
            Map.of("schema",SCHEMA,"dbUrl",URL,"dbUser",USER,"cuentas",cuentas,"soloPruebas",true)));
    }
    long persona(String caso) {
        long id=user();
            jdbc.update("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento,genero,estatura_cm,nivel_experiencia,disponibilidad_semanal) VALUES (?,'Persona ficticia QA','1995-06-15','MUJER',165,'INTERMEDIO',3)",id);
            jdbc.update("INSERT INTO mediciones_corporales(id_usuario,peso_kg,fecha_medicion) VALUES (?,70,CURRENT_TIMESTAMP)",id);
            jdbc.update("INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,experiencia) SELECT ?,id_ejercicio,? FROM ejercicios WHERE activo AND es_catalogo_sistema",id,caso.equals("capacidad_no_probada")?"NO_PROBADO":"PUEDO");
            if(caso.equals("historial")) for(int dias:List.of(8,10,12)) {
                long sesion=jdbc.queryForObject("INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,estado,nombre_rutina_snapshot) VALUES (?,CURRENT_DATE-?,CURRENT_TIMESTAMP-make_interval(days=>?)-interval '30 minutes',CURRENT_TIMESTAMP-make_interval(days=>?),'COMPLETADO','Sintetico dosificacion') RETURNING id_sesion",Long.class,id,dias,dias,dias);
                jdbc.update("INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas) SELECT ?,id_ejercicio,row_number() OVER(ORDER BY id_ejercicio),nombre,3 FROM ejercicios WHERE activo AND es_catalogo_sistema",sesion);
                jdbc.update("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones,carga,unidad_carga,carga_kg_normalizada) SELECT e.id_sesion_ejercicio,n,10,CASE WHEN EXISTS(SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento) WHERE q.id_ejercicio=e.id_ejercicio_realizado AND eq.codigo='CORPORAL') THEN NULL ELSE 25 END,CASE WHEN EXISTS(SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento) WHERE q.id_ejercicio=e.id_ejercicio_realizado AND eq.codigo='CORPORAL') THEN NULL ELSE 'KG' END,CASE WHEN EXISTS(SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento) WHERE q.id_ejercicio=e.id_ejercicio_realizado AND eq.codigo='CORPORAL') THEN NULL ELSE 25 END FROM sesion_ejercicios e CROSS JOIN generate_series(1,3) n WHERE e.id_sesion=?",sesion);
                jdbc.update("INSERT INTO configuraciones_carga_serie(id_serie,id_equipamiento,identificacion,configuracion,convencion,asistencia_kg,peso_corporal_kg) SELECT st.id_serie,q.id_equipamiento,'QA','Configuracion QA',CASE WHEN eq.codigo='CORPORAL' THEN 'CORPORAL' ELSE 'TOTAL' END,CASE WHEN eq.codigo='CORPORAL' THEN 0 END,CASE WHEN eq.codigo='CORPORAL' THEN 70 END FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio) JOIN LATERAL(SELECT ee.id_equipamiento FROM ejercicios_equipamientos ee JOIN equipamientos eq USING(id_equipamiento) WHERE ee.id_ejercicio=e.id_ejercicio_realizado ORDER BY (eq.codigo='CORPORAL') DESC,ee.id_equipamiento LIMIT 1) q ON true JOIN equipamientos eq USING(id_equipamiento) WHERE e.id_sesion=?",sesion);
            }
            if(caso.equals("equipo_limitado"))jdbc.update("INSERT INTO preferencias_entrenamiento_web VALUES (?,false,true,ARRAY[]::bigint[])",id);
        return id;
    }
    tools.jackson.databind.JsonNode generarPersona(long id) throws Exception {
        long objetivo=jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'",Long.class);
        var cliente=org.springframework.web.client.RestClient.create(API);
        return new tools.jackson.databind.ObjectMapper().readTree(cliente.post().uri("/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz")
            .header("Authorization","Bearer "+identity(id).get("accessToken")).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
            .body(Map.of("objetivo",objetivo,"minutos",45,"nivel","INTERMEDIO")).retrieve().body(String.class));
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
        if("true".equals(System.getenv("FITTRACK_PREPARAR_DEMO"))) {
            Path config=Path.of("target/demo-generador/entorno.json");
            if(Files.exists(config) && Files.readString(config).contains(SCHEMA))return;
        }
        try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()) { s.execute("DROP SCHEMA IF EXISTS "+SCHEMA+" CASCADE"); }
        if(!IMAGES.startsWith(Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath()) || !IMAGES.getFileName().toString().equals("fittrack-browser-images-"+SCHEMA)) throw new IllegalArgumentException("Unsafe test image path");
        if(Files.exists(IMAGES)) {
            List<Path> paths;try(var stream=Files.walk(IMAGES)) { paths=stream.sorted(Comparator.reverseOrder()).toList(); }
            for(var path:paths)Files.deleteIfExists(path);
        }
    }
}
