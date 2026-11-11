# Jornada orientativa sin filtro de equipo

Vue carga objetivos activos y grupos de PostgreSQL. Sugiere los objetivos del perfil y permite cambiarlos para esta jornada, sin guardar esos cambios en el perfil. El nivel viene del perfil. Los días semanales solo dan contexto. Los endpoints anteriores siguen disponibles.

Vue llama a `POST /api/v1/rutinas/propuestas-ia/jornada` con `objetivos: number[]`, `grupos: number[]` y `minutos`. Spring resuelve IDs activos y envía el nivel, los códigos, la duración y candidatos del catálogo de sistema a `POST /api/v1/rutinas/jornada`. La traza guarda IDs elegidos, categorías, nivel, tiempo, hash, versión de reglas, respuesta y decisión. No se registra una preferencia de equipo. Spring valida que los ejercicios devueltos sean del catálogo enviado, sin duplicados, compatibles con los grupos y dentro del presupuesto.

Tras actualizar el código, reinicia Spring y FastAPI juntos. Comprueba que el OpenAPI de FastAPI expone `/api/v1/rutinas/jornada`; salud 200 por sí sola no verifica que el proceso esté actualizado. Spring permite el despacho interno de errores para conservar 400, 404 o 500 sin convertirlos en 401. Una solicitud directa sin Bearer a una ruta protegida sigue devolviendo 401.

Hipertrofia y fuerza se evalúan con sus etiquetas del Random Forest. El artefacto también admite resistencia muscular, que no equivale a un objetivo activo distinto. Perder peso, mejorar condición y mantener actividad usan una jornada general de 10–15 repeticiones y descanso moderado. No se presentan como etiquetas del modelo ni como prescripciones para perder peso. En una selección mixta, se promedian las prioridades y puntuaciones de los objetivos directamente representados. Para dosificación, fuerza precede a hipertrofia y luego a las reglas generales.

Cada ejercicio vinculado usa sus atributos reales del Dataset 1: tipo, dificultad, patrón, modalidad, lateralidad y estabilidad. La pertenencia muscular y el nivel permitido se validan contra el catálogo activo. Se asigna primero cobertura a grupos sin representación, con crédito de 1 para el músculo principal y 0,5 para secundarios. Después se prefieren vínculos con Dataset 1, prioridades ALTA, MEDIA y BAJA, menor cobertura y patrones nuevos entre candidatos comparables. BAJA no permite saltarse el nivel o el grupo. Ejercicios de sistema no vinculados solo participan por reglas si tienen dificultad y relación muscular registradas. No se inventan códigos de Dataset 1.

Se estiman 5 minutos iniciales, 4 segundos por repetición al extremo superior del rango, descanso entre series y 90 segundos por ejercicio para transición. Se usan 2 series para principiantes o sesiones de hasta 30 min y 3 en los demás casos. Descanso de fuerza: 120 s por debajo de 60 min, 150 s desde 60 min. Para las demás estrategias: 60 y 90 s. El máximo es el menor entre 7 ejercicios para principiantes o 10 para los demás, `1 + minutos // 12` y los ejercicios que caben en el presupuesto. No se rellena el tiempo si faltan candidatos.

## Evidencia local

`25_verificar_jornada.py` ejecuta una matriz HTTP real y descarta las propuestas. Los 13 grupos generaron al menos un ejercicio. Aductores y abductores: 1/4 por reglas; antebrazos: 4/4 por reglas, sin etiqueta entrenada. Los otros 10 grupos generaron 4/4 con participación del modelo a 45 min. Los cinco objetivos activos generaron 4/4: dos con modelo y tres con reglas.

Hipertrofia, pecho y espalda: 30, 45, 60, 75, 90 y 120 min produjeron 3, 4, 6, 7, 8 y 10 ejercicios. Los tiempos estimados fueron 18, 29, 47, 54, 61 y 74 min, respectivamente. Estos tiempos son estimaciones, no una prescripción.

Chrome con Camila: hipertrofia, espalda y bíceps, 60 min; se editó el nombre y se confirmó el descarte. Fuerza, pecho y tríceps, 90 min, también se generó y descartó. Ninguno seleccionó equipo.
