## Cambio local preparado: dosificacion-v2 y contexto-fisico-v1

El contexto físico se valida y normaliza en memoria antes de seleccionar y dosificar. Edad se recalcula desde nacimiento en la fecha local de la solicitud; se evalúan peso y fecha, estatura y género según las validaciones existentes del perfil, sin reescribir datos. No se crean cortes de volumen por edad ni límites ergonómicos por estatura; se conservan las restricciones y capacidades declaradas. Esta decisión es compatible con la individualización por experiencia/capacidad, sin tomar edad cronológica como sustituto de ellas (NSCA: https://doi.org/10.1519/JSC.0000000000003230).

Cambio efectivo: sin un peso actual válido y fechado dentro de la ventana de comparabilidad existente, las series corporales históricas ya no respaldan automáticamente la dosificación actual. PESO_ACTUAL_NO_VERIFICABLE conserva los identificadores históricos pero utiliza el punto de partida según experiencia/capacidad. No calcula cargas externas ni altera los registros. La ventana de 42 días es una política existente de calidad de datos, no un umbral fisiológico validado.

La respuesta autenticada añade evaluacionFisica con valores evaluados, estados y decisión de comparabilidad por ejercicio. La traza persistida conserva decisiones sin duplicar esos valores físicos. Vue muestra reglas de la dosificación original, experiencia, declaraciones, equipo, historia y exclusiones; mantiene el fallback para respuestas anteriores y las tres entradas explícitas. RIR sigue siendo subjetivo y no progresa kg. Los endpoints móviles anteriores y los nueve predictores del RF quedan intactos.

Pruebas locales: 128 Spring/PostgreSQL, 20 escenarios controlados, 274 Vue, 7 Python, TypeScript, lint focalizado, build y Chrome con cuatro perfiles. En la comparación corporal controlada: peso válido fechado, 3 series/31 min; peso ausente, antiguo o futuro, 2 series/23 min. Experiencia inicial cambia descanso de 90 a 120 s; ajuste incompatible excluye el ejercicio sin inferirlo de la talla. Edad/estatura/género solos no fuerzan diferencias.

Preparado para publicar únicamente backend y frontend con variables existentes; no hay migraciones ni cambios de modelo/FastAPI. La interfaz nueva acepta el backend anterior durante la transición. Los artefactos locales se compilaron solo para loopback y no deben subirse como frontend productivo: Vercel debe compilar desde Git con sus variables existentes. No se hizo push ni despliegue.

# Dosificación orientativa v2

Spring aplica `dosificacion-v2` después del ranking híbrido de FastAPI en `jornada-automatica`. Sustituye las series genéricas por la dosis individual y conserva la respuesta del servicio de IA para auditoría.

Procedencia: ACSM 2009 (https://pubmed.ncbi.nlm.nih.gov/19204579/) y su actualización 2026 (https://doi.org/10.1249/MSS.0000000000003897) orientan la diferenciación por objetivo, experiencia y volumen. No validan los umbrales concretos de esta implementación. Los rangos aquí son repeticiones orientativas, NO RM ni porcentajes de 1RM. La evidencia de estudios poblacionales no certifica resultados individuales.

Política de producto explícita:
- Base: dos series para experiencia inicial/desconocida; hasta tres con experiencia pertinente y sesiones comparables. Se toma el menor nivel entre el confirmado y el registrado; su ausencia utiliza un punto inicial.
- Fuerza con experiencia: 6–8 repeticiones y 180 s; fuerza inicial e hipertrofia: 8–12; otros objetivos: 10–15. Descanso inicial 120 s y experimentado 90 s. Sin capacidad o historial suficientes, máximo inicial diez repeticiones. Declarar NO_PROBADO propone una serie de 6–8 o menor según objetivo/evidencia. PUEDO no certifica capacidad.
- Historial: últimas tres sesiones de días distintos, al menos dos series simples válidas cada una y dentro de 42 días. Se requieren tres días en principiantes y dos en los demás. Configuración, convención y normalización deben ser verificables. Variaciones de configuración, masa/asistencia corporal, cargas o dispersión de repeticiones mayor a cuatro impiden trasladar automáticamente el desempeño. Los registros se conservan como evidencia, no se borran.
- Con consistencia, se acotan series por las efectivamente observadas (máximo tres) y repeticiones por el mínimo observado reciente, sin subir kilogramos. No se interpreta completar una sesión como esfuerzo fácil. No hay progresión automática de carga: falta esfuerzo percibido y confirmación técnica.
- Inicio gradual: máximo dos series. Exposición válida de las últimas 48 h: si suma cuatro series principales equivalentes (secundarias cuentan 0,5), reducir una serie y preservar/aumentar descanso hasta 180 s. Es un indicador de exposición, NO una medición de recuperación. Un día de descanso aparece como aviso en la propuesta y usa los criterios habituales de selección y volumen.
- Tiempo: 300 s generales + cuatro segundos por repetición + descansos entre series + 90 s de transición por ejercicio. Son supuestos estimativos heredados, no tiempos de ejecución medidos. Se reduce volumen desde el final del ranking; después se omiten ejercicios si es necesario. No se acortan descansos ni se rellenan minutos. La cobertura faltante y omisiones se vuelven a informar.

Los umbrales 42 días, tres/dos sesiones, dos series, cuatro repeticiones de dispersión, 48 h/cuatro series y topes iniciales son heurísticas conservadoras del producto, sin eficacia clínica demostrada. La captura opcional de RIR y V24 se describen en RIR.md; no se añade un cuestionario ni se automatiza intensidad.

Edad y género permanecen en contexto sin inferir capacidad. Estatura no cambia ejercicios sin dimensiones verificadas; el ajuste declarado incompatible sí los excluye con independencia de talla. Peso medido y fechado puede impedir trasladar evidencia corporal a condiciones distintas; no calcula carga externa. Las trazas distinguen presencia, consulta, relevancia, regla, decisión modificada y evidencia faltante. La comparación corporal evalúa condiciones de registro, no estima fuerza equivalente.

Random Forest mantiene sus nueve predictores y solo clasifica prioridad. La cobertura, restricciones, preferencias y selección muscular forman el ranking híbrido; el orden de esa selección se preserva. Todas las reglas de dosificación viven en Spring. Vue muestra la explicación original y la retira al editar los números para no atribuirle decisiones manuales.

## Auditoría de cierre y tiempo disponible

45 min es un límite máximo, no una meta a rellenar. FastAPI jornada-v1 acota cantidad por min(tope por nivel, 1 + minutos // 12, presupuesto estimado genérico). En los ejemplos de 45 min el tope es cuatro ejercicios. Spring individualiza después las dosis. Puede haber más candidatos compatibles sin que sea obligatorio seleccionarlos; la respuesta presupuestoTiempo y Vue lo explican expresamente. No se afirma que las sesiones cortas se deban a ausencia de candidatos.

Con cuatro ejercicios: 300 + 4×(1×8×4 + 90) = 788 s → 14 min; 300 + 4×(2×12×4 + 90 + 90) = 1404 s → 24 min; 300 + 4×(3×10×4 + 2×90 + 90) = 1860 s → 31 min. Las diferencias proceden de dosis inicial, experiencia declarada e historial; no se agregan series solo para acercarse a 45. No se detectó un defecto aritmético que justificara cambiar esta política.

NO_PROBADO representa falta de experiencia autodeclarada en ese ejercicio, no incapacidad física ni salud limitada. La serie inicial es una heurística de familiarización explícita; la declaración sigue editable en la evaluación del perfil. La prueba real de navegador actualiza declaraciones y las vuelve a consultar. No se infieren restricciones de salud.

RIR dispone de captura opcional y una referencia subjetiva cuando hay registros repetidos. V24 permite dejar el campo vacío. Los registros de RIR se muestran como contexto y las series, repeticiones y cargas siguen las reglas descritas arriba. Véase [RIR.md](RIR.md).

## Fase 1 · Comparación local sobre 2fff6f7

`DemostracionIndividualTests` genera 21 casos con Spring, FastAPI, el modelo entrenado y PostgreSQL local. El JSON de evidencia se guarda en `target/demostracion-controlada/matriz-real.json`. Las instrucciones de ejecución están en [PERSONALIZACION_VERIFICADA.md](PERSONALIZACION_VERIFICADA.md#reproducción-de-la-matriz).

- Cambiar por separado edad, estatura o género conservó las prioridades, los ejercicios y la dosis. El ajuste de equipo declarado incompatible sí cambió la selección.
- Con historial corporal registrado a 70 kg, el peso actual de 70 kg permitió 3 series y 31 minutos. Con 80 kg se propusieron 2 series y 23 minutos. Se conservaron cuatro ejercicios, sus prioridades, 8–10 repeticiones y 90 segundos de descanso.
- Una fila futura dejó de ocultar la medición anterior válida. Spring lee peso y fecha de la misma fila y aplica la ventana de 42 días. Con solo una fila futura, un peso antiguo o sin peso, propuso 2 series y 23 minutos.
- Vue explica en español e inglés qué datos se usaron, qué datos faltan y cuándo un dato quedó sin ajuste. Los identificadores de reglas y la evidencia del modelo se conservan en la traza técnica.

## Perfil requerido y avisos de ayer

El perfil debe incluir nacimiento, peso, estatura, género declarado y nivel. Edad, estatura y género dan contexto. El peso solo condiciona la comparación de ejercicios corporales con historial propio. La selección automática admite elegir grupos. Para esos grupos se cruzan los registros de ayer con el plan del usuario y se avisa si hubo una sesión completada, una sesión pendiente o una asignación sin registro. El usuario puede retomar la sesión pendiente o continuar con una propuesta. Continuar conserva la sesión y sus series.

## Nivel aplicado a la jornada automática

Si el nivel guardado y el confirmado difieren, se conserva el menor para filtrar candidatos, enviarlo a FastAPI, validar la dificultad de su respuesta y evaluar el historial y la dosis. Se mantienen por separado el nivel registrado, el confirmado y el aplicado en `evaluacionFisica`. El perfil solo cambia cuando el usuario lo edita. El campo `nivelAplicado` es aditivo para clientes existentes.

FastAPI recibe objetivos, nivel aplicado, grupos, tiempo y candidatos previamente filtrados. Solo los objetivos directos y los candidatos con datos de catálogo compatibles producen votos del Random Forest. El clasificador aporta prioridad y puntuación. Cobertura, dificultad, desempates y tiempo también intervienen mediante reglas. Spring ajusta series, repeticiones y descansos con las reglas de este documento. La edad se calcula con la fecha local. Edad, estatura y género se validan sin estimar capacidad. El peso fechado condiciona la comparabilidad de la autocarga. Para compatibilidad ergonómica se usa el ajuste declarado.

La prueba `test_forest_contribution_with_identical_candidates` mantiene objetivo, nivel, candidatos y tiempo fijos. Con hipertrofia, pecho y 45 minutos, el orden por ID es `44, 56, 52, 46` con el modelo y `44, 56, 51, 45` con prioridad MEDIA uniforme. La cobertura y la duración coinciden. Es una ablación del aporte del clasificador, sin evaluación de eficacia deportiva.
