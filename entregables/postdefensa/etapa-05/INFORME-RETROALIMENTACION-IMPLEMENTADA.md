# Retroalimentación implementada

Etapa 5 local en `codex/postdefensa-etapa-05`. Se preservó la etapa 4 en `68f8234`, con la etapa 3 en `0956f4f`. La migración aditiva `V36__experiencias_recomendaciones_ia.sql` se ejecutó en un clúster local desechable. El dataset de recomendación y el modelo productivo conservan sus hashes. No se desplegó ni se reentrenó.

## Eventos y funcionamiento

| Evento | Evidencia |
|---|---|
| Propuesta generada | `solicitudes_rutina_ia.resultado_generado`, ejercicios originales, hora de generación, hash del modelo y hash del workbook comunicado por FastAPI |
| Aceptación o descarte | `decision_usuario`, `decision_en`, FK de rutina guardada y snapshot de IDs/series/repeticiones/descanso al aceptar |
| Cambios en rutina | Comparar propuesta, snapshot aceptado y ficha planificada de sesión. Cambios de serie, reps y descanso quedan observables. Conservados, ausentes y añadidos se identifican por ID |
| Inicio | `EntrenamientoRepository.start` conserva la FK `id_solicitud_ia` al crear la sesión, además de fecha/hora, rutina y ejercicios planificados |
| Ejecución y cierre | `sesion_ejercicios` conserva ID planificado/realizado y sustitución durante la sesión. Series registradas y fechas de inicio y finalización provienen del historial existente |
| Opinión | La sesión ya completada habilita un formulario Android voluntario. La valoración general de 1–5 y las opciones por ejercicio se guardan aparte. Omitir no escribe una evaluación |
| Revisión | Admin consulta solo experiencias con permiso vigente y puede marcar revisada, aceptada para dataset o excluida según la rúbrica. La decisión se registra por ejercicio |

La API de evaluación es de titularidad estricta y el guardado es idempotente por sesión. El formulario usa una llamada independiente después del cierre; un error permite reintentar sin invalidar el entrenamiento. Las rutas de revisión están bajo la protección de `/api/v1/admin/**` para ADMINISTRADOR. Las opciones disponibles y los estados se validan en backend y base. La sesión manual no ofrece evaluación de IA. La persona puede informar una sustitución evaluando el ejercicio originalmente propuesto y viendo el nombre realizado cuando el vínculo existe.

Los vínculos se crean hacia adelante, sin rellenar sesiones antiguas. Una edición anterior al inicio permite observar que un ID desapareció y otro se añadió. No se afirma emparejamiento uno a uno para esa modificación si no hay evidencia explícita. El snapshot al iniciar refleja la rutina en ese momento. No se inventa una historia de todas sus ediciones intermedias. La versión de workbook se toma del archivo realmente cargado por FastAPI. Para exportar se exige la pareja modelo/workbook verificada de esta etapa y un solo vector de inferencia exacto. Los generadores sin esa traza pueden archivarse como experiencia operativa y quedan fuera del delta supervisado.

## Estado de la observación del tribunal

Quedó implementado el mecanismo de captura, revisión y exportación local de experiencias. El flujo aprobado con fixtures produjo una fila candidata MEDIA de demostración. Se incorporaron **cero experiencias reales autorizadas y revisadas** a esta entrega y **cero ejemplos nuevos válidos para Random Forest con procedencia real**. No se consultaron registros de producción. Falta ejecutar el piloto con autorización y evaluación independiente antes de sostener que el feedback mejora recomendaciones. La dominada pronada avanzada y sus confusiones BAJA→MEDIA siguen prioritarias para revisión, sin modificar sus etiquetas.

## Archivos

Spring: `ExperienciaIaController.java`, `EntrenamientoRepository.java`, `RutinaIaController.java`, `MlRoutineResponse.java`, V36 y `FinalPostgresTests.java`. FastAPI: `generador_reutilizable.py` y `jornada.py`, para procedencia y traza, con ranking intacto. Web: `AdminView.vue`, `AdminIaExperiences.vue` y prueba de navegación. Android: `experience_feedback.dart`, integración en `workout_screen.dart`, revocación en `profile_screen.dart` y prueba de widget. Experimentos: scripts, fixtures, manifiestos, pruebas y evidencias en esta carpeta.
