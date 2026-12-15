# Personalización por ejercicio

**Implementado.** La jornada automática devuelve `explicacionesEjercicios`, un mapa de IDs finales a motivos breves. Los motivos se construyen en `RutinaIaController.construirJornada` a partir de selección, trazas de votos y dosis efectivamente utilizados. Se guarda el mapa en la misma traza de solicitud. No se añaden series privadas ni probabilidades al mapa. La salida FastAPI, el contrato manual, el clasificador y su modelo permanecen intactos.

| Fuente comprobable | Mensaje o uso |
|---|---|
| Filtro de elegibilidad | Nivel y grupos coincidentes; equipo solo cuando se aplicó disponibilidad declarada |
| Evaluación | Declaración o variante cuando el candidato lleva preferencia |
| Predicción RF | Se menciona prioridad de objetivo y nivel solo cuando la traza de ese ejercicio muestra votos |
| Dosificación | Inicio gradual, ejercicio no probado, exposición reciente o evidencia comparable cuando se activó la regla |
| Historial insuficiente | Se explica el punto de partida, sin requerir que la persona entrene antes para utilizar la IA |

Vue muestra el bloque expandible en `GenerateIaView.vue`. Mantiene el detalle de dosis y oculta motivos históricos de una ficha si se editan sus series, repeticiones o descanso. Flutter muestra el mismo mapa expandible en `ai_routine_screen.dart` y localiza los códigos conocidos. Ambos clientes toleran respuestas anteriores sin el campo. El perfil obligatorio, objetivo único, edición, sustitución, planificación y referencias ergonómicas siguen en sus flujos existentes.

**Evaluado.** `contrafactuales.py` guarda candidatos, ranking, votos, selección, grupos, series, reps, descansos y tiempo de controles FastAPI. Principiante/intermedio varía el voto de un candidato común de pecho E049 de prioridad 2 a 1. La regla de dosis pasa de dos a tres series, conserva 8–12 reps y 60 s. Dos candidatos idénticos 501/502 conservan votos; una preferencia contextual cambia el orden a 502/501. Retirar 501 deja solo 502. Repetir las mismas condiciones devuelve el mismo resultado. En PostgreSQL de pruebas, cambiar equipo disponible excluyó ejercicios con equipo externo, una sesión ajena no modificó selección ni motivos, y añadir historial propio bajo el plan de prueba cambió grupos y activó trabajo reciente. Pruebas por componente verificaron disponibilidad, historial comparable, inicio gradual, restricciones, experiencia y diferencias antropométricas pertinentes. La matriz indica dónde la evidencia es unitaria y dónde se usa el flujo real. La comparación antes/después del cambio de producto añade motivos a la salida, con ranking y dosificación existentes; los contrafactuales A/B miden factores del generador y no se presentan como una comparación de binarios anterior y posterior.

**Decisión.** Los controles no demostraron una deficiencia que justifique cambiar la selección, asignar carga ni modificar reglas físicas. El historial relevante condiciona selección y dosis en Spring, con las restricciones vigentes de equipo, referencia corporal, compatibilidad y disponibilidad. Las tendencias específicas de progreso siguen disponibles como retroalimentación, sin convertirse en una orden de subir kg o volumen. Peso y talla conservan sus usos funcional/ergonómico actuales. Los controles con perfiles equivalentes conservan resultados. La explicación responde a la observación de ayuda específica, mientras que el beneficio individual y la suficiencia externa de datos siguen pendientes de evaluación independiente.

**Cambios.** Spring `RutinaIaController.java` y comprobación `FinalPostgresTests.java`. Web `api/training.ts`, `GenerateIaView.vue`, localización ES/EN. Android `ai_routine_screen.dart`, ARB ES/EN y prueba `progress_ai_test.dart`. El punto de control de la etapa 3 es `0956f4f`. Los cambios de la etapa 4 están en la rama local `codex/postdefensa-etapa-04`.

