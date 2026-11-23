package com.fittrack.backend.entrenamiento;

import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="FITTRACK_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:55438/postgres")
class PreferenciasMigrationTests {
    @Test void v19PreservaTodosLosDatosPreviosYNoAsignaPreferencias() throws Exception {
        String url=System.getenv("FITTRACK_TEST_DB_URL"), user=System.getenv("FITTRACK_TEST_DB_USER"), password=System.getenv("FITTRACK_DB_PASSWORD");
        String schema="preferencias_test_"+UUID.randomUUID().toString().replace("-","");
        try(var connection=DriverManager.getConnection(url,user,password);var statement=connection.createStatement()) {
            try {
                Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("18").load().migrate();
                statement.execute("SET search_path TO "+schema);
                statement.execute("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) SELECT id_rol,'demo-preservada@example.test','HASH-FICTICIO-SIN-CAMBIOS',true FROM roles WHERE nombre='USUARIO'");
                statement.execute("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento,genero) SELECT id_usuario,'Histórica','1980-01-01',null FROM usuarios WHERE correo='demo-preservada@example.test'");
                var before=snapshot(connection,schema);
                var migration=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("19").load();
                assertEquals(1,migration.migrate().migrationsExecuted);
                migration.validate();
                assertEquals(0,migration.migrate().migrationsExecuted);
                var after=snapshot(connection,schema);
                for(var entry:before.entrySet())assertEquals(entry.getValue(),after.get(entry.getKey()),entry.getKey());
                assertEquals("[]",after.get("preferencias_entrenamiento_web"));
                var v20=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("20").load();
                assertEquals(1,v20.migrate().migrationsExecuted);v20.validate();
                var finalState=snapshot(connection,schema);
                for(var entry:after.entrySet())assertEquals(entry.getValue(),finalState.get(entry.getKey()),entry.getKey());
                assertEquals("[]",finalState.get("evaluacion_entrenamiento_web"));
                assertEquals("[]",finalState.get("ejercicios_variantes"));
                assertEquals(0,v20.migrate().migrationsExecuted);
                statement.execute("""
                    INSERT INTO sesiones_entrenamiento(id_usuario,fecha_entrenamiento,hora_inicio,estado,nombre_rutina_snapshot)
                    SELECT id_usuario,CURRENT_DATE,CURRENT_TIMESTAMP,'EN_PROGRESO','Legado'
                    FROM usuarios WHERE correo='demo-preservada@example.test'
                    """);
                statement.execute("""
                    INSERT INTO sesion_ejercicios(id_sesion,id_ejercicio_realizado,orden_ejercicio,nombre_realizado_snapshot,series_programadas)
                    SELECT s.id_sesion,e.id_ejercicio,1,e.nombre,2 FROM sesiones_entrenamiento s
                    CROSS JOIN ejercicios e WHERE e.codigo='FT001' AND s.nombre_rutina_snapshot='Legado'
                    """);
                statement.execute("""
                    INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,repeticiones,carga,unidad_carga,carga_kg_normalizada)
                    SELECT id_sesion_ejercicio,1,8,100,'LB',45.36 FROM sesion_ejercicios
                    """);
                var previoV21=snapshot(connection,schema);
                var v21=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("21").load();
                assertEquals(1,v21.migrate().migrationsExecuted);
                v21.validate();
                assertEquals(0,v21.migrate().migrationsExecuted);
                var posteriorV21=snapshot(connection,schema);
                for(var entry:previoV21.entrySet()) assertEquals(entry.getValue(),posteriorV21.get(entry.getKey()),entry.getKey());
                assertEquals("[]",posteriorV21.get("configuraciones_carga_serie"));
                var v22=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("22").load();
                assertEquals(1,v22.migrate().migrationsExecuted);
                v22.validate();
                assertEquals(0,v22.migrate().migrationsExecuted);
                assertEquals(posteriorV21,snapshot(connection,schema));
                statement.execute("""
                    INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje,leida,fecha_lectura)
                    SELECT id_usuario,'SISTEMA','Aviso legado','Aviso legado',true,CURRENT_TIMESTAMP
                    FROM usuarios WHERE correo='demo-preservada@example.test'
                    """);
                var previoV23=snapshot(connection,schema);
                var v23=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("23").load();
                assertEquals(1,v23.migrate().migrationsExecuted);
                v23.validate();
                assertEquals(0,v23.migrate().migrationsExecuted);
                var posteriorV23=snapshot(connection,schema);
                for(var entry:previoV23.entrySet()) assertEquals(entry.getValue(),posteriorV23.get(entry.getKey()),entry.getKey());
                assertEquals("[]",posteriorV23.get("preferencias_notificaciones_web"));
                try(var rows=statement.executeQuery("""
                    SELECT (SELECT bool_and(zona_entrenamiento IS NULL) FROM sesiones_entrenamiento),
                        (SELECT bool_and(inicio_racha_recuperacion IS NULL) FROM notificaciones)
                    """)) {
                    assertTrue(rows.next());
                    assertTrue(rows.getBoolean(1));
                    assertTrue(rows.getBoolean(2));
                }
                var previoV24=snapshot(connection,schema);
                var v24=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("24").load();
                assertEquals(1,v24.migrate().migrationsExecuted);v24.validate();
                assertEquals(0,v24.migrate().migrationsExecuted);
                assertEquals(previoV24,snapshot(connection,schema));
                try(var rows=statement.executeQuery("SELECT count(*),count(rir) FROM series_entrenamiento")) {
                    assertTrue(rows.next());assertEquals(1,rows.getInt(1));assertEquals(0,rows.getInt(2));
                }
                try(var rows=statement.executeQuery("SELECT count(*),bool_and(success) FROM flyway_schema_history WHERE version IS NOT NULL")) {
                    assertTrue(rows.next());assertEquals(24,rows.getInt(1));assertTrue(rows.getBoolean(2));
                }
                assertThrows(SQLException.class,()->statement.execute("INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,id_equipamiento,identificacion,ajuste) SELECT u.id_usuario,e.id_ejercicio,q.id_equipamiento,NULL,'INCOMPATIBLE' FROM usuarios u CROSS JOIN ejercicios e CROSS JOIN equipamientos q LIMIT 1"));
                var v25=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("25").load();
                assertEquals(1,v25.migrate().migrationsExecuted);
                v25.validate();
                var posteriorV25=snapshot(connection,schema);
                assertEquals("[]",posteriorV25.remove("ajustes_ergonomicos_equipo"));
                previoV24.keySet().forEach(tabla->assertEquals(previoV24.get(tabla),posteriorV25.get(tabla),tabla));
                assertEquals(previoV24.keySet(),posteriorV25.keySet());
                var v26=Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).target("26").load();
                assertEquals(1,v26.migrate().migrationsExecuted);
                v26.validate();
                var posteriorV26=snapshot(connection,schema);
                assertTrue(posteriorV26.remove("ajustes_ergonomicos_equipo").contains("force usa compact leg press & hack squat 2026"));
                previoV24.keySet().forEach(tabla->assertEquals(previoV24.get(tabla),posteriorV26.get(tabla),tabla));
                assertEquals(previoV24.keySet(),posteriorV26.keySet());


            } finally {
                if(!schema.matches("preferencias_test_[a-f0-9]{32}"))throw new IllegalStateException("Unsafe schema");
                statement.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");
            }
        }
    }
    private Map<String,String> snapshot(Connection connection,String schema) throws SQLException {
        var names=new ArrayList<String>();
        try(var query=connection.prepareStatement("SELECT tablename FROM pg_tables WHERE schemaname=? AND tablename<>'flyway_schema_history' ORDER BY tablename")) {
            query.setString(1,schema);
            try(var rows=query.executeQuery()){while(rows.next())names.add(rows.getString(1));}
        }
        var result=new TreeMap<String,String>();
        for(String name:names) {
            if(!name.matches("[a-z_]+"))throw new IllegalStateException("Unexpected table");
            String valores=switch(name) {
                case "series_entrenamiento" -> "(to_jsonb(t)-'rir')";
                case "sesiones_entrenamiento" -> "(to_jsonb(t)-'zona_entrenamiento')";
                case "notificaciones" -> "(to_jsonb(t)-'inicio_racha_recuperacion')";
                default -> "to_jsonb(t)";
            };
            try(var query=connection.createStatement();var rows=query.executeQuery("SELECT coalesce(jsonb_agg("+valores+" ORDER BY "+valores+"::text),'[]'::jsonb)::text FROM "+schema+"."+name+" t")) {
                rows.next();result.put(name,rows.getString(1));
            }
        }
        return result;
    }
}
