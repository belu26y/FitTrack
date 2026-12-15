# Comparativa inicial y actual

**Observación atendida**. Mostrar una comparación visible entre el estado inicial y el progreso individual. Ruta: Progreso → Todo el tiempo → Resultados por ejercicio.

`ProgressView.vue` conserva el filtro de grupo muscular y el selector por ejercicio realizado. Al expandir un resultado, `HistoricalExerciseComparison.vue` permite elegir métrica y muestra fechas, valores, series, máximo de repeticiones por serie, diferencia absoluta y porcentaje cuando corresponde. Reutiliza `MetricChart.vue` con datos tabulares accesibles. `GET /api/v1/progreso/dashboard?periodo=HISTORICO&ejercicio=…` agrega `comparacionHistorica` a la respuesta existente. `ComparacionHistorica.resumir` calcula el resultado y `EntrenamientoRepository.comparacionHistorica` selecciona los registros. Las respuestas para intervalos de día, semana y mes conservan su alcance original.

Se inspeccionaron la evolución por ejercicio, el mapa muscular, el historial de entrenamientos, las comparaciones por período, los indicadores, las tendencias, los récords personales y las notificaciones. El panel sigue usando la vista existente y conserva las ilustraciones musculares y las rutas actuales. El gráfico de evolución, peso corporal, calendario de constancia, historial y récords siguen accesibles. La interfaz usa el tema de FITTRACK y los archivos de idioma ES/EN. El récord personal puede ser superior al valor de la sesión actual.

La evidencia visual usa el frontend compilado en Chrome con respuestas ficticias reproducibles. PostgreSQL se valida aparte mediante pruebas Spring que llaman el endpoint con sesiones de prueba. Consulte `METODOLOGIA-COMPARABILIDAD.md` y `RESULTADOS-PRUEBAS.md`.

