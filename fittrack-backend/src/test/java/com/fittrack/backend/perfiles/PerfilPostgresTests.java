package com.fittrack.backend.perfiles;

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
class PerfilPostgresTests {
    static final String SCHEMA = "f31_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String URL = System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER = System.getenv().getOrDefault("FITTRACK_TEST_DB_USER", "fittrack_app");
    static final String PASSWORD = System.getenv("FITTRACK_DB_PASSWORD");
    static Flyway flyway(String schema) {
        return Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(schema).defaultSchema(schema).target("11").load();
    }
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        // Exercise an existing V9 deployment upgrading through V10 and V11 at Boot startup.
        Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(SCHEMA).defaultSchema(SCHEMA)
                .target("9").load().migrate();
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
        if (!schema.matches("f31_test_[a-f0-9]{32}(_clean|_upgrade)?")) throw new IllegalArgumentException("Not a test schema");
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
    long user;
    long goal;
    String bearer;
    String alias;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
        alias = "user_" + UUID.randomUUID().toString().replace("-", "").substring(0, 15);
        user = createUser(false);
        bearer = bearer(user);
        goal = jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='GANAR_MASA_MUSCULAR'", Long.class);
    }
    long createUser(boolean google) {
        String correo = UUID.randomUUID() + "@example.test";
        long id = jdbc.queryForObject("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) "
                + "SELECT id_rol,?,?,true FROM roles WHERE nombre='USUARIO' RETURNING id_usuario",
                Long.class, correo, google ? null : "TEST-NOT-A-LOGIN-CREDENTIAL");
        if (google) jdbc.update("INSERT INTO identidades_federadas(id_usuario,proveedor,subject_proveedor,email_verificado_proveedor) VALUES (?,'GOOGLE',?,true)", id, UUID.randomUUID().toString());
        return id;
    }
    String bearer(long id) {
        return tx.execute(s -> "Bearer " + com.fittrack.backend.usuarios.SesionFixture.access(tokens,jdbc,usuarios.findById(id).orElseThrow()));
    }
    String body() {
        return """
            {"nombre":"Ana","apellidos":"Pérez","nombreUsuario":"%s","fechaNacimiento":"1995-06-15",
             "estaturaCm":165.5,"pesoKg":62.5,"nivelExperiencia":"PRINCIPIANTE",
             "disponibilidadSemanal":3,"idsObjetivos":[%d],"genero":null}
            """.formatted(alias, goal);
    }
    org.springframework.test.web.servlet.ResultActions save(String json) throws Exception {
        return mvc.perform(put("/api/v1/perfil").header("Authorization", bearer)
                .contentType("application/json").content(json));
    }
    long count(String table) { return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE id_usuario=?", Long.class, user); }

    @Test void sinPerfilDevuelveIdentidadYEstadoPendiente() throws Exception {
        mvc.perform(get("/api/v1/perfil?idUsuario=999").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.identidad.idUsuario").value(user))
                .andExpect(jsonPath("$.perfilCompleto").value(false)).andExpect(jsonPath("$.pesoKg").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store"));
    }
    @Test void crearPerfilLocalSinGeneroYActualizar() throws Exception {
        save(body()).andExpect(status().isOk()).andExpect(jsonPath("$.perfilCompleto").value(true))
                .andExpect(jsonPath("$.edad").value(Period.between(LocalDate.of(1995, 6, 15), LocalDate.now()).getYears()));
        save(body().replace("Ana", "Ana María")).andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Ana María"));
        assertEquals(1, count("perfiles"));
        assertTrue(jdbc.queryForObject("SELECT perfil_completo FROM perfiles WHERE id_usuario=?", Boolean.class, user));
    }
    @Test void usuarioGoogleSinCredencialLocalCompletaPerfil() throws Exception {
        user = createUser(true); bearer = bearer(user);
        save(body()).andExpect(status().isOk()).andExpect(jsonPath("$.perfilCompleto").value(true));
        assertNull(jdbc.queryForObject("SELECT contrasena_hash FROM usuarios WHERE id_usuario=?", String.class, user));
    }
    @Test void seleccionWebValidaYPersisteSobreUnPerfilHistorico() throws Exception {
        save(body().replace("\"genero\":null", "\"genero\":\"NO_BINARIO\"")).andExpect(status().isOk());
        var ruta = "/api/v1/perfil/web";
        mvc.perform(put(ruta).header("Authorization", bearer).contentType("application/json").content(body()))
                .andExpect(status().isBadRequest());
        assertEquals("NO_BINARIO", jdbc.queryForObject("SELECT genero FROM perfiles WHERE id_usuario=?", String.class, user));
        for (String genero : List.of("HOMBRE", "MUJER")) {
            mvc.perform(put(ruta).header("Authorization", bearer).contentType("application/json")
                            .content(body().replace("\"genero\":null", "\"genero\":\"" + genero + "\"")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.genero").value(genero));
            assertEquals(genero, jdbc.queryForObject("SELECT genero FROM perfiles WHERE id_usuario=?", String.class, user));
        }
        assertEquals(1, count("perfiles"));
    }

    @Test void putIdempotenteNoDuplicaMedicionesNiObjetivos() throws Exception {
        save(body()).andExpect(status().isOk());
        save(body().replace("62.5", "62.50")).andExpect(status().isOk());
        assertEquals(1, count("mediciones_corporales")); assertEquals(1, count("usuarios_objetivos"));
    }
    @Test void cambioDePesoConservaHistorialYOmitirPesoConservaActual() throws Exception {
        save(body()).andExpect(status().isOk());
        save(body().replace("62.5", "63.0")).andExpect(status().isOk()).andExpect(jsonPath("$.pesoKg").value(63));
        save(body().replace("62.5", "null")).andExpect(status().isOk()).andExpect(jsonPath("$.pesoKg").value(63));
        assertEquals(2, count("mediciones_corporales"));
    }
    @Test void aliasEsUnicoSinDistinguirMayusculasYRollbackEsCompleto() throws Exception {
        save(body()).andExpect(status().isOk());
        user = createUser(false); bearer = bearer(user);
        save(body().replace(alias, alias.toUpperCase(Locale.ROOT))).andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        assertEquals(0, count("perfiles")); assertEquals(0, count("mediciones_corporales")); assertEquals(0, count("usuarios_objetivos"));
    }
    @ParameterizedTest
    @CsvSource({"estaturaCm,0", "estaturaCm,301", "pesoKg,-1", "pesoKg,501", "pesoKg,62.555", "disponibilidadSemanal,0", "disponibilidadSemanal,8"})
    void validaNumeros(String field, String value) throws Exception {
        String json = body().replaceAll("\"" + field + "\":\\s*[0-9.]+", "\"" + field + "\":" + value);
        save(json).andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        assertEquals(0, count("perfiles"));
    }
    @Test void validaFechasFuturasAntiguasEImposibles() throws Exception {
        for (String date : List.of(LocalDate.now().plusDays(1).toString(), "1800-01-01", "2000-02-30"))
            save(body().replace("1995-06-15", date)).andExpect(status().isBadRequest());
    }
    @Test void validaExperienciaGeneroAliasYNombres() throws Exception {
        for (String json : List.of(body().replace("PRINCIPIANTE", "EXPERTO"), body().replace("\"genero\":null", "\"genero\":\"INVALIDO\""),
                body().replace(alias, "ab"), body().replace("Ana", " ")))
            save(json).andExpect(status().isBadRequest());
    }
    @Test void objetivoInexistenteOInactivoNoEsValido() throws Exception {
        save(body().replace("\"idsObjetivos\":[" + goal + "]", "\"idsObjetivos\":[999999999]")).andExpect(status().isBadRequest());
        long inactive = jdbc.queryForObject("INSERT INTO objetivos(nombre,activo) VALUES (?,false) RETURNING id_objetivo", Long.class, alias);
        save(body().replace("\"idsObjetivos\":[" + goal + "]", "\"idsObjetivos\":[" + inactive + "]")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/objetivos").header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.idObjetivo == " + inactive + ")]").isEmpty());
    }
    @Test void seleccionaVariosEliminaUnoYConservaHistorialSinDuplicados() throws Exception {
        long next = jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='AUMENTAR_FUERZA'", Long.class);
        String multiple = body().replace("\"idsObjetivos\":[" + goal + "]", "\"idsObjetivos\":[" + goal + "," + next + "," + goal + "]");
        save(multiple).andExpect(status().isOk()).andExpect(jsonPath("$.objetivos.length()").value(2))
                .andExpect(jsonPath("$.perfilCompleto").value(true));
        save(multiple).andExpect(status().isOk());
        assertEquals(2, count("usuarios_objetivos"));
        save(body()).andExpect(status().isOk()).andExpect(jsonPath("$.objetivos.length()").value(1))
                .andExpect(jsonPath("$.objetivos[0].idObjetivo").value(goal));
        assertEquals(2, count("usuarios_objetivos"));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM usuarios_objetivos WHERE id_usuario=? AND activo", Long.class, user));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO usuarios_objetivos(id_usuario,id_objetivo) VALUES (?,?)", user, goal));
        save(multiple).andExpect(status().isOk());
        save(multiple).andExpect(status().isOk());
        assertEquals(3, count("usuarios_objetivos"));
        assertEquals(2L, jdbc.queryForObject("SELECT count(*) FROM usuarios_objetivos WHERE id_usuario=? AND activo", Long.class, user));
    }
    @Test void listaVaciaEsIncompletaYListaInvalidaHaceRollback() throws Exception {
        save(body()).andExpect(status().isOk());
        for (String values : List.of("[null]", "[-1]", "[" + goal + ",999999999]"))
            save(body().replace("\"idsObjetivos\":[" + goal + "]", "\"idsObjetivos\":" + values))
                    .andExpect(status().isBadRequest());
        assertEquals(1, count("usuarios_objetivos"));
        save(body().replace("\"idsObjetivos\":[" + goal + "]", "\"idsObjetivos\":[]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.objetivos").isEmpty())
                .andExpect(jsonPath("$.perfilCompleto").value(false));
    }
    @Test void completitudSeCalculaEnBackendYNoConfiaEnBanderaEnviada() throws Exception {
        save(body().replace("\"apellidos\":\"Pérez\"", "\"apellidos\":null").replace("\"genero\":null", "\"genero\":null,\"perfilCompleto\":true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfilCompleto").value(false));
        save(body()).andExpect(status().isOk()).andExpect(jsonPath("$.perfilCompleto").value(true));
        save(body().replace("\"idsObjetivos\":[" + goal + "]", "\"idsObjetivos\":[]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfilCompleto").value(false));
    }
    @Test void principalJwtAislaUsuariosIgnorandoIdCliente() throws Exception {
        long other = createUser(false);
        save(body().replace("\"genero\":null", "\"genero\":null,\"id_usuario\":" + other + ",\"idUsuario\":" + other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.identidad.idUsuario").value(user));
        mvc.perform(get("/api/v1/perfil?id_usuario=" + user).header("Authorization", bearer(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").isEmpty())
                .andExpect(jsonPath("$.objetivos").isEmpty()).andExpect(jsonPath("$.perfilCompleto").value(false));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM perfiles WHERE id_usuario=?", Long.class, other));
    }
    @Test void endpointsRequierenBearerYMeNoCambia() throws Exception {
        mvc.perform(get("/api/v1/perfil")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/perfil").contentType("application/json").content(body())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/objetivos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/usuarios/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idUsuario").value(user)).andExpect(jsonPath("$.perfilCompleto").doesNotExist());
    }
    @Test void dosPrimerosPutConcurrentesNoDuplicanDatos() throws Exception {
        var gate = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> call = () -> { gate.await(); return save(body()).andReturn().getResponse().getStatus(); };
            var a = executor.submit(call); var b = executor.submit(call); gate.countDown();
            assertEquals(200, a.get(20, TimeUnit.SECONDS)); assertEquals(200, b.get(20, TimeUnit.SECONDS));
        }
        assertEquals(1, count("perfiles")); assertEquals(1, count("mediciones_corporales")); assertEquals(1, count("usuarios_objetivos"));
    }
    @Test void migracionDesdeV9YDespliegueLimpioV1AV11() throws Exception {
        assertEquals(11L, jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE success AND version::int <= 11", Long.class));
        String clean = SCHEMA + "_clean";
        try {
            var f = flyway(clean); assertEquals(11, f.migrate().migrationsExecuted); f.validate();
            try (var c = DriverManager.getConnection(URL, USER, PASSWORD); var s = c.createStatement();
                    var rs = s.executeQuery("SELECT count(*) FROM " + clean + ".objetivos WHERE activo")) {
                assertTrue(rs.next()); assertEquals(5, rs.getInt(1));
            }
            assertEquals(0, f.migrate().migrationsExecuted);
        } finally { dropTestSchema(clean); }
    }
    @Test void dosPutMultiplesConcurrentesSonIdempotentes() throws Exception {
        long next = jdbc.queryForObject("SELECT id_objetivo FROM objetivos WHERE nombre='AUMENTAR_FUERZA'", Long.class);
        String multiple = body().replace("\"idsObjetivos\":[" + goal + "]", "\"idsObjetivos\":[" + next + "," + goal + "," + next + "]");
        var gate = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> call = () -> { gate.await(); return save(multiple).andReturn().getResponse().getStatus(); };
            var a = executor.submit(call); var b = executor.submit(call); gate.countDown();
            assertEquals(200, a.get(20, TimeUnit.SECONDS)); assertEquals(200, b.get(20, TimeUnit.SECONDS));
        }
        assertEquals(1, count("perfiles")); assertEquals(1, count("mediciones_corporales"));
        assertEquals(2, count("usuarios_objetivos"));
    }
    @Test void migracionV10AV11ConservaPerfilYObjetivosHistoricos() throws Exception {
        String upgrade = SCHEMA + "_upgrade";
        try {
            Flyway.configure().dataSource(URL, USER, PASSWORD).schemas(upgrade).defaultSchema(upgrade)
                    .target("10").load().migrate();
            try (var c = DriverManager.getConnection(URL, USER, PASSWORD); var s = c.createStatement()) {
                s.execute("SET search_path TO " + upgrade);
                s.execute("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) SELECT id_rol,'legacy@example.test','TEST',true FROM roles WHERE nombre='USUARIO'");
                s.execute("INSERT INTO perfiles(id_usuario,nombre,apellidos,nombre_usuario,fecha_nacimiento,estatura_cm,nivel_experiencia,disponibilidad_semanal,perfil_completo) SELECT id_usuario,'Ana','Pérez','legacy_fit','1995-06-15',165,'PRINCIPIANTE',3,true FROM usuarios");
                s.execute("INSERT INTO mediciones_corporales(id_usuario,peso_kg) SELECT id_usuario,62.5 FROM usuarios");
                s.execute("INSERT INTO usuarios_objetivos(id_usuario,id_objetivo,prioridad) SELECT u.id_usuario,o.id_objetivo,1 FROM usuarios u CROSS JOIN objetivos o WHERE o.nombre='GANAR_MASA_MUSCULAR'");
                s.execute("INSERT INTO usuarios_objetivos(id_usuario,id_objetivo,prioridad) SELECT id_usuario,id_objetivo,2 FROM usuarios_objetivos");
                s.execute("INSERT INTO usuarios_objetivos(id_usuario,id_objetivo,prioridad) SELECT u.id_usuario,o.id_objetivo,2 FROM usuarios u CROSS JOIN objetivos o WHERE o.nombre='AUMENTAR_FUERZA'");
            }
            var f = flyway(upgrade); assertEquals(1, f.migrate().migrationsExecuted); f.validate();
            try (var c = DriverManager.getConnection(URL, USER, PASSWORD); var s = c.createStatement()) {
                s.execute("SET search_path TO " + upgrade);
                try (var rs = s.executeQuery("SELECT count(*),count(*) FILTER(WHERE activo),count(DISTINCT id_objetivo) FILTER(WHERE activo) FROM usuarios_objetivos")) {
                    assertTrue(rs.next()); assertEquals(3, rs.getInt(1)); assertEquals(2, rs.getInt(2)); assertEquals(2, rs.getInt(3));
                }
                try (var rs = s.executeQuery("SELECT nombre_usuario,perfil_completo,(SELECT count(*) FROM mediciones_corporales) FROM perfiles")) {
                    assertTrue(rs.next()); assertEquals("legacy_fit", rs.getString(1)); assertTrue(rs.getBoolean(2)); assertEquals(1, rs.getInt(3));
                }
            }
        } finally { dropTestSchema(upgrade); }
    }
}
