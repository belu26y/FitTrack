package com.fittrack.backend.entrenamiento;

import java.nio.file.*;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import com.fittrack.backend.usuarios.*;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real Spring HTTP + local FastAPI + disposable PostgreSQL. No public account or remote DB is used. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "server.address=127.0.0.1", "fittrack.ml.base-url=http://127.0.0.1:58001",
    "fittrack.auth.google-client-ids=", "spring.mail.host=127.0.0.1", "spring.mail.port=65000",
    "fittrack.mail.brevo-api-key=", "fittrack.mail.resend-api-key="})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="FITTRACK_PERSONALIZACION_CONTROLADA",matches="true")
class DemostracionIndividualTests {
    static final String URL="jdbc:postgresql://127.0.0.1:55438/postgres";
    static final String USER="fittrack_test", PASSWORD="TEST-ONLY-DISPOSABLE";
    static final String SCHEMA="demo_controlada_"+UUID.randomUUID().toString().replace("-","");
    static final String MODEL="dd4d4172365e744c7cf5871a6abc976e0946467cc7c76a8666ad9e7aa7e4926f";
    static final Path OUT=Path.of("target","demostracion-controlada");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        if(!URL.equals(System.getenv("FITTRACK_TEST_DB_URL")))throw new IllegalStateException("Only the disposable loopback DB is allowed");
        r.add("spring.datasource.url",()->URL);r.add("spring.datasource.username",()->USER);r.add("spring.datasource.password",()->PASSWORD);
        r.add("spring.datasource.hikari.schema",()->SCHEMA);r.add("spring.flyway.default-schema",()->SCHEMA);
        r.add("spring.flyway.schemas",()->SCHEMA);r.add("spring.jpa.properties.hibernate.default_schema",()->SCHEMA);
        r.add("fittrack.upload.directory",()->OUT.resolve("uploads").toAbsolutePath().toString());
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate tx;
    @LocalServerPort int port;
    final ObjectMapper json=new ObjectMapper();
    final Map<String,Object> cases=new LinkedHashMap<>();
    PersonalizacionBrowserTests fixture;
    @BeforeEach void fixture() {
        fixture=new PersonalizacionBrowserTests();fixture.jdbc=jdbc;fixture.usuarios=usuarios;fixture.tokens=tokens;fixture.tx=tx;
    }
    long persona(boolean history) {
        long id=fixture.persona(history?"historial":"nuevo");
        jdbc.update("DELETE FROM evaluacion_entrenamiento_web WHERE id_usuario=?",id);
        return id;
    }
    String bearer(long id) {return tx.execute(s->"Bearer "+com.fittrack.backend.usuarios.SesionFixture.access(tokens,jdbc,usuarios.findById(id).orElseThrow()));}
    RestClient client(){return RestClient.create("http://127.0.0.1:"+port);}
    JsonNode generate(long id) {
        long goal=jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'",Long.class);
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM planes_entrenamiento WHERE id_usuario=?",Integer.class,id),"No planning confound");
        var r=json.readTree(client().post().uri("/api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz")
            .header("Authorization",bearer(id)).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
            .body(Map.of("objetivo",goal,"minutos",45,"nivel","INTERMEDIO")).retrieve().body(String.class));
        assertEquals(MODEL,r.path("version").asString());assertTrue(r.path("modeloAplicado").asBoolean());
        assertEquals("dosificacion-v2",r.path("versionDosificacion").asString());assertTrue(r.path("minutosEstimados").asInt()<=45);
        assertFalse(r.path("dosificacion").isEmpty());
        var stored=trace(id,r);
        assertEquals("contexto-fisico-v1",r.path("evaluacionFisica").path("version").asString());
        assertEquals("ANTES_SELECCION_Y_DOSIFICACION",r.path("evaluacionFisica").path("fase").asString());
        assertFalse(stored.path("evaluacionFisica").path("atributos").path("edad").has("valor"));
        assertEquals(r.path("dosificacion"),stored.path("dosificacion"));
        var ml=mlResult(id,r);
        assertEquals("evaluacion-v1",ml.path("reglasPreferencias").asString());
        var ranking=ml.path("trazaRanking");assertFalse(ranking.isEmpty());
        int position=0;
        for(var e:r.path("dias").get(0).path("ejercicios")){
            assertEquals(ranking.get(position++).path("idEjercicio").asLong(),e.path("idEjercicio").asLong(),"Spring preserves RF hybrid order");
            assertTrue(e.path("series").asInt()>0);assertTrue(e.path("repsMin").asInt()<=e.path("repsMax").asInt());assertTrue(e.path("descanso").asInt()>0);
        }
        for(var d:r.path("dosificacion"))for(var x:d.path("historial").path("registros"))assertOwner(id,x.asLong());
        for(var d:r.path("dosificacion"))for(var x:d.path("rir").path("series"))assertOwner(id,x.asLong());
        return r;
    }
    void assertOwner(long id,long series){assertEquals(id,jdbc.queryForObject("SELECT s.id_usuario FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio) JOIN sesiones_entrenamiento s USING(id_sesion) WHERE st.id_serie=?",Long.class,series));}
    JsonNode trace(long id,JsonNode r){return json.readTree(jdbc.queryForObject("SELECT datos_entrada::text FROM solicitudes_rutina_ia WHERE id_usuario=? AND id_solicitud=?",String.class,id,r.path("id").asLong()));}
    JsonNode mlResult(long id,JsonNode r){return json.readTree(jdbc.queryForObject("SELECT resultado_generado->'ml' FROM solicitudes_rutina_ia WHERE id_usuario=? AND id_solicitud=?",String.class,id,r.path("id").asLong()));}
    String decision(JsonNode r){return fixture.decision(r);}
    void record(String name,long id,JsonNode response,String comparedWith,String variable) {
        var ml=mlResult(id,response);
        var selected=new LinkedHashMap<String,Object>();
        for(var exercise:response.path("dias").get(0).path("ejercicios")) {
            long exerciseId=exercise.path("idEjercicio").asLong();
            selected.put(Long.toString(exerciseId),Map.of(
                "musculos",jdbc.queryForList("SELECT g.codigo,m.tipo_participacion FROM ejercicios_musculos m JOIN grupos_musculares g USING(id_grupo_muscular) WHERE m.id_ejercicio=? ORDER BY g.codigo,m.tipo_participacion",exerciseId),
                "equipamiento",jdbc.queryForList("SELECT eq.codigo FROM ejercicios_equipamientos ee JOIN equipamientos eq USING(id_equipamiento) WHERE ee.id_ejercicio=? ORDER BY eq.codigo",exerciseId)));
        }
        var control=Map.of("perfil",jdbc.queryForMap("SELECT fecha_nacimiento,genero,estatura_cm,nivel_experiencia,disponibilidad_semanal FROM perfiles WHERE id_usuario=?",id),
            "pesoFechado",jdbc.queryForList("SELECT peso_kg,fecha_medicion::date FROM mediciones_corporales WHERE id_usuario=? ORDER BY fecha_medicion",id),
            "declaraciones",jdbc.queryForList("SELECT id_ejercicio,experiencia,evitar FROM evaluacion_entrenamiento_web WHERE id_usuario=? ORDER BY id_ejercicio",id),
            "preferencias",jdbc.queryForList("SELECT inicio_gradual,limitar_equipo,equipos::text AS equipos FROM preferencias_entrenamiento_web WHERE id_usuario=?",id));
        cases.put(name,Map.of("usuarioSintetico",id,"compararCon",comparedWith,"unicaVariable",variable,
            "respuesta",response,"traza",trace(id,response),"rankingFastApi",ml,"sinPlan",true,"catalogoSeleccionado",selected,"control",control));
    }
    void declaration(long id,long exercise,String experience,boolean avoid) {
        jdbc.update("INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,experiencia,evitar) VALUES (?,?,?,?)",id,exercise,experience,avoid);
    }
    void bodyOnly(long id){jdbc.update("INSERT INTO preferencias_entrenamiento_web VALUES (?,false,true,ARRAY[]::bigint[])",id);}
    void updateSeries(long id,String assignments,Object value){jdbc.update("UPDATE series_entrenamiento st SET "+assignments+" FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion) WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio AND s.id_usuario=?",value,id);}

    record PersonaQa(String nombre,int edad,int peso,int talla,String genero) {}
    static final List<PersonaQa> CUATRO_PERFILES=List.of(new PersonaQa("Juan",18,75,162,"HOMBRE"),
        new PersonaQa("Karen",24,60,154,"MUJER"),new PersonaQa("Lucía",49,60,154,"MUJER"),
        new PersonaQa("Roberto",51,75,162,"HOMBRE"));

    @Test void alturaConAjusteDocumentadoYLimiteEstricto() throws Exception {
        long id=persona(false);
        aplicarPerfil(id,CUATRO_PERFILES.get(1));
        jdbc.update("UPDATE perfiles SET nivel_experiencia='PRINCIPIANTE' WHERE id_usuario=?",id);
        var ficha=jdbc.queryForMap("""
            INSERT INTO ajustes_ergonomicos_equipo
                (id_equipamiento,identificacion,estatura_min_cm,estatura_max_cm,fuente,id_ejercicio,
                 estatura_ajustada_min_cm,estatura_ajustada_max_cm,ajuste_estatura_es,ajuste_estatura_en)
            SELECT id_equipamiento,'ficha sintética qa',157.48,193.04,'Documento sintético QA',id_ejercicio,
                152,193.04,'Ajusta el asiento.','Adjust the seat.'
            FROM ajustes_ergonomicos_equipo WHERE identificacion='force usa compact leg press & hack squat 2026'
            RETURNING id_ejercicio,id_equipamiento
            """);
        long ejercicio=((Number)ficha.get("id_ejercicio")).longValue();
        jdbc.update("""
            INSERT INTO evaluacion_entrenamiento_web (id_usuario,id_ejercicio,id_equipamiento,identificacion,ajuste)
            VALUES (?,?,?,'ficha sintética qa','DESCONOCIDO')
            """,id,ejercicio,ficha.get("id_equipamiento"));
        var ajuste=generate(id);
        assertEquals("Ajusta el asiento.",ajuste.at("/ajustesEstatura/"+ejercicio+"/es").asText());
        aplicarPerfil(id,CUATRO_PERFILES.getFirst());
        assertTrue(generate(id).path("ajustesEstatura").isEmpty());
        aplicarPerfil(id,CUATRO_PERFILES.get(1));
        jdbc.update("UPDATE ajustes_ergonomicos_equipo SET estatura_segura_min_cm=156 WHERE identificacion='ficha sintética qa'");
        var limite=generate(id);
        assertTrue(limite.path("ajustesEstatura").isEmpty());
        assertTrue(limite.path("motivos").toString().contains("ESTATURA_SUPERA_LIMITE_EQUIPO"));
        assertTrue(limite.at("/dias/0/ejercicios").toString().contains("Prensa horizontal"));
        for(var e:limite.at("/dias/0/ejercicios")) assertNotEquals(ejercicio,e.path("idEjercicio").asLong());
        var rutina=limite.at("/dias/0").deepCopy();
        ((tools.jackson.databind.node.ObjectNode)rutina.path("ejercicios").get(0)).put("idEjercicio",ejercicio);
        var error=assertThrows(org.springframework.web.client.HttpClientErrorException.class, () ->
            client().post().uri("/api/v1/rutinas/propuestas-ia/{id}/guardar",limite.path("id").asLong())
                .header("Authorization",bearer(id)).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(rutina.toString()).retrieve().toBodilessEntity());
        assertEquals(422,error.getStatusCode().value());
        assertNull(jdbc.queryForObject("SELECT decision_usuario FROM solicitudes_rutina_ia WHERE id_solicitud=?",
                String.class,limite.path("id").asLong()));
    }

    @Test void estaturaUsaSoloElRangoDelEquipoIdentificado() throws Exception {
        long control=persona(false);
        jdbc.update("UPDATE perfiles SET nivel_experiencia='PRINCIPIANTE' WHERE id_usuario=?",control);
        var base=generate(control);
        var ficha=jdbc.queryForMap("SELECT id_ejercicio,id_equipamiento FROM ajustes_ergonomicos_equipo WHERE identificacion='force usa compact leg press & hack squat 2026'");
        long ejercicio=((Number)ficha.get("id_ejercicio")).longValue();
        long equipo=((Number)ficha.get("id_equipamiento")).longValue();
        assertTrue(base.at("/dias/0/ejercicios").toString().contains("Prensa inclinada de piernas"));
        for(var perfil:CUATRO_PERFILES) {
            long id=persona(false);
            aplicarPerfil(id,perfil);
            jdbc.update("UPDATE perfiles SET nivel_experiencia='PRINCIPIANTE' WHERE id_usuario=?",id);
            jdbc.update("""
                INSERT INTO evaluacion_entrenamiento_web (id_usuario,id_ejercicio,id_equipamiento,identificacion,ajuste)
                VALUES (?,?,?,'Force USA Compact Leg Press & Hack Squat 2026','DESCONOCIDO')
                """,id,ejercicio,equipo);
            var propuesta=generate(id);
            var estatura=propuesta.at("/evaluacionFisica/atributos/estatura");
            boolean fuera=perfil.talla()==154;
            assertEquals(fuera,estatura.path("decisionModificada").asBoolean(),perfil.nombre());
            if (fuera) {
                assertEquals(ejercicio,estatura.at("/ejerciciosAfectados/0").asLong());
                assertNotEquals(decision(base),decision(propuesta));
                for(var e:propuesta.at("/dias/0/ejercicios")) assertNotEquals(ejercicio,e.path("idEjercicio").asLong());
            } else {
                assertEquals("RANGO_DOCUMENTADO_COMPATIBLE",estatura.path("regla").asText());
                assertEquals(decision(base),decision(propuesta));
            }
            assertEquals(decision(propuesta),decision(generate(id)),perfil.nombre());
            record(perfil.nombre(),id,propuesta,"sin ajuste documentado","Force USA 2026, 157.48–193.04 cm");
            jdbc.update("UPDATE evaluacion_entrenamiento_web SET identificacion='Otro equipo' WHERE id_usuario=?",id);
            assertEquals(decision(base),decision(generate(id)));
            if(fuera) {
                jdbc.update("UPDATE evaluacion_entrenamiento_web SET identificacion='Force USA Compact Leg Press & Hack Squat 2026',evitar=true WHERE id_usuario=?",id);
                var evitado=generate(id);
                assertFalse(evitado.at("/evaluacionFisica/atributos/estatura/decisionModificada").asBoolean());
                assertTrue(evitado.path("evaluacionFisica").path("exclusiones").path(Long.toString(ejercicio)).toString().contains("EVITAR_DECLARADO"));
            }
        }
        Files.createDirectories(OUT);
        Files.writeString(OUT.resolve("cuatro-perfiles-ergonomia.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(cases));
    }

    @Test void soloElPesoVigentePuedeExcluirLaPrensaDelModelo2027() throws Exception {
        long id=persona(false);
        jdbc.update("UPDATE perfiles SET nivel_experiencia='PRINCIPIANTE',estatura_cm=162 WHERE id_usuario=?",id);
        long ejercicio=jdbc.queryForObject("SELECT id_ejercicio FROM ajustes_ergonomicos_equipo WHERE identificacion LIKE '%2027'",Long.class);
        jdbc.update("""
            INSERT INTO evaluacion_entrenamiento_web (id_usuario,id_ejercicio,id_equipamiento,identificacion,ajuste)
            SELECT ?,id_ejercicio,id_equipamiento,identificacion,'DESCONOCIDO'
            FROM ajustes_ergonomicos_equipo WHERE identificacion LIKE '%2027'
            """,id);
        jdbc.update("UPDATE mediciones_corporales SET peso_kg=145 WHERE id_usuario=?",id);
        var compatible=generate(id);
        assertTrue(compatible.at("/dias/0/ejercicios").toString().contains("Prensa inclinada de piernas"));
        record("145 kg vigente",id,compatible,"","Límite publicado de usuario");
        jdbc.update("UPDATE mediciones_corporales SET peso_kg=145.01 WHERE id_usuario=?",id);
        var excluida=generate(id);
        assertTrue(excluida.at("/evaluacionFisica/atributos/peso/decisionModificada").asBoolean());
        assertEquals("PESO_SUPERA_LIMITE_EQUIPO",excluida.at("/evaluacionFisica/atributos/peso/regla").asText());
        assertEquals(ejercicio,excluida.at("/evaluacionFisica/atributos/peso/ejerciciosAfectados/0").asLong());
        assertTrue(excluida.at("/dias/0/ejercicios").toString().contains("Prensa horizontal de piernas"));
        record("145.01 kg vigente",id,excluida,"145 kg vigente","Solo cambia el peso medido");
        jdbc.update("UPDATE mediciones_corporales SET fecha_medicion=CURRENT_TIMESTAMP-interval '43 days' WHERE id_usuario=?",id);
        var antigua=generate(id);
        assertEquals(decision(compatible),decision(antigua));
        record("145.01 kg antiguo",id,antigua,"145.01 kg vigente","Solo cambia la fecha de la medición");
        jdbc.update("UPDATE perfiles SET estatura_cm=151.99 WHERE id_usuario=?",id);
        var estaturaFuera=generate(id);
        assertEquals("ESTATURA_FUERA_RANGO_DOCUMENTADO",estaturaFuera.at("/evaluacionFisica/atributos/estatura/regla").asText());
        assertFalse(estaturaFuera.at("/evaluacionFisica/atributos/peso/decisionModificada").asBoolean());
        assertNotEquals(decision(antigua),decision(estaturaFuera));
        record("151.99 cm",id,estaturaFuera,"145.01 kg antiguo","Solo cambia la estatura; el peso sigue sin vigencia");
        Files.createDirectories(OUT);
        Files.writeString(OUT.resolve("contrafactual-peso-equipo.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(cases));
    }

    private void aplicarPerfil(long id,PersonaQa perfil) {
        var fecha=java.time.LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        jdbc.update("UPDATE perfiles SET nombre=?,fecha_nacimiento=?,genero=?,estatura_cm=? WHERE id_usuario=?",
            perfil.nombre(),fecha.minusYears(perfil.edad()).minusDays(1),perfil.genero(),perfil.talla(),id);
        jdbc.update("UPDATE mediciones_corporales SET peso_kg=? WHERE id_usuario=?",perfil.peso(),id);
    }

    @Test void cuatroPerfilesConMotorReal() throws Exception {
        String base=null;
        var resultados=new HashSet<String>();
        for(int i=0;i<CUATRO_PERFILES.size();i++) {
            var perfil=CUATRO_PERFILES.get(i);
            for(boolean individual:List.of(false,true)) {
                long id=persona(individual && i==1);
                aplicarPerfil(id,perfil);
                if(individual && i==2) bodyOnly(id);
                if(individual && i==3) jdbc.update("UPDATE perfiles SET nivel_experiencia='PRINCIPIANTE' WHERE id_usuario=?",id);
                var propuesta=generate(id);
                assertEquals(perfil.edad(),propuesta.path("evaluacionFisica").path("atributos").path("edad").path("valor").asInt());
                assertEquals(decision(propuesta),decision(generate(id)),perfil.nombre());
                String variante=individual?"individual":"fisico-aislado";
                record(perfil.nombre()+"-"+variante,id,propuesta,"Juan-fisico-aislado",variante);
                if(individual) resultados.add(decision(propuesta));
                else if(base==null) base=decision(propuesta);
                else assertEquals(base,decision(propuesta),perfil.nombre());
            }
        }
        assertEquals(4,resultados.size(),"Las diferencias requieren un contexto de entrenamiento distinto");
        Files.createDirectories(OUT);
        Files.writeString(OUT.resolve("cuatro-perfiles.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(cases));
    }

    @Test void escenariosControladosConMotorReal() throws Exception {
        Files.createDirectories(OUT);
        long a=persona(false);var base=generate(a);assertEquals(decision(base),decision(generate(a)),"No random outcome or proposal-history feedback");
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM evaluacion_entrenamiento_web WHERE id_usuario=?",Integer.class,a));
        long exercise=base.path("dias").get(0).path("ejercicios").get(0).path("idEjercicio").asLong();
        record("A_nuevo",a,base,"","Sin historial, capacidad ni preferencias declaradas; perfil estandarizado");
        long b=persona(true);var history=generate(b);assertTrue(history.path("dosificacion").toString().contains("CONSISTENTE"));
        record("B_historial",b,history,"A_nuevo","Historial comparable en tres fechas, sin exposicion en ultimos siete dias");
        long c=persona(false);bodyOnly(c);var equipment=generate(c);
        for(var e:equipment.path("dias").get(0).path("ejercicios"))assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento) WHERE q.id_ejercicio=? AND eq.codigo<>'CORPORAL'",Integer.class,e.path("idEjercicio").asLong()));
        record("C_equipo",c,equipment,"A_nuevo","Disponibilidad limitada a peso corporal");
        long d=persona(false);declaration(d,exercise,null,true);var exclusion=generate(d);
        for(var e:exclusion.path("dias").get(0).path("ejercicios"))assertNotEquals(exercise,e.path("idEjercicio").asLong());
        record("D_exclusion",d,exclusion,"A_nuevo","Exclusion explicita de un ejercicio de la propuesta base");
        long e=persona(false);declaration(e,exercise,"PUEDO",false);var capability=generate(e);
        record("E_capacidad",e,capability,"A_nuevo","PUEDO autodeclarado para un solo ejercicio; no certifica fuerza");
        long f=persona(false);declaration(f,exercise,"NO_PROBADO",false);var untried=generate(f);
        var untriedDose=untried.path("dosificacion").path(Long.toString(exercise));
        if(!untriedDose.isMissingNode()){assertEquals(1,untriedDose.path("series").asInt());assertTrue(untriedDose.path("motivos").toString().contains("EJERCICIO_NO_PROBADO"));}
        record("F_no_probado",f,untried,"E_capacidad","Misma declaracion salvo experiencia NO_PROBADO");
        long g=persona(true);jdbc.update("UPDATE series_entrenamiento st SET carga=20,carga_kg_normalizada=20 FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion) WHERE st.id_sesion_ejercicio=e.id_sesion_ejercicio AND s.id_usuario=? AND st.carga IS NOT NULL",g);var load=generate(g);
        assertFalse(load.path("cargasOrientativas").isEmpty());for(var ref:load.path("cargasOrientativas"))assertEquals(20,ref.path("kg").asInt());
        record("G_carga",g,load,"B_historial","Carga historica 20 frente a 25 kg; misma configuracion, convencion y repeticiones");
        long h=persona(true);updateSeries(h,"rir=?",0);var rir=generate(h);assertEquals(decision(history),decision(rir),"RIR never forces progression");
        assertTrue(rir.path("dosificacion").toString().contains("REFERENCIA_REPETIDA"));
        record("H_rir_cero",h,rir,"B_historial","Solo RIR historico repetido=0; cambia contexto, no dosis ni kg");
        long h4=persona(true);updateSeries(h4,"rir=?",4);var rir4=generate(h4);assertEquals(decision(rir),decision(rir4));
        record("H_rir_cuatro",h4,rir4,"H_rir_cero","Solo RIR repetido=4 frente a 0");
        long i=persona(false);recentExposure(i);var exposure=generate(i);assertTrue(exposure.path("motivos").toString().contains("TRABAJO_RECIENTE"));
        record("I_exposicion",i,exposure,"A_nuevo","Exposicion muscular reciente con descensos; excluida del historial comparable de series simples");
        long j0=persona(true),j1=persona(true);bodyOnly(j0);bodyOnly(j1);jdbc.update("UPDATE mediciones_corporales SET peso_kg=80 WHERE id_usuario=?",j1);
        var body=generate(j0);var changedBody=generate(j1);assertTrue(changedBody.path("dosificacion").toString().contains("PESO_ACTUAL_DISTINTO"));
        record("J_peso70",j0,body,"","Historial corporal registrado con 70 kg y medicion actual fechada de 70 kg");
        record("J_peso80",j1,changedBody,"J_peso70","Solo medicion corporal actual 80 kg; historial de ejecucion sigue en 70 kg");
        assertEquals(31,body.path("minutosEstimados").asInt());
        assertEquals(23,changedBody.path("minutosEstimados").asInt());
        assertEquals(mlResult(j0,body).path("trazaRanking"),mlResult(j1,changedBody).path("trazaRanking"));
        assertEquals("PESO_CORPORAL_COMPATIBLE",body.at("/evaluacionFisica/atributos/peso/regla").asString());
        assertEquals("PESO_CORPORAL_DISTINTO",changedBody.at("/evaluacionFisica/atributos/peso/regla").asString());
        jdbc.update("INSERT INTO mediciones_corporales(id_usuario,peso_kg,fecha_medicion) VALUES (?,80,CURRENT_TIMESTAMP+interval '1 day')",j0);
        var futureWithValid = generate(j0);
        assertEquals(decision(body),decision(futureWithValid));
        assertEquals(70,futureWithValid.at("/evaluacionFisica/atributos/peso/valor").asInt());
        record("J_peso_futuro_con_valido",j0,futureWithValid,"J_peso70","La medición futura no oculta la anterior válida");
        for(String attribute:List.of("edad","estatura","genero")){
            long id=persona(false);
            switch(attribute){case "edad"->jdbc.update("UPDATE perfiles SET fecha_nacimiento='1960-06-15' WHERE id_usuario=?",id);case "estatura"->jdbc.update("UPDATE perfiles SET estatura_cm=190 WHERE id_usuario=?",id);case "genero"->jdbc.update("UPDATE perfiles SET genero='HOMBRE' WHERE id_usuario=?",id);}
            var r=generate(id);assertEquals(decision(base),decision(r),attribute+" cannot imply strength or capacity");
            String atributo="/evaluacionFisica/atributos/"+attribute;
            assertNotEquals(base.at(atributo+"/valor"),r.at(atributo+"/valor"));
            assertEquals("VALIDO",r.at(atributo+"/estado").asString());
            assertFalse(r.at(atributo+"/decisionModificada").asBoolean());
            assertEquals(mlResult(a,base).path("trazaRanking"),mlResult(id,r).path("trazaRanking"));
            record("contexto_"+attribute,id,r,"A_nuevo","Solo "+attribute+"; no debe cambiar dosis por inferencia fisica");
        }
        for(String state:List.of("antiguo","futuro")) {
            long id=persona(true);bodyOnly(id);
            jdbc.update("UPDATE mediciones_corporales SET fecha_medicion=CURRENT_TIMESTAMP+make_interval(days=>?) WHERE id_usuario=?",state.equals("antiguo")?-43:1,id);
            var result=generate(id);assertTrue(result.path("dosificacion").toString().contains("PESO_ACTUAL_NO_VERIFICABLE"));
            assertEquals(23,result.path("minutosEstimados").asInt());
            assertTrue(result.path("evaluacionFisica").path("atributos").path("peso").path("decisionModificada").asBoolean());
            record("fisico_"+state,id,result,"J_peso70","Solo disponibilidad/fecha de la medicion actual; historial corporal intacto");
        }
        long initial=persona(false);jdbc.update("UPDATE perfiles SET nivel_experiencia='PRINCIPIANTE' WHERE id_usuario=?",initial);
        var experienced=generate(initial);assertEquals(120,experienced.path("dias").get(0).path("ejercicios").get(0).path("descanso").asInt());
        assertEquals("INTERMEDIO",experienced.at("/evaluacionFisica/nivelConfirmado").asText());
        assertEquals("PRINCIPIANTE",experienced.at("/evaluacionFisica/nivelAplicado").asText());
        assertEquals("PRINCIPIANTE",jdbc.queryForObject("SELECT nivel_experiencia FROM perfiles WHERE id_usuario=?",String.class,initial));
        record("experiencia_inicial",initial,experienced,"A_nuevo","Solo nivel registrado; solicitud confirmada sigue INTERMEDIO");
        long ergonomic=persona(false);
        jdbc.update("INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,id_equipamiento,identificacion,ajuste) SELECT ?,?,id_equipamiento,'Equipo QA','INCOMPATIBLE' FROM ejercicios_equipamientos WHERE id_ejercicio=? ORDER BY id_equipamiento LIMIT 1",ergonomic,exercise,exercise);
        var fitted=generate(ergonomic);for(var x:fitted.path("dias").get(0).path("ejercicios"))assertNotEquals(exercise,x.path("idEjercicio").asLong());
        assertTrue(fitted.path("evaluacionFisica").path("exclusiones").toString().contains("AJUSTE_INCOMPATIBLE_DECLARADO"));
        record("ergonomia_declarada",ergonomic,fitted,"A_nuevo","Solo ajuste declarado incompatible; no se inventan limites por estatura");
        assertEquals(decision(base),decision(generate(a)),"Another user's data cannot change the baseline");
        int foreignStatus=client().get().uri("/api/v1/sesiones/"+jdbc.queryForObject("SELECT min(id_sesion) FROM sesiones_entrenamiento WHERE id_usuario=?",Long.class,b))
            .header("Authorization",bearer(a)).exchange((req,res)->res.getStatusCode().value());assertEquals(404,foreignStatus);
        Files.writeString(OUT.resolve("matriz-real.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of(
            "entorno","LOCAL_AISLADO","solicitudComun",Map.of("objetivo","GANAR_MASA_MUSCULAR","minutos",45,"nivel","INTERMEDIO"),
            "modeloSha256",MODEL,"planificacion","Sin planes en todos los pares","casos",cases,"aislamientoHttp404",true,"baselineRepetible",true)));
    }
    void recentExposure(long id) {
        long s=jdbc.queryForObject("INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,hora_fin,estado,nombre_rutina_snapshot) VALUES (?,CURRENT_DATE,CURRENT_TIMESTAMP-interval '2 hours',CURRENT_TIMESTAMP-interval '1 hour','COMPLETADO','Exposicion sintetica controlada') RETURNING id_sesion",Long.class,id);
        long e=jdbc.queryForObject("INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas) SELECT ?,id_ejercicio,1,nombre,6 FROM ejercicios WHERE codigo='FT001' RETURNING id_sesion_ejercicio",Long.class,s);
        jdbc.update("INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones) SELECT ?,n,10 FROM generate_series(1,6) n",e);
        jdbc.update("INSERT INTO serie_segmentos(id_serie,orden,repeticiones) SELECT id_serie,2,5 FROM series_entrenamiento WHERE id_sesion_ejercicio=?",e);
    }
    @AfterAll static void cleanup() throws Exception {
        if(!SCHEMA.matches("demo_controlada_[a-f0-9]{32}"))throw new IllegalArgumentException("Unsafe test schema");
        try(var c=DriverManager.getConnection(URL,USER,PASSWORD);var s=c.createStatement()){s.execute("DROP SCHEMA IF EXISTS "+SCHEMA+" CASCADE");}
    }
}
