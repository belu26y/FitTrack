# Fase 2C — Evaluación inicial e integración verificable
Fecha: 17/11/2026. Worktree: C:/src/FITTRACK-web. Rama: codex/web-personalizacion-ia.

## 1. Protección previa y alcance

Commit local previo: **952093b — feat(ai): personalize web routines with training context and preferences**.
Incluye exclusivamente los 21 archivos revisados de Fases 2, 2B y revisión física. El árbol quedó limpio antes de iniciar 2C. Se revisaron inventario, pruebas previas y patrones de secretos; git diff --check pasó. El error de lint preexistente de GoogleSignIn.vue quedó documentado y no se corrigió.

La Fase 2C queda sin commit. No se modificaron Flutter, Neon, Render, Vercel, credenciales, artefacto Random Forest ni notificaciones. No hubo push ni despliegue.

## 2. Qué proporciona el usuario

Perfil → **Evaluación inicial de entrenamiento**, voluntaria, con carga diferida y guardado propio. No exige completar el perfil ni bloquea el inicio de sesión.

Por ejercicio del catálogo de sistema activo:
- Experiencia: sin declarar, todavía no lo he probado, puedo realizarlo o necesito una variante.
- Preferencia de evitar ese ejercicio.
- Opcionalmente, tipo de equipo requerido por ese ejercicio, identificación concreta proporcionada por el usuario y ajuste compatible/incompatible/desconocido.
- Retirar declaración y guardar elimina esa preferencia; no elimina el ejercicio ni el historial.

La disponibilidad del equipo y el inicio gradual siguen guardándose exclusivamente en las preferencias de V19. La nueva sección no duplica esos valores. Está traducida a español/inglés, con etiquetas asociadas, estados de guardado/error y presentación clara/oscura responsive.

La experiencia es autodeclarada, no una evaluación profesional ni una certificación de técnica. “No probado” y desconocido permanecen neutrales: no permiten inferir incapacidad, aumentar carga ni bloquear por sí mismos.

## 3. Persistencia y contrato

V20__evaluacion_inicial_web.sql es aditiva:
- evaluacion_entrenamiento_web: clave usuario + ejercicio; experiencia nullable, evitar, equipo/identificación/ajuste opcionales, fecha de declaración y procedencia fija AUTODECLARADO_WEB.
- ejercicios_variantes: relación direccional origen→variante, fuente y fecha de verificación obligatorias. No permite una relación de un ejercicio consigo mismo.

**No se insertan declaraciones ni relaciones de variantes automáticamente.** V19 y todas las migraciones anteriores permanecen intactas. Las pruebas comparan los registros anteriores tras V19→V20.

GET /api/v1/perfil/web/evaluacion devuelve declaraciones propias y catálogo elegible con nombres ES/EN y equipos asociados.
PUT en la misma ruta recibe { ejercicios: [...] }, reemplaza solo las declaraciones del principal autenticado y devuelve el estado guardado. Lista vacía significa retirar todas. Máximo 150 entradas; rechaza IDs inválidos, duplicados, ejercicios ajenos al catálogo de sistema activo, equipo no relacionado, enums desconocidos e identificaciones vacías. Declarar ajustes contradictorios para el mismo tipo e identificación concreta en una misma solicitud devuelve 400.

El reemplazo es transaccional y bloquea la fila del usuario para serializar escrituras de esa cuenta. Una validación fallida no elimina lo guardado. Guardar reconfirma las declaraciones incluidas y actualiza su fecha. No se conserva una historia ilimitada de preferencias retiradas; las trazas de propuestas conservan el estado aplicado a su generación.

El identificador de usuario no procede del cuerpo ni de parámetros. Sin autenticación se rechaza el acceso. No hay endpoint de usuario para editar relaciones de variantes.

## 4. Reglas y orden de decisión

1. Spring recupera perfil, historial propio, planificación, disponibilidad y preferencias de equipo/inicio gradual.
2. Obtiene candidatos del catálogo activo y aplica disponibilidad de equipo.
3. Aplica evaluación propia: excluye “evitar”, ejercicio asociado al equipo concreto incompatible y ejercicio para el que se solicita variante.
4. Si existe una relación verificada de variante, marca el candidato relacionado para desempate; sigue sujeto a exclusiones, equipo, nivel, grupos e historial.
5. Selecciona grupos y candidatos según exposición principal/secundaria y plan, con reglas existentes.
6. FastAPI ejecuta Random Forest con las **nueve variables originales**.
7. Composición: cobertura, participación principal, vínculo de catálogo, prioridad del RF, cobertura acumulada, variedad de patrones, tipo compuesto y, entre esas opciones comparables, preferencia contextual; después puntuación del modelo e ID determinista.
8. Spring valida la salida contra los candidatos enviados, aplica inicio gradual y recalcula duración.
9. Adjunta referencias históricas del mismo ejercicio, sin inventar kg ni transferir una carga a una variante.

Desempate opcional por candidato: preferencia=0 neutral, 1 experiencia “puedo”, 2 variante relacionada solicitada. No es predictor del Random Forest. La prueba Python inspecciona el DataFrame y exige exactamente nueve columnas sin preferencia.

Las restricciones duras preceden a ML. “Puedo” no vence “evitar”, incompatibilidad, nivel o disponibilidad. Declarar una capacidad no obliga a que ese ejercicio aparezca si otras condiciones tienen precedencia.

Sin candidatos se devuelve 422 con explicación; no se reintenta ignorando restricciones. La interfaz indica revisar nivel, tiempo y preferencias/evaluación. Si faltan candidatos para completar la cantidad, sigue mostrándose una propuesta parcial.

## 5. Equipos concretos y variantes: alcance preciso

La identificación del equipo se vincula a **un ejercicio concreto**: por ejemplo, el banco A que usaría esa persona para press banca. No existe inventario de modelos de gimnasio con geometría documentada. Por eso una incompatibilidad elimina ese ejercicio con esa asignación, no todas las máquinas genéricas de ese tipo. El usuario debe identificar el mismo equipo en los demás ejercicios donde lo utilice. La UI explica este alcance. Compatible y desconocido no conceden aptitud ni garantizan ajuste; no amplían la disponibilidad declarada en V19.

No se infiere compatibilidad por estatura, nombre comercial o edad. La asignación representa el equipo que el usuario usaría para ese ejercicio, no una búsqueda automática entre varias máquinas alternativas.

El catálogo previo no tenía relaciones verificadas de variantes. V20 deja su tabla vacía. Si se solicita variante sin relación, el original se omite y se muestra VARIANTE_SIN_RELACION. El sistema puede generar otros ejercicios, pero **no los presenta como equivalencias verificadas**. El soporte de una relación existente se comprueba con una fixture sintética, retirada al terminar. Para activar relaciones reales se necesita revisión del catálogo con procedencia y criterio profesional; no se inventaron en esta fase.

## 6. Integración con FastAPI y trazabilidad

El contrato interno de candidato añade preferencia opcional con valor por defecto 0, rango 0–2. Solicitudes anteriores siguen siendo válidas y mantienen el orden anterior cuando todas las preferencias son cero.

FastAPI anuncia reglasPreferencias=evaluacion-v1. Si Spring envía preferencias no neutras y el servicio no confirma esa capacidad, responde 502: no acepta silenciosamente un servicio antiguo que ignore la evaluación. El artefacto y sus predictores no cambian. No se reentrenó ni se añadieron datos al entrenamiento.

La versión de personalización Spring es personalizacion-v3. La traza añade declaraciones efectivamente consultadas, fecha/procedencia, IDs excluidos y variantes relacionadas. No copia la identificación libre del equipo. Ya registraba objetivos, grupos, nivel, tiempo y hash del modelo. Para repetir un experimento se deben fijar además versiones del catálogo/reglas y el historial de la fixture.

Los motivos distinguen exclusión, incompatibilidad, variante sin relación, consideración de relaciones y experiencia autodeclarada. Son explicaciones del proceso; no afirman que un desempate necesariamente alteró la rutina cuando el orden ya era el mismo.

## 7. Ejemplos contrafactuales observados

Fixture Chrome: objetivo ganar masa muscular, 90 minutos, avanzado, mismos datos restantes.

| Cambio | Resultado real |
|---|---|
| Sin evaluación | Press banca con barra entre ocho ejercicios |
| Evitar press banca con barra | Desaparece; la propuesta incluye press banca con mancuernas |
| Retirar declaración y guardar | Se recupera la lista inicial |
| Equipo concreto incompatible para press banca | Se excluye ese ejercicio; no todos los ejercicios de pecho |
| Solicitar variante sin relación verificada | Se excluye el original y se explica la ausencia de relación; los otros ejercicios no se certifican como variantes |
| “Puedo” sobre un ejercicio ya priorizado | Aparece el motivo; no se fuerza un cambio innecesario |
| Dos candidatos sintéticos estructuralmente iguales, preferencia 0→1 para el segundo | Python verifica que cambia el primer candidato seleccionado manteniendo los nueve predictores |
| Equipo limitado a corporal, inicio gradual desactivado/activado | Mismos cuatro ejercicios, tres→dos series |
| Añadir historial propio reciente | Cambian grupos y selección; una referencia de 25 kg se respalda con dos fechas comparables |

Todos los datos de prueba son sintéticos y sirven para verificar software, **no eficacia científica del entrenamiento**.

## 8. Matriz actualizada de atributos físicos

| Atributo | Valor disponible | Decisión legítima/contexto | Cambio efectivo actual | Qué falta y riesgo | Prueba |
|---|---|---|---|---|---|
| Edad | Edad calculada del nacimiento, nullable | Contextualizar información o un protocolo funcional apropiado | Orientación para mayores cuando eligieron inicio gradual; no modifica kg ni ejercicios por sí sola | No se conoce capacidad funcional. Evitar estereotipos cronológicos; un protocolo futuro requiere evidencia, fecha y evaluación adecuada | Contrafactual 20/45/70 con capacidad/contexto iguales conserva selección; verificar mensaje por separado |
| Peso | Peso registrado, nullable | Contexto de evolución corporal con condiciones comparables | No cambia la propuesta ni el desempate | Faltan variante corporal, asistencia, técnica, tolerancia y masa contemporánea para evaluar su aporte. No convertir masa en fuerza | Cambiar solo 50→80 kg conserva decisiones; futura ablación en datos longitudinales reales |
| Estatura | Estatura registrada, nullable | Contextualizar ajuste solo junto a modelo/rangos y comprobación individual | No excluye; la declaración explícita de ajuste sí excluye el ejercicio vinculado | Faltan geometría y dimensiones pertinentes. No usar talla total como sustituto de ajuste | 155→181 cm conserva decisiones; cambiar ajuste desconocido→incompatible excluye el ID asignado |
| Género declarado | Valor del perfil conservado, incluso histórico; nullable según contrato previo | Identidad y evaluación de equidad consentida | No modifica prioridad, ejercicios, series o kg | No mide fuerza, hormonas ni tolerancia. Evitar convertir categorías demográficas en capacidad | Hombre/Mujer, resto idéntico, conserva selección y ausencia de kg inventados |

Se mantienen recuperación y validaciones de perfil existentes. Ninguno de estos cuatro atributos es predictor del RF. Esta fase incorpora datos personales funcionales autodeclarados, pero **no convierte los cuatro atributos en requisitos de personalización predictiva cumplidos**.

## 9. Cobertura de pruebas A–R

| Escenarios | Evidencia |
|---|---|
| A sin evaluación | GET vacío, generación base e invariancia con lista vacía |
| B puede realizar | Campo contextual=1, prueba Python de desempate real, motivo visible en Chrome |
| C variante | Exclusión del original; caso sin relación; relación sintética verificada y exclusión prioritaria de su alternativa |
| D/E excluir/retirar | Rutina real cambia, no contiene el ID; retirada restaura lista |
| F/G equipo desconocido/incompatible | Desconocido conserva elegibilidad, incompatible elimina solo ejercicio vinculado; equipo no relacionado rechazado |
| H inicio gradual | Regresión de series y duración; Chrome compara mismos ejercicios |
| I historial muscular | Pruebas de exposición, secundarios, plan e aislamiento; Chrome con fixture |
| J/K cargas | Sin historial no hay kg; con dos fechas comparables hay referencia visible; evidencia insuficiente no produce cifra |
| L/M/N edad, peso, talla, género | Contrafactuales unitarios que varían un atributo por vez; estatura también vía API en integración |
| O aislamiento | Otra cuenta obtiene lista vacía y no altera declaraciones ni candidatos del propietario; historial ajeno no cambia resultados |
| P sin candidatos | Exclusión de todos los IDs activos → 422; ninguna relajación automática |
| Q Android | Endpoint anterior con grupos sigue generando incluso con exclusiones web; contrato de perfil legado preservado |
| R migración | V18→V19→V20, comparación completa de tablas previas, tablas nuevas vacías y validate de Flyway |

Además: duplicados, enums inválidos, IDs inexistentes, nulos, equipo no relacionado, retirada atómica, identificación obligatoria, JWT real de pruebas, fallos ML y detección de versión antigua.

## 10. Resultados y límites de la validación

- Web: 264 pruebas aprobadas. Compilación TypeScript/Vite aprobada. Lint de archivos nuevos/cambiados sin errores; formato del componente corregido con ESLint.
- Backend completo con PostgreSQL local y FastAPI: 374 contabilizadas, 371 aprobadas, 3 omitidas, cero fallos/errores.
- Integración inicial focalizada: 25 aprobadas.
- Python: 5 aprobadas, incluidos predictores intactos y límite del campo contextual.
- Chrome real: perfil, exclusión, retirada, capacidad, equipo incompatible, variante sin relación, guardado/descarte de rutina y regresión del historial. Español/claro/escritorio e inglés/oscuro/390px inspeccionados visualmente, sin desbordamiento horizontal ni controles nuevos sin etiqueta.
- Dos aserciones nuevas usaban get(...).exists(), que TypeScript rechaza; se corrigieron a find(...).exists(). Las pruebas funcionales habían pasado y la compilación posterior pasó.

Las tres omisiones de la suite completa son los dos navegadores generales opt-in previos y la rotación de demos. La prueba nueva de personalización Chrome sí se ejecutó. El login de esa prueba se inicializa con JWT de test y renovación interceptada: no es una comprobación end-to-end de Google Sign-In. Las suites de autenticación y perfil sí se ejecutan. No se probó el APK, Safari ni un lector de pantalla. No se conectó a cuentas demo de producción.

Las capturas y results.json están en fittrack-backend/target/personalizacion-browser. Los logs principales son target/fase2c-integracion.log, target/fase2c-final.log y target/fase2c-cierre.log. runtime.json se elimina tras la prueba. Los resultados de ejecuciones repetidas no deben sumarse como casos distintos.

## 11. Compatibilidad y limitaciones

Android conserva /jornada con grupos y el perfil legado. Las declaraciones nuevas son específicas del flujo automático web: Android todavía no las consume. No afirmar que las restricciones web ya protegen su generador antiguo.

Las reglas de exposición muscular siguen siendo heurísticas orientativas, no una medida fisiológica de recuperación. Las cargas son referencias históricas editables. Sin historial suficiente no se asignan kg. “Puedo” no prueba técnica y “no probado” no significa incapacidad.

La evaluación se aplica a la propuesta generada; la edición manual posterior sigue disponible. No se modificó el editor general para convertir preferencias revocables en restricciones globales de entrenamiento.

No hay catálogo real de variantes verificadas, antropometría de segmentos ni inventario completo de máquinas. La siguiente mejora no es inventar etiquetas: se necesita curar relaciones, identificar equipos y recoger capacidad/tolerancia observada con consentimiento.

## 12. Evaluación académica futura

Comparar reglas solas, RF actual + reglas y una arquitectura ampliada solo si existen etiquetas independientes. Fijar semillas, hash de artefacto, versión de catálogo y fixtures. Separar usuarios y tiempo entre entrenamiento/prueba. Evitar etiquetar relevancia mediante las mismas reglas que luego se “validan”; no entrenar capacidad real con demos sintéticas.

Medir violaciones de restricciones (objetivo cero), duplicados, presupuesto, cobertura, abstenciones y fidelidad de motivos. Para ranking: relevancia revisada, NDCG@k, precision@k y calibración cuando corresponda. Evaluar ablaciones por historial, experiencia y cada atributo físico, con intervalos por usuario y análisis de equidad. Las pruebas actuales demuestran comportamiento funcional, no eficacia, seguridad clínica ni mejora científica por demografía.

Se mantiene la matriz científica y las fuentes de REVISION_PERSONALIZACION_FISICA.md. No se introdujeron umbrales fisiológicos nuevos ni fórmulas de carga.

## 13. Archivos de 2C

Backend: EvaluacionEntrenamientoController.java, EvaluacionJornada.java, V20__evaluacion_inicial_web.sql; integración en RutinaIaController.java y versión en PersonalizacionJornada.java. Pruebas: FinalPostgresTests.java, PersonalizacionBrowserTests.java, PreferenciasMigrationTests.java.

Web: TrainingAssessment.vue, ProfileView.vue, i18n/es.json, i18n/en.json, tests/profile.test.ts y scripts/personalizacion-browser.cjs.

FastAPI: jornada.py y test_jornada.py. Documentación: FASE2C_EVALUACION_INICIAL.md. V19, campos de autenticación, configuración productiva y artefacto permanecen intactos.

## 14. Reproducción y prueba manual

Entorno de prueba utilizado: PostgreSQL desechable 127.0.0.1:55438/postgres con usuario ficticio fittrack_qa; FastAPI 127.0.0.1:58001; Spring de prueba 127.0.0.1:18080; frontend Chrome 127.0.0.1:18081. Los tests crean y retiran esquemas de prueba. No sustituir estas URLs por servicios de producción.

Desde fittrack-frontend: pnpm test y pnpm build.
Con los servicios y variables de test aisladas: mvnw.cmd -o "-Dtest=PersonalizacionJornadaTests,FinalPostgresTests,PreferenciasMigrationTests,PersonalizacionBrowserTests" test. Activar FITTRACK_JORNADA_QA=true y FITTRACK_PERSONALIZACION_BROWSER_QA=true solo en ese entorno. Python: .venv/Scripts/python.exe -m unittest test_jornada.py -q.

Para revisión manual con una cuenta exclusivamente local:
1. Abrir Perfil → Evaluación inicial. Puede estar vacía; el generador conserva solo objetivo/minutos/nivel.
2. Añadir press banca con barra, marcar evitar y guardar evaluación. Generar 90 minutos/avanzado/masa muscular y verificar ausencia y motivo.
3. Retirar declaración, guardar y repetir mismas entradas. El ejercicio puede volver a ser elegible; no se obliga su presencia si cambia el contexto.
4. Añadirlo con “Puedo realizarlo”: comprobar persistencia y explicación; no esperar que cambie siempre una rutina que ya lo priorizaba.
5. Seleccionar un equipo asociado, identificarlo y declarar incompatible. Verificar exclusión. Cambiar a desconocido no certifica ajuste, pero retira ese veto.
6. Pedir variante: actualmente, sin relaciones curadas, se excluye el original y se informa esa limitación.
7. Probar inicio gradual y disponibilidad existentes, guardar/descartar y editar notas de referencia.
8. Cambiar idioma y tema, usar teclado y ancho móvil. Guardar evaluación no debe enviar PUT al perfil principal.
9. Con otra cuenta local, comprobar lista vacía y resultados independientes.

## 15. Cierre final y estado de Git

Después de incorporar la detección de FastAPI antiguo y reforzar el CHECK de identificación de equipo, la ejecución focalizada final terminó con **26 pruebas aprobadas, cero fallos, cero errores y cero omisiones**. Incluyó Chrome real, contratos, contrafactuales y migración. La primera repetición de esta ampliación detectó un contador de errores esperado desactualizado (cinco en vez de seis); se ajustó para incluir el nuevo error controlado y la ejecución posterior pasó. No fue un fallo del generador.

La repetición final web confirmó **264 aprobadas**. Lint global continúa con un error vue/no-dupe-keys en GoogleSignIn.vue:14 y dos advertencias preexistentes del mismo archivo. Lint de todos los archivos web afectados por 2C pasó sin errores ni advertencias. No se corrigió código ajeno.

Commit HEAD: 952093b. Rama: codex/web-personalizacion-ia. **17 archivos de 2C pendientes, ninguno staged; ningún commit de 2C, push o despliegue.** git diff --check pasó. La comprobación de diff confirmó Flutter y modelos intactos. La búsqueda de patrones de secretos no encontró coincidencias en los archivos pendientes. Los servicios locales de pruebas se detuvieron y runtime.json con JWT temporal fue retirado.

Para repetir el cierre en este mismo equipo existe el artefacto local ignorado fittrack-backend/target/repetir-fase2c.ps1. Se ejecuta desde PowerShell y fija el directorio del backend; requiere el clúster desechable ya existente, dependencias instaladas y frontend compilado. Arranca y detiene PostgreSQL/FastAPI locales y ejecuta las cuatro clases focalizadas. No requiere credenciales de producción. Las instrucciones del apartado 14 permiten preparar una revisión manual sobre servicios y cuentas exclusivamente de prueba.

Inventario exacto de 2C respecto al commit de protección:

- fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/PersonalizacionJornada.java
- fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/RutinaIaController.java
- fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/FinalPostgresTests.java
- fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/PersonalizacionBrowserTests.java
- fittrack-backend/src/test/java/com/fittrack/backend/entrenamiento/PreferenciasMigrationTests.java
- fittrack-frontend/scripts/personalizacion-browser.cjs
- fittrack-frontend/src/i18n/en.json
- fittrack-frontend/src/i18n/es.json
- fittrack-frontend/src/tests/profile.test.ts
- fittrack-frontend/src/views/ProfileView.vue
- fittrack-ml/jornada.py
- fittrack-ml/test_jornada.py
- fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/EvaluacionJornada.java
- fittrack-backend/src/main/java/com/fittrack/backend/perfiles/EvaluacionEntrenamientoController.java
- fittrack-backend/src/main/resources/db/migration/V20__evaluacion_inicial_web.sql
- fittrack-frontend/src/components/TrainingAssessment.vue
- fittrack-ml/FASE2C_EVALUACION_INICIAL.md
