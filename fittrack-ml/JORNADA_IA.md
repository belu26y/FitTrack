# Jornadas orientativas de FITTRACK

## Contrato anterior con grupos explícitos

En el flujo anterior, Vue cargaba objetivos activos y grupos de PostgreSQL. Sugiere los objetivos del perfil y permite cambiarlos para esta jornada, sin guardar esos cambios en el perfil. El nivel viene del perfil. Los días semanales solo dan contexto. Los endpoints anteriores siguen disponibles.

El flujo anterior llama a `POST /api/v1/rutinas/propuestas-ia/jornada` con `objetivos: number[]`, `grupos: number[]` y `minutos`. Spring resuelve IDs activos y envía el nivel, los códigos, la duración y candidatos del catálogo de sistema a `POST /api/v1/rutinas/jornada`. La traza guarda IDs elegidos, categorías, nivel, tiempo, hash, versión de reglas, respuesta y decisión. No se registra una preferencia de equipo. Spring valida que los ejercicios devueltos sean del catálogo enviado, sin duplicados, compatibles con los grupos y dentro del presupuesto.

Tras actualizar el código, reinicia Spring y FastAPI juntos. Comprueba que el OpenAPI de FastAPI expone `/api/v1/rutinas/jornada`; salud 200 por sí sola no verifica que el proceso esté actualizado. Spring permite el despacho interno de errores para conservar 400, 404 o 500 sin convertirlos en 401. Una solicitud directa sin Bearer a una ruta protegida sigue devolviendo 401.

Hipertrofia y fuerza se evalúan con sus etiquetas del Random Forest. El artefacto también admite resistencia muscular, que no equivale a un objetivo activo distinto. Perder peso, mejorar condición y mantener actividad usan una jornada general de 10–15 repeticiones y descanso moderado. No se presentan como etiquetas del modelo ni como prescripciones para perder peso. En una selección mixta, se promedian las prioridades y puntuaciones de los objetivos directamente representados. Para dosificación, fuerza precede a hipertrofia y luego a las reglas generales.

Cada ejercicio vinculado usa sus atributos reales del Dataset 1: tipo, dificultad, patrón, modalidad, lateralidad y estabilidad. La pertenencia muscular y el nivel permitido se validan contra el catálogo activo. Se asigna primero cobertura a grupos sin representación, con crédito de 1 para el músculo principal y 0,5 para secundarios. Después se prefieren vínculos con Dataset 1, prioridades ALTA, MEDIA y BAJA, menor cobertura y patrones nuevos entre candidatos comparables. BAJA no permite saltarse el nivel o el grupo. Ejercicios de sistema no vinculados solo participan por reglas si tienen dificultad y relación muscular registradas. No se inventan códigos de Dataset 1.

Se estiman 5 minutos iniciales, 4 segundos por repetición al extremo superior del rango, descanso entre series y 90 segundos por ejercicio para transición. Se usan 2 series para principiantes o sesiones de hasta 30 min y 3 en los demás casos. Descanso de fuerza: 120 s por debajo de 60 min, 150 s desde 60 min. Para las demás estrategias: 60 y 90 s. El máximo es el menor entre 7 ejercicios para principiantes o 10 para los demás, `1 + minutos // 12` y los ejercicios que caben en el presupuesto. No se rellena el tiempo si faltan candidatos.

## Evidencia local

`25_verificar_jornada.py` ejecuta una matriz HTTP real y descarta las propuestas. Los 13 grupos generaron al menos un ejercicio. Aductores y abductores: 1/4 por reglas; antebrazos: 4/4 por reglas, sin etiqueta entrenada. Los otros 10 grupos generaron 4/4 con participación del modelo a 45 min. Los cinco objetivos activos generaron 4/4: dos con modelo y tres con reglas.

Hipertrofia, pecho y espalda: 30, 45, 60, 75, 90 y 120 min produjeron 3, 4, 6, 7, 8 y 10 ejercicios. Los tiempos estimados fueron 18, 29, 47, 54, 61 y 74 min, respectivamente. Estos tiempos son estimaciones, no una prescripción.

Chrome con Camila: hipertrofia, espalda y bíceps, 60 min; se editó el nombre y se confirmó el descarte. Fuerza, pecho y tríceps, 90 min, también se generó y descartó. Ninguno seleccionó equipo.

## Jornada automática web — personalizacion-v1

## Decisiones y datos

| Dato | Uso verificable |
|---|---|
| Objetivo y nivel confirmados | Intervienen en los predictores y las reglas de dosificación y elegibilidad de jornada. El nivel puntual no se guarda en el perfil. |
| Minutos | Acotan la amplitud del reparto y el presupuesto calculado con series, repeticiones máximas, descansos y transiciones. Vue recalcula el estimado luego de editar. |
| Disponibilidad semanal | A partir de cuatro días se concentra la sesión en hasta dos grupos. Con menos días y sin asignación de hoy, se intenta cubrir tren superior e inferior. |
| Plan y calendario | La zona del navegador determina el día de planificación. Se favorece la asignación pendiente de hoy y se penalizan los grupos de los dos días siguientes. Un día de descanso explícito ofrece una alternativa focalizada de un grupo. La propuesta no modifica el plan. |
| Entrenamientos completados | Se cuentan series realmente registradas durante siete fechas de entrenamiento, incluyendo sustituciones. Se pondera participación principal y secundaria y recencia con hora de fin si existe. Trabajo repetido acumula exposición. |
| Carga y repeticiones | Se buscan 42 días de registros del mismo ejercicio con carga positiva normalizada y series sin tramos adicionales. La referencia usa repeticiones entre el límite superior propuesto y dos repeticiones adicionales. |
| Edad, peso corporal, estatura y género | Se recuperan del perfil. No hay medidas funcionales, antropometría de segmentos, ajustes de máquina o etiquetas que justifiquen una regla a partir de estos datos. Quedan fuera de selección, dosificación, carga, payload ML y trazas. |
| Equipamiento y limitaciones | El catálogo conoce los equipos de cada ejercicio. Falta información individual persistida sobre acceso al equipo y limitaciones en el perfil. Se conserva la edición y consulta del ejercicio. |
| RPE o RIR | No hay registros validados de estas métricas en este flujo. El historial permite estimar exposición y observar cargas comparables. La intensidad y recuperación fisiológicas permanecen indeterminadas. |

Los pesos de regla son heurísticos y versionados. Cada serie suma 1 para músculo principal y 0,5 para secundario. El factor de recencia es 1 antes de 24 h, 0,5 hasta 48 h y 0,15 después. Una asignación próxima añade 3 puntos al orden de grupos y una pendiente hoy resta 4. Menor puntuación tiene prioridad. El filtro prefiere candidatos con menor solapamiento muscular. Si solo hay candidatos con conflicto, informa la limitación. Los coeficientes no representan umbrales fisiológicos.

La referencia histórica requiere dos fechas comparables para intermedios o avanzados y tres para principiantes, con dos series comparables como mínimo por fecha. Se usa la segunda mejor carga de cada fecha y luego el menor valor entre las fechas recientes. Se registra la dirección del cambio entre la primera y última fecha comparadas. Esta regla evita sugerir incrementos sobre los valores comparables. La propuesta deja las cargas de las series sin prescribir. El usuario puede copiar la referencia a las notas, editarla o ignorarla. Sin datos suficientes se ofrece orientación de esfuerzo inicial conservador.

## API y trazabilidad

Vue llama a `POST /api/v1/rutinas/propuestas-ia/jornada-automatica?zona=America/La_Paz` con `objetivo` (ID activo), `minutos` (entero 20–180) y `nivel` (PRINCIPIANTE, INTERMEDIO o AVANZADO). Un perfil incompleto puede generar con esos datos. Permanece el contrato de Android de `/jornada`. Spring reutiliza la jornada de FastAPI y el artefacto versionado. FastAPI recibe sus nueve predictores habituales derivados de objetivo, nivel, grupo y seis atributos del ejercicio. No se modifica el modelo ni su protocolo.

La traza guarda grupos elegidos, códigos de motivo, versión de personalización, resultado, versión de jornada y hash del modelo. Guarda referencias orientativas asociadas al ejercicio, sin copiar las series históricas. Las respuestas muestran grupos sin cobertura y los motivos corresponden a señales del selector. La estimación inicial se valida independientemente en Spring.

## Evaluación reproducible

- Ejecutar `pnpm test` y `pnpm build` dentro de `fittrack-frontend`.
- Ejecutar `mvnw.cmd -o test` dentro de `fittrack-backend` con las opciones de integración y rotación de demos desactivadas.
- Para la integración, usar una instancia PostgreSQL desechable en loopback, habilitar `FITTRACK_TEST_DB_URL`, `FITTRACK_TEST_DB_USER`, la credencial ficticia de esa instancia y `FITTRACK_JORNADA_QA=true`. Ejecutar FastAPI desde `fittrack-ml` con las dependencias fijadas y apuntar `FITTRACK_ML_BASE_URL` al proceso local. Ejecutar `mvnw.cmd -o "-Dtest=PersonalizacionJornadaTests,FinalPostgresTests" test`.
- En el navegador local, abrir Rutinas → Generar propuesta. Confirmar las tres entradas, comparar 30 y 90 minutos y revisar grupo, presupuesto, explicación y carga sin antecedentes. Registrar una sesión completada y comparar la próxima propuesta. Guardar y descartar propuestas distintas.

Medir por separado: porcentaje de candidatos en nivel, proporción de jornadas dentro del presupuesto, cobertura de los grupos previstos, cambios en selección ante historial controlado, tasa de referencias respaldadas por series comparables, concordancia entre motivos y contexto y estabilidad del resultado al añadir historial a otra cuenta. Registrar objetivos de modelo y objetivos de reglas por separado. Los casos controlados verifican comportamiento funcional; no demuestran resultados de entrenamiento ni generalización clínica.

Un futuro reentrenamiento exige datos longitudinales representativos, etiquetas de relevancia o tolerancia cuya procedencia sea verificable y particiones por persona, tiempo y estructura de ejercicio. Comparar con el modelo actual y con las reglas solas mediante F1 por clase, cobertura y métricas de seguridad de las propuestas. Validar fuera de las muestras de entrenamiento y comprobar estabilidad entre grupos antes de justificar predictores adicionales.

## Personalización web 2B — personalizacion-v2

La generación web conserva objetivo, minutos y nivel como únicas entradas de la solicitud. En Perfil → Preferencias de entrenamiento se puede declarar equipo disponible y elegir un inicio gradual. Los perfiles anteriores reciben valores neutros si carecen de preferencias. La migración V19 crea una tabla independiente, y los contratos del perfil y la jornada de Android conservan sus formatos.

| Escenario contrafactual | Entrada controlada | Uso y decisión esperada |
|---|---|---|
| A. Edad | 20 / 45 / 70 años con el mismo nivel, objetivo e historial | La edad se calcula desde el perfil. A partir de 65 años, y con inicio gradual elegido, se agrega orientación de progresión según tolerancia. La edad sola no modifica ejercicios, series, ni kg. |
| B. Peso corporal | 50 / 80 kg, resto igual | Se usa la medida registrada en el perfil como contexto disponible. La carga externa y la elegibilidad dependen de registros comparables, preferencias y catálogo. El cambio de peso corporal solo no cambia la decisión. |
| C. Estatura y equipo | 155 / 181 cm, mismos datos restantes. Comparar por separado filtro de equipo activo o inactivo | La estatura sola no modifica el catálogo elegible. Activar el filtro excluye ejercicios sin ficha de equipo o que requieran un equipo sin confirmar. Una lista vacía con filtro activo admite peso corporal. La persona confirma que su equipo es accesible y que ya comprobó su ajuste. |
| D. Género declarado | Mujer / Hombre, resto igual | El alta web limita los valores a los declarados y conserva el formato legado. No se usa para inferir capacidad, fisiología, ajuste, aptitud ni carga. |
| E. Capacidad observada | Series comparables realizadas en dos fechas para el mismo ejercicio | Con 30 y 25 kg que cumplen el mínimo de series y repeticiones, la referencia es 25 kg e incluye fecha de respaldo, repeticiones mínimas y tendencia. |
| F. Evidencia insuficiente | Quitar días, series o similitud de repeticiones del escenario E | Se omite la referencia numérica y se ofrece iniciar con esfuerzo conservador, sin pruebas máximas. Se pueden registrar las cargas en el flujo de entrenamiento existente. |
| G. Experiencia e inicio gradual | Principiante / avanzado, y comparar la preferencia de inicio gradual manteniendo fijo el nivel | La experiencia cambia la dificultad elegible y el mínimo de fechas para orientar carga. Inicio gradual limita a dos series por ejercicio, aun si el nivel permite tres. El tiempo estimado se recalcula con las series efectivas. |
| H. Actividad reciente | Agregar sesiones completadas propias con trabajo de un grupo | Cambia el orden de grupos o candidatos por exposición y solapamiento. Las sesiones de otra cuenta no cambian la decisión. |

La [guía de actividad física de la OMS](https://www.who.int/publications/i/item/9789240015128) apoya empezar con poca actividad y progresar gradualmente según capacidad. El [resumen oficial de ACSM sobre entrenamiento de fuerza](https://acsm.org/wp-content/uploads/2026/03/Resistance-Training-Position-Stand-infographic.pdf) respalda individualizar el entrenamiento, elegir modalidades accesibles y adecuar el trabajo al objetivo. El límite de dos series es una decisión conservadora de FITTRACK cuando el usuario elige esa modalidad. Las fuentes no establecen ese límite según edad. El filtro de equipo se fundamenta en la ficha del catálogo y la disponibilidad confirmada. Los criterios mínimos de historial son reglas operativas verificables y no estiman un máximo individual.

Para determinar ajuste antropométrico harían falta requisitos del modelo concreto de máquina y dimensiones o rango de movimiento pertinentes, o una comprobación directa documentada. Para adaptar a limitaciones harían falta datos voluntarios específicos por movimiento, categorías validadas y reglas evaluadas. No se pide información clínica ni esfuerzo percibido sin un método validado. La preferencia gradual es una elección del usuario, no una evaluación funcional. Los registros aportan evidencia para el ejercicio y las repeticiones comparadas.

El Random Forest conserva sus nueve predictores y su artefacto. El motor aplica primero el filtro de equipo, luego selección muscular, inferencia y composición. Después adapta el número de series y recalcula el presupuesto si procede. La salida conserva los motivos y añade la fecha de la referencia de carga, sin copiar las series históricas. No se incorpora un dataset externo ni se reentrena. Para evaluar una ampliación se necesitan datos consentidos de movimientos, modelos de equipo y configuración, tolerancia observada y criterios de éxito trazables. Antes de incorporarlos se deben revisar licencia, sesgo, representatividad y validación fuera de la muestra.

### Repetición local

Usar PostgreSQL desechable en loopback, los parámetros de prueba de la sección anterior y FastAPI local. Ejecutar la suite completa de Maven y `pnpm test` / `pnpm build`. En navegador, con una cuenta de prueba, abrir Perfil → Preferencias de entrenamiento, guardar inicio gradual y activar el filtro sin marcar equipos. Generar una jornada de 90 minutos como avanzado y comparar ejercicios, series y duración con la opción desactivada. Marcar los equipos disponibles, repetir y comprobar que el filtro respeta todos los equipos requeridos. Verificar que el formulario de generación sigue solicitando tres entradas.
