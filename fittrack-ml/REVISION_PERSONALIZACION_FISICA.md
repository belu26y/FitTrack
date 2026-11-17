# Revisión crítica de personalización física — 17/11/2026

## Dictamen y alcance académico

FITTRACK dispone de un recomendador híbrido orientativo que personaliza por objetivo, nivel confirmado, tiempo, disponibilidad semanal, catálogo/equipo, historial, planificación y preferencias. **No cumple todavía el requisito estricto de personalización física efectiva mediante edad, peso, estatura y género.** Recuperar estos atributos no demuestra que contribuyan a una decisión ni que mejoren resultados.

Edad cambia una explicación condicionada a inicio gradual. Peso, estatura y género no cambian la selección, las series o la carga. No se incorporaron reglas artificiales para presentar esos cuatro requisitos como terminados. La capacidad observada se aproxima exclusivamente por registros comparables del mismo ejercicio; faltan técnica, rango de movimiento, esfuerzo y tolerancia. La exposición muscular es una heurística, no una medición de recuperación fisiológica.

El clasificador y reglas actuales son suficientes para defender un prototipo de recomendación contextual, si el documento académico define ese alcance y evalúa sus límites. No permiten defender eficacia clínica, prescripción individual de cargas o personalización antropométrica validada. No se proporcionó aquí el documento académico completo: el dictamen se refiere a los requisitos enumerados en la solicitud.

## A–C. Funciones y decisiones efectivas

| Entrada | Selección | Series/duración | Carga |
|---|---|---|---|
| Objetivo | Prioridades del RF para objetivos entrenados; reglas para los restantes | Repeticiones y descansos de jornada | No calcula kg |
| Nivel confirmado | Dificultad elegible y predictor RF | Dosificación base | Exige más fechas comparables en principiantes |
| Minutos | Limita número de candidatos propuestos | Presupuesto estimado, no cronometraje real | Sin efecto |
| Disponibilidad semanal | Reparto amplio o focalizado | No prescribe frecuencia clínica | Sin efecto |
| Historial completado | Orden de grupos y penalización por exposición principal/secundaria | Efecto indirecto por composición | Referencia del mismo ejercicio, repeticiones y fechas |
| Plan semanal | Prioriza hoy, considera próximos días y descanso | Puede concentrar en un grupo | Sin efecto |
| Equipo declarado | Excluye requisitos no disponibles; metadatos ausentes excluidos con filtro activo | Puede reducir cantidad y duración | No determina ajuste físico |
| Inicio gradual | No cambia por sí solo los ejercicios | Máximo dos series, recálculo del tiempo | Sin inferencia de fuerza |
| Cargas históricas | No equivalen a autorización funcional de otros movimientos | No estima esfuerzo actual | Referencia editable, no incremento ni carga prescrita |

Terminados funcionalmente: tres entradas web, endpoint automático independiente, preferencias opcionales, filtro de equipo, inicio gradual, motivos visibles, referencias históricas, edición/guardado/descarte y preservación del endpoint Android. La falta de suficientes candidatos se presenta como propuesta parcial; no se inventan ejercicios para completarla.

Las referencias exigen dos fechas comparables (tres para principiantes), al menos dos series por fecha, mismo ejercicio, repeticiones dentro del rango operacional y ausencia de tramos adicionales. Se toma un valor conservador entre fechas. Son criterios de ingeniería verificables; no una validación fisiológica del peso recomendado. Los coeficientes de exposición tampoco son tiempos de recuperación demostrados.

## D. Matriz de atributos físicos

| Atributo | Información y uso contextual actual | Decisión efectiva actual / predictor RF | Uso justificable propuesto y datos adicionales | Riesgo y prueba de contribución |
|---|---|---|---|---|
| Edad | Edad cronológica desde nacimiento; no equivale a edad funcional | Mensaje para ≥65 años si inicio gradual. Ningún cambio de ejercicios, series o kg. No es predictor | Elegir información o protocolo de evaluación aplicable a la población. Requiere resultado funcional observado, protocolo, fecha y responsable; nunca deducir fuerza por edad | Estereotipos y confundir normas poblacionales con capacidad. Contrafactual 20/45/70 debe conservar decisión si los datos funcionales son iguales; validar aparte utilidad del mensaje |
| Peso corporal | Masa declarada/registrada; no composición corporal ni fuerza. Disponible, sin contribución efectiva | Ninguna; no predictor | Contextualizar evolución en ejercicios corporales junto a variante, asistencia, técnica, repeticiones y peso medido ese día. Una variación de masa puede impedir comparar condiciones como idénticas; requiere una regla validada antes de implementarla | Convertir masa a kg de entrenamiento o usar IMC como aptitud. Contrafactual con peso distinto no debe producir una carga inventada. Para futuro uso, comparar error de tolerancia con/sin masa en datos reales |
| Estatura | Longitud total; no longitudes segmentarias, alcance ni rango articular | Ninguna; no predictor. Equipo se filtra por disponibilidad, no por talla | Verificación de ajuste del equipo concreto: fabricante/modelo, rango de asiento, apoyos, alcance y comprobación individual. Solo una incompatibilidad documentada permite excluir ese aparato; “Máquina” genérica es insuficiente | Descartar ejercicios por talla sin conocer geometría. Prueba con mismo equipo y comprobación válida debe ser invariante; una incompatibilidad real debe excluir exclusivamente la instancia afectada |
| Género declarado | Identidad informada para el perfil; no medición hormonal, fisiológica o funcional | Ninguna; no predictor | Respetar identidad y analizar equidad con consentimiento. Preferencias se preguntan directamente. No existe en este proyecto evidencia para usar el género declarado como regla de capacidad | Estereotipos, confundir género con categorías de estudios. Contrafactual Hombre/Mujer con todo lo demás igual debe preservar recomendaciones; comparar errores y cobertura por grupo sin convertirlos en prescripción |

Ninguno de estos cuatro atributos pertenece a las nueve variables entrenadas. La invariancia correcta demuestra ausencia de discriminación artificial, **no una contribución positiva del atributo a la recomendación**.

## E–F. Evaluación inicial propuesta, todavía no implementada

La ampliación del perfil queda diseñada para aprobación, conforme a “Autorizaré ampliar la evaluación inicial”. La generación seguirá pidiendo solamente objetivo, minutos y nivel. No se agregó información clínica ni nuevas columnas de evaluación en este cierre.

Formulario breve opcional:
1. Experiencia por movimiento/ejercicio: no probado / lo realizo / necesito una variante. Registrar fecha, variante y si es autodeclarado u observado. No cambiar automáticamente el nivel general.
2. Ejercicios que la persona prefiere evitar, por ID del catálogo, motivo opcional no clínico y posibilidad de revocar. Primera regla defendible: excluir esos IDs, sin inventar diagnósticos ni extender la exclusión a músculos enteros.
3. Equipo concreto disponible y ajuste comprobado: sí / no / no sé. Mantener disponibilidad separada de compatibilidad antropométrica. Si no se conoce el modelo, no deducir ajuste de la estatura.
4. Inicio gradual y preferencias actuales. No presentar estas respuestas como prueba funcional aprobada.

Persistir después de autorización en contrato web versionado, con procedencia/fecha, respuestas desconocidas explícitas y borrado de preferencias a petición del usuario. Reutilizar identificadores del catálogo; no pedir texto médico libre para analizarlo con IA. Sin respuesta, conservar el comportamiento actual, edición y explicación de incertidumbre. Restricciones explícitas deben prevalecer sobre ranking; si no quedan candidatos, devolver propuesta parcial o 422 explicado, nunca ignorarlas.

Una evaluación funcional profesional requiere protocolo apropiado, criterios de detención, población objetivo y supervisión. El test de levantarse de una silla de CDC es una evaluación concreta de fuerza/resistencia de piernas y riesgo de caídas en personas mayores; no un test universal de gimnasio ni una conversión a cargas. Sus categorías poblacionales no se pueden mapear automáticamente al género declarado de FITTRACK. No se implementó como prueba domiciliaria obligatoria.

Para ejercicios corporales faltan variante y ayuda (altura de apoyo en flexiones, asistencia en dominadas, rango realizado), repeticiones y tolerancia. Sin esos datos, “peso corporal” describe equipamiento, no facilidad. Para limitaciones declaradas, la exclusión directa de un ejercicio elegido por el usuario es verificable; reglas por patología o pruebas de aptitud necesitan revisión profesional y etiquetas específicas.

## Evidencia y límites de las propuestas

- [ACSM, actualización oficial de 2026](https://acsm.org/resistance-training-guidelines-update-2026/): recomienda individualizar según objetivos y circunstancias; reconoce utilidad de bandas y ejercicios corporales. No respalda una ecuación FITTRACK de kg según género, masa o talla ni valida nuestros coeficientes de exposición.
- [CDC STEADI, protocolo 30-second Chair Stand](https://www.cdc.gov/steadi/media/pdfs/STEADI-Assessment-30Sec-508.pdf): especifica silla, ejecución, recuento, seguridad y condiciones de parada. Justifica exigir un protocolo y contexto si se registra evaluación funcional; no extrapolar sus resultados a una rutina completa.
- Restricciones de equipo y preferencias: evidencia operacional verificable en catálogo, disponibilidad declarada y pruebas de filtrado. Los futuros límites de máquinas necesitan documentación del fabricante concreto, aún no disponible.
- Ajustes de carga: evidencia individual observada, sin afirmar causalidad o capacidad máxima. La suficiencia de fechas y tolerancia debe validarse prospectivamente.

## Random Forest y arquitectura ampliada

Verificado en 09_entrenar_modelo_final.py: OBJETIVO, NIVEL_EXPERIENCIA, GRUPO_MUSCULAR, TIPO_EJERCICIO, DIFICULTAD_EJERCICIO, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD; etiqueta PRIORIDAD_FINAL. FastAPI y artefacto no se modificaron. 07_validacion_estricta.py contempla grupos estructurales; no ejecuté entrenamiento ni recalculé sus métricas.

Actual: restricciones y contexto → RF de prioridad del ejercicio → composición/reglas de tiempo → preferencia gradual y referencias históricas. La corrección de reglas y la calidad de clasificación son evaluaciones distintas.

Ampliada, solo tras disponer de datos: mismas restricciones duras + ranking contextual que estime aceptabilidad/tolerancia observada del ejercicio. No hace falta otro modelo para respetar una exclusión explícita o una incompatibilidad de máquina documentada. Un modelo adicional solo aporta valor si supera reglas transparentes con etiquetas independientes.

Datos necesarios: sesiones longitudinales consentidas por usuario y ejercicio/variante; candidatos realmente ofrecidos, elección y rechazo; equipo y ajustes; repeticiones/carga/unidades; esfuerzo con instrumento definido; técnica/tolerancia observada; objetivo, disponibilidad y fecha. Evitar convertir “no elegido” en “inadecuado”: puede reflejar falta de acceso o preferencia.

Etiquetas: rúbrica de pertinencia/tolerancia revisada por al menos dos evaluadores independientes, desacuerdos resueltos y concordancia registrada; separar percepción del usuario, ejecución observada y evento adverso. No generar etiquetas desde las mismas reglas que se pretende validar. Historial demo sintético sirve para pruebas de software, no para demostrar que género o antropometría predicen respuesta real.

Experimentos reproducibles propuestos:
- Congelar versión de datos, diccionario, licencia/consentimiento, artefacto, semillas y código.
- Separar usuarios entre entrenamiento y prueba; corte temporal dentro del seguimiento; evaluación adicional por familias de ejercicios. Nunca filtrar información futura al historial de la solicitud.
- Comparar reglas solas, RF actual + reglas, y modelo contextual + mismas reglas. Ablaciones por historial, evaluación funcional, equipo y cada atributo físico.
- Medir macro-F1 por prioridad si la etiqueta corresponde; NDCG@k/precision@k con relevancia revisada; calibración/Brier si se predicen probabilidades; tasa de abstención; cobertura; violaciones de equipo/exclusiones/tiempo y duplicación. Para efectos reales, adherencia y tolerancia prospectivas con protocolo aparte.
- Intervalos de confianza por usuario, tamaños de muestra y errores por subgrupos. Analizar faltantes y sesgo de selección. No fijar una muestra arbitraria: calcularla según efecto mínimo y variabilidad del piloto.
- Incorporar un predictor físico solo con ganancia fuera de muestra, plausibilidad y análisis de equidad; si no mejora, conservarlo como contexto o eliminarlo del modelo.

## G. Validación web y reproducción

Prueba nueva: PersonalizacionBrowserTests + scripts/personalizacion-browser.cjs. Chrome real, frontend compilado, HTTP Spring, PostgreSQL desechable en 127.0.0.1:55438 y FastAPI en 127.0.0.1:58001. La autenticación usa JWT válido emitido por el backend de prueba e intercepta únicamente renovación para inicializar la sesión; **no es una prueba end-to-end de login local/Google**. Los demás datos se consultan a servicios reales.

La primera ejecución comprobó ocho ejercicios con tres series sin filtro; cuatro ejercicios corporales con tres series al filtrar; los mismos cuatro con dos series al activar inicio gradual. Editó nombre, guardó, descartó y comprobó perfil y vista web de 390 px sin desbordamiento horizontal. Las capturas permitieron detectar casillas sobredimensionadas: se corrigió su estilo local sin modificar Flutter.

Las cuentas y cargas del navegador son fixtures sintéticas explícitas, nunca evidencia científica. Capturas y resultados: fittrack-backend/target/personalizacion-browser/. No incluyen credenciales; runtime.json con JWT temporal se elimina al finalizar la prueba.

Comprobación manual adicional:
1. En servicios locales de prueba, iniciar sesión con una cuenta local conocida y abrir Perfil. Verificar permisos y preferencias inicialmente desactivadas.
2. Guardar filtro sin equipos: generar con objetivo de masa muscular, 90 minutos y avanzado. Observar que puede ser parcial por catálogo.
3. Desactivar/activar inicio gradual sin cambiar equipo ni entradas: mismos ejercicios, máximo dos series y menor duración.
4. Marcar equipo conocido y regenerar: comprobar cada requisito del ejercicio, no solo su nombre.
5. En una cuenta de prueba con historial, confirmar motivo de trabajo reciente y referencia con fecha y repeticiones. Sin fechas/series suficientes, no debe aparecer kg.
6. Editar nombre, series/repeticiones y notas; superar presupuesto debe impedir guardar. Cambiar repeticiones invalida la referencia que ya no sea comparable.
7. Guardar y comprobar la rutina en el listado; editar otra propuesta y descartar con confirmación.
8. Comprobar teclado, lectura de etiquetas, escritorio y móvil web. Esta revisión no cubre APK, Safari, lectores de pantalla ni autenticación Google real.

## H. Migración y Android

V19 solo crea preferencias_entrenamiento_web con FK de usuario, booleanos y array de equipos. No actualiza perfiles, mediciones, contraseñas o rutinas. Ausencia de fila significa preferencias neutras en GET. No se agregaron restricciones al contrato Android ni al perfil legado.

La prueba nueva PreferenciasMigrationTests migra un esquema aislado hasta V18, inserta una cuenta ficticia con perfil histórico y género nulo, captura todas las tablas existentes, migra a V19, ejecuta validate y migra otra vez (cero cambios). Compara el contenido íntegro anterior, incluida la credencial ficticia, y exige que preferencias siga vacía. Esto prueba conservación y ausencia de asignación automática; no certifica el login de las cuentas demo reales de producción, que no se consultaron.

La integración FinalPostgresTests verifica el endpoint de jornada anterior. No se compiló ni ejecutó Android. Flutter permanece sin cambios.

## I. Cambios de este cierre y Git

Worktree C:/src/FITTRACK-web; rama codex/web-personalizacion-ia; base 40da2fc. Sin commit, staging, push, cambios de rama ni despliegues.

Añadidos de este cierre:
- fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/PersonalizacionBrowserTests.java
- fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/PreferenciasMigrationTests.java
- fittrack-frontend/scripts/personalizacion-browser.cjs
- fittrack-ml/REVISION_PERSONALIZACION_FISICA.md

Modificado de este cierre: fittrack-frontend/src/components/TrainingProfilePreferences.vue (estilo de casillas). Los archivos de Fases 2 y 2B siguen presentes, sin sustituir el trabajo previo. JORNADA_IA.md se mantiene como historial del diseño, con secciones v1 y v2; su tabla v1 no debe leerse como estado actual.

## J. Criterio de cierre

Se puede cerrar la comprobación técnica de las funciones verificadas, manteniendo explícitos los pendientes. **No se debe cerrar como cumplido el requisito académico de personalización física integral.** La siguiente ampliación defendible es obtener preferencias y capacidad por movimiento con procedencia clara; después validar el aporte de cada dato. Ningún resultado de esta revisión autoriza entrenar otro modelo, asignar kg a partir del perfil o modificar producción.

## Resultados ejecutados en este cierre

| Verificación | Resultado |
|---|---|
| pnpm test | 261 aprobadas en 10 archivos |
| pnpm build, incluido vue-tsc | Aprobado, también tras el ajuste visual |
| ESLint de TrainingProfilePreferences.vue | Aprobado |
| Maven offline sin DB configurada | 344 contabilizadas: 256 aprobadas, 88 omitidas, cero fallos/errores |
| PersonalizacionJornadaTests + FinalPostgresTests + navegador, primera ejecución local | 22 aprobadas; integración real y contrato legado incluidos |
| PersonalizacionBrowserTests + PreferenciasMigrationTests, ejecución final | 2 aprobadas, cero fallos/errores/omisiones |
| Python unittest test_jornada.py | 4 aprobadas |
| git diff --check | Aprobado |
| APK, Google real, cuentas demo de producción, otros navegadores y validación profesional | No ejecutados |

Una ejecución intermedia falló por dos fixtures nuevas: perfil sin fecha de nacimiento obligatoria e historial de abdomen que no cambiaba los grupos seleccionados. Se corrigieron las fixtures (nacimiento válido, trabajo reciente de cuádriceps), sin cambiar el selector. Las dos pruebas finales pasaron.

La prueba final del navegador cubre los once puntos solicitados: tres entradas, propuesta completa, equipo, inicio gradual, cambio de ejercicios, cambio de series, historial, referencia numérica visible, edición de nombre/guardado/descarte, motivos y perfil. Historial reciente cambió el reparto a espalda/isquiotibiales/pecho; press banca mostró 25 kg, dos fechas comparables y al menos 12 repeticiones. Es una verificación de software con datos sintéticos, no una evaluación de eficacia.

Las capturas de perfil y rutina en 390 px se inspeccionaron visualmente. El contrato de generación Android fue ejercitado por integración; no se probó el binario móvil. La sesión de Chrome usa un JWT de pruebas: login local/Google y las cuentas demo reales permanecen fuera de esta prueba de navegador.

Evidencia local: target/revision-fisica.log, target/revision-fisica-integracion.log, target/surefire-reports y target/personalizacion-browser/results.json, todos dentro de fittrack-backend. Los resultados de distintas ejecuciones incluyen pruebas repetidas: no deben sumarse como casos independientes.

Repetición de las dos pruebas nuevas: desde C:/src/FITTRACK-web/fittrack-backend ejecutar ./target/repetir-revision.ps1. El script exige el clúster desechable existente, arranca PostgreSQL 55438 y FastAPI 58001, configura únicamente credenciales ficticias, ejecuta las dos clases y detiene ambos servicios. Requiere frontend ya compilado, Chrome, Java, PostgreSQL y la .venv local. No apuntar las pruebas a una base de producción. El script es un artefacto local ignorado, no una herramienta de despliegue.

### Inventario acumulado al cierre

 M fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/EntrenamientoRepository.java
 M fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/EntrenamientoService.java
 M fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/RutinaIaController.java
 M fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/FinalPostgresTests.java
 M fittrack-frontend/src/api/training.ts
 M fittrack-frontend/src/i18n/en.json
 M fittrack-frontend/src/i18n/es.json
 M fittrack-frontend/src/tests/profile.test.ts
 M fittrack-frontend/src/tests/training.test.ts
 M fittrack-frontend/src/views/GenerateIaView.vue
 M fittrack-frontend/src/views/ProfileView.vue
 M fittrack-ml/JORNADA_IA.md
?? fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/PersonalizacionJornada.java
?? fittrack-backend/src/main/java/com/fittrack/backend/perfiles/PreferenciasEntrenamientoController.java
?? fittrack-backend/src/main/resources/db/migration/V19__preferencias_entrenamiento_web.sql
?? fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/PersonalizacionBrowserTests.java
?? fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/PersonalizacionJornadaTests.java
?? fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/PreferenciasMigrationTests.java
?? fittrack-frontend/scripts/personalizacion-browser.cjs
?? fittrack-frontend/src/components/TrainingProfilePreferences.vue
?? fittrack-ml/REVISION_PERSONALIZACION_FISICA.md

Lint global: sigue fallando por vue/no-dupe-keys en GoogleSignIn.vue:14, con dos advertencias de formato preexistentes. Se eliminó una variable no utilizada del nuevo script de prueba; no se corrigió GoogleSignIn dentro de esta fase.
