package com.fittrack.backend.usuarios;

import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named = "FITTRACK_ROTAR_DEMOS", matches = "true")
class RotarContrasenasDemoTest {
    @Test void rotar() throws Exception {
        String password = System.getenv("FITTRACK_DEMO_PASSWORD");
        String dbPassword = System.getenv("FITTRACK_DB_PASSWORD");
        if (password == null || password.isBlank() || password.length() > 256
                || dbPassword == null || dbPassword.isBlank()) {
            throw new IllegalStateException("Falta una credencial válida en el entorno.");
        }
        var encoder = new PasswordConfig().passwordEncoder();
        try (var db = DriverManager.getConnection(
                System.getenv().getOrDefault("FITTRACK_DB_URL", "jdbc:postgresql://localhost:5432/fittrack"),
                System.getenv().getOrDefault("FITTRACK_DB_USER", "fittrack_app"), dbPassword)) {
            db.setAutoCommit(false);
            try (var select = db.prepareStatement("""
                    select id_usuario from public.usuarios where lower(correo) like ?
                    order by id_usuario for update
                    """);
                 var update = db.prepareStatement("""
                    update public.usuarios set contrasena_hash=? where id_usuario=? and lower(correo) like ?
                    """)) {
                String suffix = "%@fittrack-demo.test";
                select.setString(1, suffix);
                var ids = new java.util.ArrayList<Long>();
                try (var rows = select.executeQuery()) {
                    while (rows.next()) ids.add(rows.getLong(1));
                }
                System.out.println("Usuarios encontrados: " + ids.size());
                if (ids.size() != 10) throw new IllegalStateException("Se esperaban exactamente 10 usuarios demo.");
                int updated = 0;
                for (long id : ids) {
                    String hash = encoder.encode(password);
                    if (!encoder.matches(password, hash)) throw new IllegalStateException("Falló la comprobación del encoder.");
                    update.setString(1, hash);
                    update.setLong(2, id);
                    update.setString(3, suffix);
                    updated += update.executeUpdate();
                }
                if (updated != ids.size()) throw new IllegalStateException("Cantidad de actualización inesperada.");
                db.commit();
                System.out.println("Usuarios actualizados: " + updated);
            } catch (Exception failure) {
                db.rollback();
                throw failure;
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("Falló la operación PostgreSQL. SQLSTATE: " + failure.getSQLState());
        }
    }
}
