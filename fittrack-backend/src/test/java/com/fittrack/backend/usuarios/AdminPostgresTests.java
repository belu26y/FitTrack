package com.fittrack.backend.usuarios;

import java.sql.DriverManager;
import java.util.UUID;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "FITTRACK_TEST_DB_URL", matches = "jdbc:postgresql://(127\\.0\\.0\\.1|localhost):[0-9]+/.+")
class AdminPostgresTests {
    static final String SCHEMA = "admin_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String URL = System.getenv("FITTRACK_TEST_DB_URL");
    static final String USER = System.getenv().getOrDefault("FITTRACK_TEST_DB_USER", "fittrack_app");
    static final String PASSWORD = System.getenv("FITTRACK_DB_PASSWORD");
    static final String ADMIN = "/api/v1/admin/usuarios";
    static final String LOGIN = "/api/v1/usuarios/login";
    static final String PASS = "Phrase synthétique1!";
    static final long PRINCIPAL = 987654321L;
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> URL);
        r.add("spring.datasource.username", () -> USER);
        r.add("spring.datasource.password", () -> PASSWORD);
        r.add("spring.datasource.hikari.schema", () -> SCHEMA);
        r.add("spring.flyway.default-schema", () -> SCHEMA);
        r.add("spring.flyway.schemas", () -> SCHEMA);
        r.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        r.add("FITTRACK_ADMIN_PRINCIPAL_ID", () -> PRINCIPAL);
    }
    @AfterAll static void cleanup() throws Exception {
        try (var connection = DriverManager.getConnection(URL, USER, PASSWORD); var statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        }
    }
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder encoder;
    MockMvc mvc;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }
    long user(String email, String role) {
        return db.queryForObject("""
                INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado)
                SELECT id_rol,?,?,true FROM roles WHERE nombre=? RETURNING id_usuario
                """, Long.class, email, encoder.encode(PASS), role);
    }
    org.springframework.test.web.servlet.ResultActions login(String email, String password, String ip) throws Exception {
        return mvc.perform(post(LOGIN).with(request -> { request.setRemoteAddr(ip); return request; })
                .contentType("application/json").content("{\"correo\":\""+email+"\",\"contrasena\":\""+password+"\"}"));
    }
    String bearer(String email) throws Exception {
        String body = login(email,PASS,"192.0.2.10").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");
    }
    org.springframework.test.web.servlet.ResultActions change(String admin, long id, boolean suspend) throws Exception {
        return mvc.perform(patch(ADMIN+"/"+id+"/estado").header("Authorization", admin).contentType("application/json")
                .content("{\"suspender\":"+suspend+"}"));
    }
    private org.springframework.test.web.servlet.ResultActions role(String actor, long id, boolean grant, String password) throws Exception {
        return mvc.perform(patch(ADMIN+"/"+id+"/rol").header("Authorization", actor).contentType("application/json")
                .content("{\"administrador\":"+grant+",\"contrasena\":\""+password+"\"}"));
    }
    @Test void soloPrincipalGestionaRolesYRevocaSesiones() throws Exception {
        db.update("""
            INSERT INTO usuarios(id_usuario,id_rol,correo,contrasena_hash,correo_verificado)
            SELECT ?,id_rol,'owner@example.test',?,true FROM roles WHERE nombre='ADMINISTRADOR'
            """, PRINCIPAL, encoder.encode(PASS));
        long id = user("role-target@example.test", "USUARIO");
        user("delegate@example.test", "ADMINISTRADOR");
        String owner = bearer("owner@example.test"), delegate = bearer("delegate@example.test");
        String member = bearer("role-target@example.test");
        role(member,id,true,PASS).andExpect(status().isForbidden());
        role(delegate,id,true,PASS).andExpect(status().isForbidden());
        change(delegate,PRINCIPAL,true).andExpect(status().isConflict());
        role(owner,PRINCIPAL,false,PASS).andExpect(status().isConflict());
        role(owner,id,true,"incorrecta").andExpect(status().isForbidden());
        db.update("UPDATE usuarios SET correo_verificado=false WHERE id_usuario=?", id);
        role(owner,id,true,PASS).andExpect(status().isConflict());
        db.update("UPDATE usuarios SET correo_verificado=true WHERE id_usuario=?", id);
        mvc.perform(get(ADMIN).param("gestionar","true").param("buscar","role-target").header("Authorization",owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        role(owner,id,true,PASS).andExpect(status().isNoContent());
        role(owner,id,true,PASS).andExpect(status().isConflict());
        mvc.perform(get(ADMIN).header("Authorization",member)).andExpect(status().isUnauthorized());
        String promoted = bearer("role-target@example.test");
        mvc.perform(get(ADMIN).header("Authorization",promoted)).andExpect(status().isOk());
        role(owner,id,false,PASS).andExpect(status().isNoContent());
        mvc.perform(get(ADMIN).header("Authorization",promoted)).andExpect(status().isUnauthorized());
        mvc.perform(get(ADMIN).header("Authorization",bearer("role-target@example.test"))).andExpect(status().isForbidden());
        mvc.perform(get(ADMIN+"/historial-roles").header("Authorization",delegate)).andExpect(status().isForbidden());
        mvc.perform(get(ADMIN+"/historial-roles").header("Authorization",owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].actor").value("owner@example.test"));
    }
    @Test void accesoBusquedaSuspensionAuditoriaYReactivacion() throws Exception {
        long adminId = user("admin@example.test","ADMINISTRADOR");
        long memberId = user("member@example.test","USUARIO");
        db.update("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento) VALUES (?,'Nombre de prueba',DATE '1990-01-01')", memberId);
        String admin = bearer("admin@example.test"), member = bearer("member@example.test");
        mvc.perform(get(ADMIN)).andExpect(status().isUnauthorized());
        mvc.perform(get(ADMIN).header("Authorization",member)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/estado").header("Authorization",member)).andExpect(status().isForbidden());
        change(member,memberId,true).andExpect(status().isForbidden());
        mvc.perform(get(ADMIN).param("buscar","nombre de").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.usuarios.length()").value(1))
                .andExpect(jsonPath("$.usuarios[0].correo").value("member@example.test"))
                .andExpect(jsonPath("$.usuarios[0].correoVerificado").value(true))
                .andExpect(jsonPath("$.usuarios[0].contrasenaHash").doesNotExist());
        change(admin,adminId,true).andExpect(status().isConflict());
        change(admin,memberId,true).andExpect(status().isNoContent());
        change(admin,memberId,true).andExpect(status().isNoContent());
        login("member@example.test", PASS,"192.0.2.11").andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuarios/me").header("Authorization",member)).andExpect(status().isUnauthorized());
        assertEquals(0,db.queryForObject("SELECT count(*) FROM sesiones_usuario WHERE id_usuario=? AND fecha_revocacion IS NULL", Integer.class, memberId));
        change(admin,memberId,false).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/usuarios/me").header("Authorization",member)).andExpect(status().isUnauthorized());
        login("member@example.test", PASS,"192.0.2.11").andExpect(status().isOk());
        assertEquals(2,db.queryForObject("SELECT count(*) FROM auditoria_administrativa WHERE id_administrador=? AND id_usuario=?", Integer.class,adminId,memberId));
    }
    @Test void pausaCincoIntentosNoRevelaCuentasNiBloqueaOtrosOrigenes() throws Exception {
        user("limited@example.test","USUARIO");
        for (var email : new String[]{"limited@example.test","missing@example.test"}) {
            for (int n=1;n<5;n++) login(email,"incorrecta","192.0.2.20").andExpect(status().isUnauthorized());
            login(email,"incorrecta","192.0.2.20").andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        }
        login("limited@example.test",PASS,"192.0.2.20").andExpect(status().isTooManyRequests());
        login("limited@example.test",PASS,"192.0.2.21").andExpect(status().isOk());
        mvc.perform(post("/api/v1/usuarios/contrasena/recuperacion/solicitar").contentType("application/json")
                .content("{\"correo\":\"limited@example.test\"}")).andExpect(status().isOk());
        db.update("UPDATE limites_acceso SET vence=now()-interval '1 second'");
        login("limited@example.test",PASS,"192.0.2.20").andExpect(status().isOk());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ADMINISTRADOR","USUARIO"})
    void cerrarSesionRevocaSusTokensPeroConservaOtraSesion(String rol) throws Exception {
        String email = "logout-" + rol.toLowerCase(java.util.Locale.ROOT) + "@example.test";
        user(email,rol);
        String path = rol.equals("ADMINISTRADOR") ? ADMIN : "/api/v1/usuarios/me";
        String first = login(email,PASS,"192.0.2.12").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String current = com.jayway.jsonpath.JsonPath.read(first,"$.refreshToken");
        String oldAccess = "Bearer " + com.jayway.jsonpath.JsonPath.read(first,"$.accessToken");
        String other = bearer(email);
        String rotated = mvc.perform(post("/api/v1/usuarios/token/refresh").contentType("application/json")
                .content("{\"refreshToken\":\""+current+"\"}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String latestRefresh = com.jayway.jsonpath.JsonPath.read(rotated,"$.refreshToken");
        String latestAccess = "Bearer " + com.jayway.jsonpath.JsonPath.read(rotated,"$.accessToken");
        mvc.perform(get(path).header("Authorization",oldAccess)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/usuarios/logout").contentType("application/json")
                .content("{\"refreshToken\":\""+latestRefresh+"\"}")).andExpect(status().isNoContent());
        for (String access : new String[]{oldAccess,latestAccess})
            mvc.perform(get(path).header("Authorization",access)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/usuarios/token/refresh").contentType("application/json")
                .content("{\"refreshToken\":\""+latestRefresh+"\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization",other)).andExpect(status().isOk());
        mvc.perform(get(path).header("Authorization",bearer(email))).andExpect(status().isOk());
    }
    @Test void buscaSinTildesYOrdenaGlobalmenteAntesDePaginar() throws Exception {
        user("sort-admin@example.test","ADMINISTRADOR");
        db.update("""
            WITH nuevos AS (
                INSERT INTO usuarios(id_rol,correo,correo_verificado)
                SELECT id_rol,'orden-qa-'||lpad(n::text,2,'0')||'@example.test',true
                FROM roles CROSS JOIN generate_series(1,22) AS n WHERE nombre='USUARIO'
                RETURNING id_usuario,correo
            )
            INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento)
            SELECT id_usuario, 'Ágata '||substring(correo FROM '[0-9]{2}'), DATE '1990-01-01' FROM nuevos
            """);
        String admin = bearer("sort-admin@example.test");
        mvc.perform(get(ADMIN).param("buscar","aGAtA").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(22))
                .andExpect(jsonPath("$.usuarios[0].nombre").value("Ágata 01"))
                .andExpect(jsonPath("$.usuarios[19].nombre").value("Ágata 20"))
                .andExpect(jsonPath("$.hayMas").value(true));
        mvc.perform(get(ADMIN).param("buscar","ÁGATA").param("pagina","1").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(22))
                .andExpect(jsonPath("$.usuarios[0].nombre").value("Ágata 21"))
                .andExpect(jsonPath("$.usuarios[1].nombre").value("Ágata 22"))
                .andExpect(jsonPath("$.hayMas").value(false));
        mvc.perform(get(ADMIN).param("buscar","ORDEN-QA-22").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
    }
    @Test void ayudaPersisteSinDuplicarYRegistroPublicoConservaRol() throws Exception {
        var body = "{\"correo\":\"help@example.test\",\"descripcion\":\"No puedo entrar.\"}";
        for (int n=0;n<2;n++) mvc.perform(post("/api/v1/ayuda").contentType("application/json").content(body)).andExpect(status().isNoContent());
        assertEquals(1,db.queryForObject("SELECT count(*) FROM solicitudes_ayuda WHERE correo='help@example.test'", Integer.class));
        mvc.perform(post("/api/v1/usuarios/registro").contentType("application/json")
                .content("{\"correo\":\"registered@example.test\",\"contrasena\":\""+PASS+"\",\"rol\":\"ADMINISTRADOR\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.rol").value("USUARIO"));
    }
    @Test @org.springframework.transaction.annotation.Transactional
    void solicitudesDeAyudaProtegidasConHistorialYNotas() throws Exception {
        long actor = user("help-admin@example.test","ADMINISTRADOR");
        user("help-member@example.test","USUARIO");
        String admin = bearer("help-admin@example.test"), member = bearer("help-member@example.test");
        String route = "/api/v1/admin/ayuda";
        long id = db.queryForObject("""
            INSERT INTO solicitudes_ayuda(correo,descripcion,fecha)
            VALUES ('qa-help@example.test','<script>alert(1)</script> solicitud ágil',now()+interval '1 minute') RETURNING id
            """,Long.class);
        db.update("""
            INSERT INTO solicitudes_ayuda(correo,descripcion)
            SELECT 'qa-help-'||n||'@example.test','solicitud ágil' FROM generate_series(1,21) n
            """);
        mvc.perform(get(route)).andExpect(status().isUnauthorized());
        mvc.perform(get(route+"/"+id).header("Authorization",member)).andExpect(status().isForbidden());
        mvc.perform(post(route+"/"+id+"/notas").header("Authorization",member).contentType("application/json")
                .content("{\"nota\":\"Bloqueada\"}")).andExpect(status().isForbidden());
        mvc.perform(get(route).param("buscar","SOLICITUD ÁGIL").param("estado","PENDIENTE").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.hayMas").value(true))
                .andExpect(jsonPath("$.solicitudes[0].id").value((int) id));
        mvc.perform(get(route).param("buscar","qa-help").param("pagina","1").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.solicitudes.length()").value(2));
        mvc.perform(post(route+"/"+id+"/notas").header("Authorization",admin).contentType("application/json")
                .content("{\"nota\":\"  Revisión interna  \"}")).andExpect(status().isNoContent());
        String[] states = {"PENDIENTE","EN_REVISION","RESUELTA"};
        for (int n=0;n<2;n++) mvc.perform(patch(route+"/"+id+"/estado").header("Authorization",admin)
                .contentType("application/json").content("""
                {"anterior":"%s","nuevo":"%s"}
                """.formatted(states[n],states[n+1]))).andExpect(status().isNoContent());
        mvc.perform(patch(route+"/"+id+"/estado").header("Authorization",admin).contentType("application/json")
                .content("{\"anterior\":\"PENDIENTE\",\"nuevo\":\"RESUELTA\"}")).andExpect(status().isConflict());
        mvc.perform(get(route+"/"+id).header("Authorization",admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.solicitud.estado").value("RESUELTA"))
                .andExpect(jsonPath("$.solicitud.descripcion").value("<script>alert(1)</script> solicitud ágil"))
                .andExpect(jsonPath("$.historial.length()").value(3))
                .andExpect(jsonPath("$.historial[0].administrador").value((int) actor))
                .andExpect(jsonPath("$.historial[2].nota").value("Revisión interna"));
        mvc.perform(get(route).param("estado","RESUELTA").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.conteos.resueltas").value(1));
    }
    @Test @org.springframework.transaction.annotation.Transactional
    void dashboardAgregaDatosRealesYExcluyeCanceladosYErrores() throws Exception {
        long adminId = user("overview-admin@example.test","ADMINISTRADOR");
        long memberId = user("overview-member@example.test","USUARIO");
        String admin = bearer("overview-admin@example.test"), member = bearer("overview-member@example.test");
        db.update("""
            INSERT INTO sesiones_entrenamiento(id_usuario,estado,hora_inicio,hora_fin)
            VALUES (?,'COMPLETADO',now()-interval '5 minutes',now()-interval '1 minute'),
                   (?,'CANCELADO',now()-interval '10 minutes',now()-interval '2 minutes')
            """,memberId,memberId);
        String fechaCierre = db.queryForObject("""
            SELECT (hora_fin AT TIME ZONE 'UTC')::date::text
            FROM sesiones_entrenamiento WHERE id_usuario=? AND estado='COMPLETADO'
            """, String.class, memberId);
        long generated = db.queryForObject("INSERT INTO rutinas(id_usuario,nombre) VALUES (?,'Guardada desde propuesta') RETURNING id_rutina",Long.class,memberId);
        db.update("INSERT INTO rutinas(id_usuario,nombre) VALUES (?,'Manual de prueba')",memberId);
        db.update("""
            INSERT INTO solicitudes_rutina_ia(id_usuario,datos_entrada,resultado_generado,estado,fecha_finalizacion,decision_usuario,id_rutina_guardada)
            VALUES (?,'{}','{}','GENERADA',now(),'GUARDADA',?), (?,'{}','{}','GENERADA',now(),null,null),
                   (?,'{}',null,'ERROR',now(),null,null)
            """,memberId,generated,memberId,memberId);
        String route = "/api/v1/admin/dashboard";
        mvc.perform(get(route)).andExpect(status().isUnauthorized());
        mvc.perform(get(route).header("Authorization",member)).andExpect(status().isForbidden());
        mvc.perform(get(route).param("periodo","invalid").header("Authorization",admin)).andExpect(status().isBadRequest());
        mvc.perform(get(route).param("periodo","30d").param("zona","UTC").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.usuarios").value(db.queryForObject("SELECT count(*) FROM usuarios",Integer.class)))
                .andExpect(jsonPath("$.entrenamientos").value(1)).andExpect(jsonPath("$.propuestas").value(2))
                .andExpect(jsonPath("$.rutinasManuales").value(1)).andExpect(jsonPath("$.rutinasIa").value(1))
                .andExpect(jsonPath("$.serie.length()").value(30)).andExpect(jsonPath("$.serie[0].registros").value(0))
                .andExpect(jsonPath("$.serie[?(@.fecha == '%s')].entrenamientos", fechaCierre)
                        .value(org.hamcrest.Matchers.contains(1)));
        mvc.perform(get(route).header("Authorization",admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.serie.length()").value(6));
        mvc.perform(get(route).param("periodo","12m").header("Authorization",admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.serie.length()").value(12));
    }
}
