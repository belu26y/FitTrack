# FITTRACK: personalización verificada y límites

Validación del 19 de noviembre de 2026. Código funcional de referencia: `1b21f56354cf68ecc2ac4c07abe02add17041ecb`. El cierre inicial añadió pruebas y documentación. El cambio local posterior contexto-fisico-v1/dosificacion-v2 modifica ahora el generador automático y Vue, está probado y todavía NO está publicado; véase DOSIFICACION.md. La matriz local actual contiene 20 escenarios y pertenece a ese cambio posterior.

## Qué recibió cada componente

El formulario web solicita objetivo, minutos máximos y nivel confirmado. Spring obtiene el perfil del usuario autenticado, medición corporal fechada, declaraciones y equipo, planificación, exposiciones principales/secundarias y series históricas propias. No acepta un usuario arbitrario desde el formulario.

Spring envía a FastAPI solamente `objetivos`, `grupos` resueltos, `nivel`, `minutos` y `candidatos`. Cada candidato contiene identificador, código de catálogo, dificultad, músculos principales/secundarios y, cuando corresponde, `preferencia`. El nombre del catálogo puede viajar como metadato y no se utiliza como predictor. Edad, peso, estatura, género, series históricas y RIR no llegan como variables predictoras directas al Random Forest.

Random Forest clasifica prioridades con los nueve predictores existentes: OBJETIVO, NIVEL_EXPERIENCIA, GRUPO_MUSCULAR, TIPO_EJERCICIO, DIFICULTAD_EJERCICIO, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD y DEMANDA_ESTABILIDAD. FastAPI combina esa clasificación con cobertura, compatibilidad, variedad, preferencia contextual y desempate determinista. `preferencia` no es una décima variable del modelo. Spring conserva ese orden y aplica dosificacion-v1 después. La prueba contrasta el orden efectivo con `trazaRanking` y conserva los votos del modelo.

Artefacto sin modificar: SHA-256 `dd4d4172365e744c7cf5871a6abc976e0946467cc7c76a8666ad9e7aa7e4926f`.

## Tratamiento real de los datos

| Dato almacenado y consultado | Decisión actual en Spring | Qué no permite afirmar |
|---|---|---|
| Fecha de nacimiento en perfiles; edad derivada | Contexto trazado, sin modificación automática de dosis | No mide fuerza ni certifica capacidad o seguridad |
| Género declarado en perfiles | Contexto trazado; no modifica capacidad ni carga | No es predictor del RF ni causa de diferencias físicas inventadas |
| Estatura en perfiles | Contexto; un ajuste de equipo declarado incompatible puede excluir un ejercicio, independientemente de la talla | Sin dimensiones verificadas no se infiere compatibilidad de máquina por centímetros |
| Peso en mediciones corporales y peso de la sesión en configuraciones de carga | La medición actual fechada participa en la comparabilidad de ejecuciones corporales | No estima fuerza ni convierte peso corporal en una carga externa prescrita |
| Experiencia registrada y nivel confirmado | Punto de partida prudente según ambos; el nivel confirmado también llega al RF | Una etiqueta de nivel no acredita ejecución técnica |
| PUEDO / NO_PROBADO / VARIANTE y exclusiones, con fecha | Preferencias, exclusiones y dosificación por ejercicio; PUEDO no es certificación; NO_PROBADO indica familiarización | No es evaluación objetiva ni diagnóstico |
| Equipo disponible y configuración identificada | Filtra catálogo; impide trasladar cargas entre condiciones incompatibles | Una referencia de otro equipo no se vuelve una carga recomendada |
| Historial propio completado | Exposición principal/secundaria reciente, desempeño comparable y referencias históricas con procedencia | Completar una sesión no prueba que resultó fácil |
| RIR nullable por serie | Referencia subjetiva repetida cuando ya existe comparabilidad suficiente; abstención en los demás casos | No aumenta kg ni cambia numéricamente dosificacion-v1 |
| Objetivo | Estrategia de selección, rangos orientativos y predictor categórico del RF | No garantiza resultados físicos |

Las trazas distinguen dato presente, consultado, relevante, regla ejecutada, decisión modificada y evidencia faltante. Las ventanas y umbrales son políticas de producto versionadas, no umbrales clínicos validados. Véanse DOSIFICACION.md y RIR.md.

## Matriz controlada A–J: resultados reales locales

DemostracionIndividualTests usa HTTP Spring real, FastAPI local con el modelo existente y un esquema PostgreSQL aleatorio y desechable. Todos los casos usan ganar masa muscular, máximo 45 minutos e INTERMEDIO; disponibilidad de tres días y ausencia de planes en todos los pares. Los perfiles comparten los demás atributos. Las fechas de historial comparable están fuera de la ventana de exposición reciente para no confundir esos efectos.

A carece de historial y declaraciones de capacidad. Es distinto de la cuenta de demo antigua llamada nuevo, que sí contiene declaraciones PUEDO. La prueba repite A antes y después de crear los demás usuarios para comprobar estabilidad y aislamiento. No exige que toda variable cause diferencias: edad, estatura, género y RIR conservan los números cuando corresponde.

| Caso | Comparación y única variable | Resultado observado |
|---|---|---|
| A | Base sin historial ni capacidad declarada | Cuatro ejercicios; 2 series de 8–10, 90 s, 23 min; sin referencias de carga |
| B | A más historial comparable de tres fechas | Mismos ejercicios; 3 series de 8–10, 90 s, 31 min; referencia histórica 25 kg con configuración y convención |
| C | A con equipo limitado a corporal | Otros ejercicios y grupos compatibles; 2 series de 8–10, 90 s, 23 min; sin kg inventados |
| D | A excluyendo un ejercicio seleccionado | Se sustituye ese ejercicio; dosis global equivalente; 23 min |
| E | A declarando PUEDO en un solo ejercicio | Solo ese ejercicio pasa de 8–10 a 8–12; 2 series; 23 min redondeados; no certifica fuerza |
| F | E con NO_PROBADO en ese mismo ejercicio | Ese ejercicio pasa a 1 serie de 6–8; los otros conservan su dosis; 21 min |
| G | B con carga histórica 20 en lugar de 25 kg, mismas condiciones | Referencias de 20 kg; mismos ejercicios y dosificación; 31 min; no progresión |
| H | B con RIR repetido 0; comparación adicional con RIR 4 | REFERENCIA_REPETIDA describe el esfuerzo; mismos ejercicios, series, repeticiones, descansos y kg |
| I | A con exposición reciente de pecho y secundarios, mediante series con descensos | Cambian selección y grupos: sale pecho y entra glúteos; 23 min. Esas series no aportan historia comparable de series simples |
| J | Dos usuarios con historial corporal registrado en 70 kg; cambia solo la medición actual fechada de 70 a 80 kg | Mismos ejercicios; CONSISTENTE pasa a PESO_ACTUAL_DISTINTO; 3 a 2 series, 31 a 23 min. No convierte masa en kg de carga externa |
| Contexto | A cambiando por separado edad, estatura o género | Sin cambios en selección, dosis, descansos ni cargas |

Las diferencias prueban la ejecución de reglas del software con datos ficticios. No prueban su eficacia fisiológica. Las duraciones son estimaciones; 45 minutos es un límite, no una meta que se rellena agregando series.

La evidencia completa registra solicitud, respuesta, músculos principales/secundarios por ejercicio, equipo, controles de perfil y declaraciones, cargas, RIR, reglas aplicadas, referencias y ranking/votos de FastAPI. Se escribe en `target/demostracion-controlada/matriz-real.json`. No contiene contraseñas ni tokens de acceso.

## Reproducción de la matriz

Requiere el PostgreSQL desechable y FastAPI locales ya preparados; no apunta a Neon. Desde fittrack-backend, en PowerShell:

```powershell
$env:FITTRACK_TEST_DB_URL='jdbc:postgresql://127.0.0.1:55438/postgres'
$env:FITTRACK_TEST_DB_USER='fittrack_test'
$env:FITTRACK_DB_PASSWORD='TEST-ONLY-DISPOSABLE'
$env:FITTRACK_ML_API_KEY=''
$env:FITTRACK_PERSONALIZACION_CONTROLADA='true'
.\mvnw.cmd '-Dtest=DemostracionIndividualTests' test
```

La contraseña anterior es exclusivamente ficticia del clúster de pruebas existente. El test exige la URL local exacta, usa un esquema nuevo propio, aplica las migraciones solo allí y elimina únicamente ese esquema al terminar. El backend de prueba utiliza un puerto aleatorio, por lo que no reemplaza la demo interactiva. No habilitar esta bandera en despliegues.

## Alcance de regresión y pendientes

La ronda agrupada cubre autenticación local, tokens/renovación/logout, registro, verificación y reenvío, recuperación/restablecimiento, política Google y vinculación con tokens simulados, perfil, evaluación, planificación, entrenamiento, configuraciones de carga, RIR nullable/0/omitido, datos históricos, aislamiento, progreso, notificaciones y recordatorio tras tres fechas consecutivas completadas. Los proveedores de correo y Google se simulan en estas pruebas de contrato: no representan entrega externa ni OAuth real.

La evidencia pública de Chrome de esta misma sesión ya comprobó tres cuentas demo, login y restauración, generación real, páginas de perfil/rutinas/progreso/notificaciones, historial, RIR visible, ES/EN y temas, y responsive. Se reutiliza esa evidencia sin repetirla innecesariamente. Una comprobación pública adicional de solo lectura verificó preferencias, evaluación, historial/RIR, conexión Spring→FastAPI y 404 al consultar una sesión ajena. Las latencias de esa ronda fueron 191–746 ms; no se provocó un arranque frío ni se garantiza ese tiempo en Render Free.

Siguen pendientes OAuth y vinculación reales con una cuenta Google de prueba autorizada, y entrega/recepción real de correos con verificación, reenvío y restablecimiento. No se cambiaron contraseñas ni credenciales para probarlos. La vista de inicio pública sí cargó el botón Google real y habilitado.

No se identificó un defecto del generador que exigiera un parche funcional. Se corrigieron problemas del entorno/comprobador local: rol de prueba equivocado, serialización de un array JDBC en el informe, JAR sin manifiesto ejecutable y compilación Vue antigua apuntando al puerto 8080. El JAR se reconstruyó y Vue dispone de una salida local separada apuntando a 18080. Ninguno de esos cambios configura producción.

Falta validación prospectiva de las heurísticas, calidad/técnica de ejecución, medición individual de capacidad y consistencia del RIR antes de afirmar eficacia o automatizar progresiones. No se añadieron reglas físicas por edad, talla o género, nuevos modelos, datasets ni reentrenamiento.


## Resultado final de esta ejecución

- 329 pruebas Spring/JUnit seleccionadas aprobadas, incluidas 95 con PostgreSQL en la ronda recuperada; cero fallos, errores o saltos en los informes finales de esas 20 suites.
- 272 pruebas Vue aprobadas; TypeScript sin errores y compilación Vue local separada aprobada.
- 7 pruebas Python de jornada aprobadas; sin cambiar el RF ni su artefacto.
- Matriz A–J ampliada y tres controles físicos aprobados con Spring/FastAPI/PostgreSQL reales; JSON completo actualizado después de corregir la serialización del informe.
- Chrome local: cuatro logins reales, restauración, generación, edición, captura/persistencia/recarga de RIR 0 y desconocido, ES/EN, claro/oscuro y responsive; cero solicitudes a servicios remotos y cero excepciones JavaScript.
- Tema automático probado mediante controles reales: sigue oscuro/claro del sistema emulado y conserva la preferencia al recargar.
- Ronda pública adicional: lecturas correctas y aislamiento 404, sin nuevas escrituras de entrenamiento. La generación pública y los recorridos de Chrome públicos se comprobaron en la ronda anterior de esta misma sesión y no se repitieron.

Artefactos locales (ignorados por Git): target/demostracion-controlada/matriz-real.json, target/demostracion-postgres.log, target/demostracion-matriz-verificada.log, target/demostracion-vue.log, target/demostracion-python.log, target/demostracion-typescript.log, target/demostracion-build-local.log, target/demo-generador/validacion-rir-chrome.json y target/actualizacion-servicios/tema-automatico-local.json. El comprobador del tema automático se corrigió para cambiar primero de modo: el valor por defecto system no tiene por qué escribirse en localStorage antes de que cambie la selección.

No se ejecutó de nuevo el lint global conocido ni se corrigió el problema preexistente de GoogleSignIn.vue. No cambió código frontend. No se hizo push ni despliegue.
