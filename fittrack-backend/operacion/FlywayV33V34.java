import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;

// Ejecutar con Java en modo de archivo fuente. Las credenciales se toman del entorno.
class FlywayV33V34 {
    public static void main(String[] args) {
        if (args.length != 1 || !List.of("revisar", "migrar").contains(args[0])) {
            throw new IllegalArgumentException("Indica revisar o migrar.");
        }
        String url = requerido("FITTRACK_MIGRACION_URL");
        if (!url.matches("jdbc:postgresql://[a-z0-9.-]+\\.neon\\.tech:5432/neondb\\?sslmode=verify-full&sslfactory=org\\.postgresql\\.ssl\\.DefaultJavaSSLFactory")
                || url.contains("-pooler.")) {
            throw new IllegalArgumentException("Usa el endpoint directo de Neon, neondb y TLS verify-full.");
        }
        var configuracion = Flyway.configure()
                .dataSource(url, requerido("FITTRACK_MIGRACION_USUARIO"), requerido("FITTRACK_MIGRACION_CLAVE"))
                .locations("filesystem:src/main/resources/db/migration").schemas("public")
                .target("34").cleanDisabled(true).baselineOnMigrate(false).outOfOrder(false);
        var flyway = configuracion.ignoreMigrationPatterns("*:pending").load();
        flyway.validate();
        var historial = Arrays.asList(flyway.info().all());
        var aplicadas = historial.stream().filter(m -> m.getState() == MigrationState.SUCCESS)
                .map(m -> m.getVersion().getVersion()).toList();
        var pendientes = historial.stream().filter(m -> m.getState() == MigrationState.PENDING)
                .map(m -> m.getVersion().getVersion()).toList();
        if (!aplicadas.equals(IntStream.rangeClosed(1, 32).mapToObj(Integer::toString).toList())
                || !pendientes.equals(List.of("33", "34"))) {
            throw new IllegalStateException("El historial o las pendientes difieren del tramo autorizado.");
        }
        System.out.println("V1–V32 validadas. Pendientes: V33 y V34.");
        if ("migrar".equals(args[0])) {
            if (flyway.migrate().migrationsExecuted != 2) {
                throw new IllegalStateException("Número de migraciones ejecutadas inesperado. Revisar el historial.");
            }
            configuracion.ignoreMigrationPatterns(new String[0]).load().validate();
            System.out.println("V33 y V34 aplicadas y validadas.");
        }
    }

    private static String requerido(String nombre) {
        String valor = System.getenv(nombre);
        if (valor == null || valor.isBlank()) throw new IllegalArgumentException("Falta " + nombre);
        return valor;
    }
}
