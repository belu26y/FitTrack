package com.fittrack.backend.notificaciones;

import java.time.*;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RecordatorioRecuperacion {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger(RecordatorioRecuperacion.class);
    private static final String TITULO = "¡Recuerda recuperarte! 💜";
    private static final String MENSAJE = "¡Llevas 3 días consecutivos entrenando! Recuerda incluir momentos de descanso y recuperación durante tu semana. Escucha a tu cuerpo y organiza tus próximas sesiones según tu disponibilidad.";

    public record EntrenamientoCompletado(long usuario,long sesion) {}
    private record Cierre(LocalDate fecha,String zona,Instant inicio,Instant confirmado) {}
    private final JdbcTemplate db;
    private final TransactionTemplate transaccion;

    public RecordatorioRecuperacion(JdbcTemplate db,PlatformTransactionManager gestor) {
        this.db=db;
        transaccion=new TransactionTemplate(gestor);
        transaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener
    public void alCompletar(EntrenamientoCompletado evento) {
        try {
            transaccion.executeWithoutResult(status -> guardar(evento));
        } catch(RuntimeException error) {
            // The training transaction has already committed. Do not fail the close response.
            LOG.warn("No se pudo guardar un recordatorio de recuperación ({})",error.getClass().getSimpleName());
        }
    }

    private void guardar(EntrenamientoCompletado evento) {
        // Serialize overlapping streak checks for the same owner, including corrected history.
        if(db.queryForList("SELECT id_usuario FROM usuarios WHERE id_usuario=? FOR UPDATE",Long.class,evento.usuario()).isEmpty()) return;
        var cierre = db.query("""
            SELECT fecha_entrenamiento,zona_entrenamiento,hora_inicio,fecha_actualizacion
            FROM sesiones_entrenamiento WHERE id_usuario=? AND id_sesion=? AND estado='COMPLETADO'
            """,(r,i) -> new Cierre(r.getObject(1,LocalDate.class),r.getString(2),
                r.getObject(3,OffsetDateTime.class).toInstant(),r.getObject(4,OffsetDateTime.class).toInstant()),
                evento.usuario(),evento.sesion()).stream().findFirst();
        if(cierre.isEmpty()) return;
        var c = cierre.get();
        if(!vigente(c.fecha(),c.zona(),c.inicio(),c.confirmado())) return;
        var inicio = c.fecha().minusDays(2);
        db.update("""
            INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje,canal,inicio_racha_recuperacion)
            SELECT ?, 'RECORDATORIO', ?, ?, 'WEB', ?
            WHERE COALESCE((SELECT recuperacion FROM preferencias_notificaciones_web WHERE id_usuario=?),true)
              AND (SELECT count(DISTINCT fecha_entrenamiento) FROM sesiones_entrenamiento
                   WHERE id_usuario=? AND estado='COMPLETADO' AND fecha_entrenamiento BETWEEN ? AND ?) = 3
              AND NOT EXISTS (SELECT 1 FROM sesiones_entrenamiento
                   WHERE id_usuario=? AND estado='COMPLETADO'
                   AND (fecha_entrenamiento=? OR fecha_entrenamiento>?))
              AND NOT EXISTS (SELECT 1 FROM notificaciones WHERE id_usuario=?
                   AND inicio_racha_recuperacion BETWEEN ? AND ?)
            ON CONFLICT (id_usuario,inicio_racha_recuperacion) WHERE inicio_racha_recuperacion IS NOT NULL DO NOTHING
            """,evento.usuario(),TITULO,MENSAJE,inicio,evento.usuario(),evento.usuario(),inicio,c.fecha(),
                evento.usuario(),inicio.minusDays(1),c.fecha(),evento.usuario(),inicio.minusDays(2),c.fecha());
    }

    static boolean vigente(LocalDate fecha,String zona,Instant inicio,Instant confirmado) {
        // Legacy rows without a stored zone can contribute historical days, but cannot trigger an alert.
        if(zona==null || confirmado.isBefore(inicio)) return false;
        try {
            var reloj = ZoneId.of(zona);
            var diaConfirmacion = confirmado.atZone(reloj).toLocalDate();
            return fecha.equals(inicio.atZone(reloj).toLocalDate())
                    && (fecha.equals(diaConfirmacion) || fecha.plusDays(1).equals(diaConfirmacion)
                        && Duration.between(inicio,confirmado).compareTo(Duration.ofHours(24))<0);
        } catch(DateTimeException e) {
            return false;
        }
    }
}
