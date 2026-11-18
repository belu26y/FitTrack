# FITTRACK — Cierre de 2C y diseño de 2D
Fecha: 2026-11-18. Repositorio: C:/src/FITTRACK-web. Rama: codex/web-personalizacion-ia.
Estado: diseño para aprobación; ninguna implementación de 2D, adquisición de datasets ni reentrenamiento.

## 1. Cierre de Fase 2C

Commit local: **c3a48fd — feat(ai): add initial exercise capability assessment**, sobre 952093b. Contiene exactamente los 17 archivos revisados (837 inserciones, 15 eliminaciones). Inventario reproducible: git show --stat c3a48fd. El inventario detallado y la evidencia de ejecución están en FASE2C_EVALUACION_INICIAL.md; su sección 15 describe el estado anterior a este commit, no el estado actual.

Se revisaron cambios, V20, contratos y resultados existentes. git diff --check pasó; la búsqueda de patrones de secretos no encontró coincidencias en los archivos pendientes. No se incluyeron credenciales ni artefactos temporales conocidos. Esta búsqueda no equivale a una garantía exhaustiva de ausencia de secretos.

V20 crea dos tablas nuevas, sin UPDATE, DELETE ni relleno de datos históricos. Las variantes quedan vacías hasta su curación. La FK ON DELETE CASCADE afecta las nuevas evaluaciones si se elimina explícitamente un usuario; aplicar V20 no elimina usuarios ni historial. No se ejecutó una migración en este cierre.

Flutter y el artefacto del modelo permanecen sin cambios. El contrato Android legado de generación con grupos explícitos permanece intacto; no consume las nuevas declaraciones del flujo web. La compatibilidad comprobada es HTTP, no una nueva compilación/prueba de APK.

Evidencia revisada de 2C: 264 pruebas web aprobadas; backend 371 aprobadas y 3 omitidas; Python 5 aprobadas; TypeScript/build y Chrome local documentados. La ejecución final focalizada registró 26 aprobadas, sin errores ni omisiones; es un subconjunto/repetición, no se suma al total. El lint global conserva el error preexistente vue/no-dupe-keys en GoogleSignIn.vue:14 y dos advertencias; los archivos afectados pasaron su lint. No se repitieron estas suites durante esta tarea documental.

Tras el commit el árbol estaba limpio. Este documento es el único archivo nuevo previsto, sin commit. No se hizo push, despliegue ni conexión a producción.

## 2. Dictamen y alcance defendible

**Recomendación: alternativa 1 primero. No reentrenar todavía.** La infraestructura admite ampliar predictores, pero el dataset actual no permite demostrar que edad, peso, estatura o género mejoren recomendaciones individuales. Añadir columnas inventadas a sus 900 filas produciría evidencia circular.

Hoy se puede defender funcionalmente la selección por objetivo/nivel, restricciones declaradas, disponibilidad, historial y planificación, así como la trazabilidad de referencias históricas de carga. La recuperación es una heurística de exposición muscular; la evaluación inicial es autodeclarada. Ninguna constituye una medición clínica de recuperación, técnica o fuerza.

No están demostradas la eficacia física de las recomendaciones, su seguridad clínica, la superioridad sobre un profesional ni la contribución física de las cuatro características. La ausencia de diferencias arbitrarias por género es correcta: no se deben forzar para aparentar personalización.

## 3. Auditoría del Random Forest

Fuente local: fittrack-ml/dataset_fittrack_v1_final.xlsx; hoja DATASET_ENTRENAMIENTO, 900 filas de datos y 10 columnas. Catálogo EJERCICIOS: 100 ejercicios. Hojas complementarias incluyen reglas, revisiones y relaciones musculares/equipamiento. No son 900 personas ni 900 intervenciones observadas.

Predictores exactos:
OBJETIVO, NIVEL_EXPERIENCIA, GRUPO_MUSCULAR, TIPO_EJERCICIO, DIFICULTAD_EJERCICIO, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD.

Etiqueta: PRIORIDAD_FINAL; MEDIA 609, ALTA 228, BAJA 63. FUENTE_CRITERIO contiene combinaciones de reglas (por ejemplo R04,R11); CRITERIO_ETIQUETADO describe puntuaciones como nivel principiante con ejercicio intermedio e hipertrofia con compuesto. Las observaciones de revisión no establecen evaluación clínica independiente ni acreditación de revisores. Procedencia verificable: catálogo y reglas del proyecto; procedencia científica de cada juicio pendiente de trazabilidad documental.

Pipeline de 09_entrenar_modelo_final.py: OneHotEncoder con categorías desconocidas ignoradas y RandomForestClassifier, 300 árboles, class_weight=balanced, random_state=42. El artefacto final se ajustó al conjunto completo. No se ejecutó este script ni los scripts de validación que entrenan modelos.

Hashes SHA-256 observados:
- Libro: 06ec4ed8858f399387db2395f5106f852524cb07e6c6ae3f2f8575a15e7297fd.
- modelos/modelo_prioridad_fittrack.joblib: dd4d4172365e744c7cf5871a6abc976e0946467cc7c76a8666ad9e7aa7e4926f.

Métricas preexistentes documentadas en INTEGRACION_IA.md, **no recalculadas**:

| Evaluación | Accuracy | Precision macro | Recall macro | F1 macro |
|---|---:|---:|---:|---:|
| Validación estructural agrupada, 5 folds | 0.9878 (889/900) | 0.9626 | 0.9921 | 0.9765 |
| Separación anterior por ID de ejercicio | 0.9833 | 0.9333 | 0.9919 | 0.9588 |

F1 ponderado estructural: 0.9879. Matriz estructural, filas reales y columnas predichas, orden BAJA/MEDIA/ALTA:

| | BAJA | MEDIA | ALTA |
|---|---:|---:|---:|
| BAJA | 63 | 0 | 0 |
| MEDIA | 7 | 600 | 2 |
| ALTA | 0 | 2 | 226 |

La separación anterior dejaba cinco estructuras compartidas entre entrenamiento y evaluación. Agrupar estructuras reduce esa fuga, pero no crea observaciones independientes de personas. El acierto 900/900 del artefacto sobre sus propios datos de entrenamiento es resustitución. La clase mayoritaria alcanza 609/900 = 67.67% de accuracy; no basta compararse solo con ella, también debe incluirse el etiquetador determinista.

Riesgos: aprender/reproducir reglas en lugar de respuesta individual, desbalance, selección de modelo sobre un único corpus y evaluación circular. El historial demo sintético sirve para ingeniería y regresión, no para probar adaptación fisiológica ni entrenar nuevos atributos físicos.

**Viabilidad de ampliación:** conservar RF como familia es técnicamente posible; científicamente requiere una nueva unidad persona–ejercicio–momento y etiquetas independientes. No unir registros de personas distintas mediante coincidencias de edad, género o grupo muscular. Un dataset de reconocimiento de movimientos no proporciona automáticamente etiquetas de adecuación o progresión.

## 4. Fuentes externas examinadas

Se consultaron páginas, metadatos y publicaciones; no se descargaron archivos de datasets. Las cifras son del recurso consultado, no un recuento local. Una licencia del artículo o del software no se transfiere al dataset. “Licencia pendiente” bloquea incorporación, aunque la página diga abierto.

| Fuente y procedencia | Tamaño y variables | Licencia/condiciones comprobadas | Utilidad real y limitaciones |
|---|---|---|---|
| [Aalborg, pruebas 3–7RM, 2019](https://zenodo.org/records/3253731) | 28 personas sanas, 15 ejercicios; kg, repeticiones y medidas antropométricas | La página consultada no expone el identificador de licencia; verificar antes de adquirir | Prioridad alta para auditar relaciones observadas y unidades. Muestra pequeña y pruebas máximas; no valida kg iniciales, progresión longitudinal ni prioridad individual de todos los ejercicios. |
| [Wiedenmann et al., RIR, 2026](https://link.springer.com/article/10.1186/s13102-026-01997-y) | 26 personas: 13 jóvenes y 13 mayores; seis sesiones; press banca/prensa, cargas relativas y RIR estimado frente a repeticiones restantes observadas | Artículo enlaza [Zenodo](https://doi.org/10.5281/zenodo.18506148); acceso al registro falló, licencia del dataset pendiente | Prioridad alta para estudiar fiabilidad del esfuerzo declarado. Encontró mejora con práctica sin evidencia de diferencia por grupo etario en esa muestra. No generalizar a todos los ejercicios ni convertir el protocolo al fallo en una función de FITTRACK. |
| [Třebický et al., Scientific Data, 2026](https://www.nature.com/articles/s41597-026-07094-6) | 128 adultos centroeuropeos, 18–40 años; antropometría, composición, fuerza, flexibilidad, estabilidad y capacidad aeróbica | Notas: investigación científica no comercial, prohibición de reidentificar. Licencia exacta de [OSF](https://doi.org/10.17605/OSF.IO/EFD2M) pendiente; artículo CC BY-NC-ND no sustituye la del dato | Permite hipótesis y evaluación de protocolos. Sesgo de población joven/local; asociaciones transversales no prueban efectos del entrenamiento. No mezclar sexo del estudio con género declarado. |
| [OpenPowerlifting, datos](https://openpowerlifting.gitlab.io/opl-csv/bulk-csv.html) y [diccionario](https://openpowerlifting.gitlab.io/opl-csv/bulk-csv-docs.html) | Snapshot 2026-11-14: 4,067,855 registros de competición; edad cuando disponible, masa corporal, categoría sexual, intentos y fechas | Datos de [dominio público](https://old.openpowerlifting.org/data.html); la licencia del código es distinta | Gran volumen, pero filas no equivalen a personas independientes. Solo población competitiva y levantamientos específicos. “Equipment” es categoría de competición, no ajuste de una máquina; “Sex” no es género declarado. Sin altura ni prescripción cotidiana. No derivar cargas iniciales. |
| [UCI, Weight Lifting Exercises monitored with IMUs](https://archive.ics.uci.edu/dataset/273/weight%2Blifting%2Bexercises%2Bmonitored%2Bwith%2Binertial%2Bmeasuremen) | 39,242 instancias de sensores, seis participantes; cinco modos de ejecutar curl | CC BY 4.0 | Clasificación de ejecución, no recomendación individual. Las ventanas correlacionadas no son personas; cobertura corporal limitada. No compatible directamente con PRIORIDAD_FINAL. |
| [MM-Fit](https://mmfit.github.io/) y [registro de vídeos](https://zenodo.org/records/7672767) | Más de 800 minutos; IMU, vídeo/profundidad, pose y frecuencia cardiaca; diez ejercicios. Registro describe 20 sesiones pero lista w00–w20: discrepancia por resolver | Licencia del dato no verificada en metadatos consultados | Potencial registro automático de actividad, no etiquetas de adecuación. Multimodalidad costosa; no aporta por sí sola progresión segura. No se propone implementar otro modelo. |
| [OpenCap, publicación primaria](https://doi.org/10.1371/journal.pcbi.1011462) | Validación de laboratorio de 10 personas y estudio de campo de 100; cinemática/cinética a partir de vídeo y mediciones de referencia | Código abierto no implica licencia universal de datos/vídeos; [registro SimTK](https://simtk.org/projects/opencap) no accesible en la consulta | Posible investigación futura de rango de movimiento medido. No establece qué rutina es adecuada ni respuesta longitudinal. Requeriría protocolo y consentimiento específicos. |

La [actualización ACSM de 2026](https://acsm.org/resistance-training-guidelines-update-2026/) respalda adaptar el entrenamiento a objetivos y circunstancias individuales. Es orientación científica, no un dataset de personas ni una fórmula para asignar kg por demografía.

Ninguna fuente anterior resuelve adecuación de todas las máquinas de FITTRACK. Se necesitan modelo exacto, manual del fabricante, ajustes disponibles y confirmación individual; tamaño muestral de un manual no aplica y no debe asumirse licencia para redistribuirlo. Hasta identificar equipos concretos, conservar la declaración del usuario, sin inferir incompatibilidad por altura.

Prioridad propuesta para una **solicitud posterior** de adquisición: metadatos/licencia y tablas de Aalborg; luego RIR para esfuerzo observado. Justificar archivos y variables mínimos, autorización y uso antes de descargar. No se solicita ni presupone autorización aquí. OSF queda condicionado a sus restricciones; UCI/MM-Fit/OpenCap no son prioritarios para el RF de prioridades.

## 5. Matriz de las cuatro características

Las contribuciones siguientes son hipótesis de diseño, no efectos demostrados en FITTRACK. “Sexo” en un estudio, categoría deportiva y género declarado son variables diferentes.

| Aspecto solicitado | Edad | Peso corporal | Estatura | Género declarado |
|---|---|---|---|---|
| 1. Uso actual | Mensaje para >=65 años en contexto gradual; no predictor RF ni estimación de fuerza | Perfil; no predictor ni ajuste físico demostrado | Perfil; no predictor ni ajuste físico demostrado | Perfil web obligatorio; no predictor ni multiplicador |
| 2. Aporte posible | Contextualizar protocolo y calidad de evidencia, sin sustituir capacidad | Contexto longitudinal y comparabilidad en ejercicios con componente corporal | Contexto para ajuste observado de equipo y alcance | Auditoría de equidad; no hay justificación actual para modificar rutina |
| 3. Variables adicionales | Capacidad, práctica, tolerancia, fecha y protocolo de evaluación | Fecha/unidad, ejercicio, variante, asistencia, equipo, reps y esfuerzo | Equipo/modelo, ajustes, segmentos/alcance si realmente medidos, ROM observado | Definición de variable, consentimiento y suficiente representación; nunca inferir sexo fisiológico |
| 4. Evidencia disponible | Estudio RIR: no apoya penalización universal por edad | Aalborg y competición aportan observaciones; falta transferencia a población FITTRACK | Estudios antropométricos/biomecánicos permiten hipótesis; no validan umbral global de altura | Las fuentes con sexo no validan usar género declarado como proxy de fuerza |
| 5. Sesgo principal | Edad como sustituto de incapacidad; extrapolar entre poblaciones | Estigma corporal, confundir masa con composición/fuerza | Excluir personas por talla sin medir ajuste | Estereotipos, proxies fisiológicos, desigualdad por categoría |
| 6. Regla justificable | Explicar límites del protocolo; adaptar por capacidad observada. No reducir kg solo por edad | No comparar referencias si cambia la modalidad/asistencia; registrar contexto corporal sin fórmula automática | Respetar incompatibilidad confirmada de máquina concreta; nunca “alto/bajo = ejercicio prohibido” | Mantener igual propuesta si solo cambia género y no hay evidencia causal/contextual adicional |
| 7. Datos nuevos | Repetidos y diversos por edad; evaluación independiente | Mediciones temporales vinculadas a series comparables | Ajuste real y resultados por modelo, no talla aislada | Datos consentidos para auditoría; no recolectarlos como supuesto rendimiento |
| 8. Posible RF | Candidato condicional, no incorporación actual | Candidato condicional para objetivo definido; no predecir kg con estas 900 filas | Solo si añade información más allá de ajuste/medidas directas | Excluir como predictor por ahora; auditoría separada |
| 9. Experimento | Ablación edad con capacidad/historial constantes y validación por usuarios | Ablación masa y fecha; sensibilidad por ejercicio corporal/carga externa | Comparar talla vs ajuste directo vs ambos; equipos no vistos | Contrafactual de género con mismos datos y auditoría de disparidades/etiquetado |
| 10. Retener/descartar | Retener solo mejora independiente estable sin daño por subgrupo; descartar si es proxy redundante | Retener si aporta mejora fuera de muestra y contexto comparable; descartar si genera kg arbitrarios | Retener si mejora ajuste real generalizable; descartar si medidas directas lo explican | Mantener fuera salvo nueva justificación ética/científica y mejora no discriminatoria; un aumento de accuracy solo no basta |

No se impondrán diferencias en todas las rutinas: un atributo irrelevante para una decisión concreta debe poder no cambiar el resultado.

## 6. Dos alternativas

| Criterio | 1. RF actual + motor individual mejorado (recomendada) | 2. RF ampliado |
|---|---|---|
| Calidad esperable | Más fidelidad a capacidad y restricciones, por comprobar; no promesa de eficacia | Mejora incierta hasta evaluación independiente |
| Datos | Declaraciones 2C, historial; completar calidad/procedencia y catálogo de variantes | Observaciones persona–ejercicio–momento, covariables anteriores a decisión y etiquetas independientes |
| Complejidad | Moderada, reglas pequeñas y trazables | Alta: corpus, revisión de etiquetas, validación agrupada y versionado |
| Sesgo | Reglas explícitas auditables, pero declaraciones y catálogo pueden sesgar | Puede aprender proxies y sesgo de selección; más difícil de detectar |
| Reproducibilidad | Fixtures, versiones de reglas/catálogo y contexto congelado | Además manifiesto, hashes, particiones, semillas y pipeline de entrenamiento |
| Compatibilidad | RF y contrato antiguo intactos; mejoras web versionadas | Mantener artefacto/endpoint anteriores y adaptador explícito para versión nueva |
| Tiempo orientativo | 2–4 semanas de ingeniería tras aprobar alcance y catálogo; no compromiso | 6–10 semanas de ingeniería después de tener corpus apto; conseguir datos puede tardar meses o no resultar viable |
| Defensa académica | Contrafactuales, ablations de reglas, relevancia independiente y límites explícitos | Todo lo anterior más generalización a usuarios no vistos, contribución incremental y análisis de equidad |

Estimaciones de planificación, no resultados ni garantías.

Con datos actuales: fortalecer trazabilidad, manejo de ausencia/antigüedad, comparación de cargas del mismo ejercicio/configuración, restricciones de equipo confirmadas y explicación de selección. Curar variantes requiere evidencia externa; no inventarlas. El historial puede sustentar una referencia editable, no un incremento automático.

Información adicional mínima a estudiar: fecha y contexto de capacidad, variante/configuración, series realmente completadas, kg y convención de carga, reps, esfuerzo percibido con familiarización y procedencia. Registrar “no probado”, “desconocido” y ausencia de datos separadamente. Feedback de tolerancia no debe convertirse en diagnóstico. Recoger solo lo necesario con consentimiento y política de conservación.

Si se amplía el dataset: distinguir etiqueta de prioridad/adecuación revisada por expertos de resultado observado (completado, esfuerzo, abandono). No convertir “completado” en “seguro” ni copiar reglas como verdad independiente. Dos revisores con rúbrica, desacuerdos documentados y acuerdo interevaluador; evaluar primero sin ver la propuesta del sistema. Una etiqueta nueva exige definición y versión, aunque conserve tres categorías.

## 7. Diseño técnico propuesto, sin implementar

Puntos de intervención futuros (rutas relativas a este repositorio):

| Área | Archivos/puntos existentes | Cambio propuesto |
|---|---|---|
| Contexto Spring | fittrack-backend/src/main/java/com/fittrack/backend/entrenamiento/PersonalizacionJornada.java; EvaluacionJornada.java | Separar dato observado/autodeclarado/inferido, fecha, ausencia y motivos. Mantener filtros antes del ranking. |
| Orquestación | mismo directorio, RutinaIaController.java | Capturar contexto reproducible de generación web; no confiar en perfil arbitrario enviado por cliente; conservar ruta Android. |
| Evaluación | fittrack-backend/src/main/java/com/fittrack/backend/perfiles/EvaluacionEntrenamientoController.java | Solo si se aprueba nueva captura: ampliar contrato web con campos opcionales y validación de propiedad/unidades, sin hacer obligatorios datos que Android no envía. |
| Interfaz | fittrack-frontend/src/components/TrainingAssessment.vue; src/views/ProfileView.vue; src/i18n/es.json y en.json | Aclarar procedencia y vigencia; nueva captura solo tras concretar el protocolo. Generación conserva objetivo/minutos/nivel. |
| Ranking FastAPI | fittrack-ml/jornada.py y test_jornada.py | Alternativa 1 conserva nueve predictores y artefacto; versionar cualquier nueva regla/explicación. Alternativa 2 tendría esquema y artefacto nuevos, nunca sustitución silenciosa. |
| Evaluación científica | scripts nuevos de auditoría/evaluación, separados del entrenamiento | Manifiesto, etiquetas externas, splits persistidos, métricas y ablations. No ejecutar entrenamiento como efecto lateral de un test ordinario. |
| Persistencia eventual | nueva migración posterior a V20, solo si hay campos aprobados | Aditiva y nullable; nunca editar V20 aplicada ni rellenar demografía/capacidad inventada. Ensayar en PostgreSQL desechable. |
| Regresión | PersonalizacionJornadaTests, FinalPostgresTests, PreferenciasMigrationTests, PersonalizacionBrowserTests; web tests/profile.test.ts | Ausencias, autorización, conservación histórica, contratos, contradicciones, equipo, referencias y explicaciones. |

El perfil incompleto no bloquea autenticación. El flujo web solicita completar lo estrictamente necesario o informa abstención; no fabrica capacidad ni kg. Edad/peso/altura ausentes no deben provocar errores técnicos ni cambios por defecto no declarados.

No enviar género al RF solo para cumplir un requisito. Para alternativa 1 no se necesita ampliar sus entradas. Si se aprueba alternativa 2: contrato versionado de features, rechazo explícito de combinaciones incompatibles, soporte paralelo del modelo anterior y pruebas de consumidor Spring/FastAPI. Errores 4xx de entrada se distinguen de servicio no disponible o versión incompatible; evitar degradación silenciosa que omita restricciones.

## 8. Protocolo de validación reproducible

### Comparaciones y particiones

Congelar antes de experimentar commits, hashes, catálogo, reglas, etiquetas, semillas, unidades, versión de dependencias y criterios de éxito.

A: RF actual. B: RF actual + personalización. C: RF ampliado, solo tras superar viabilidad. Incluir baselines de clase mayoritaria, reglas del etiquetador y selector determinista por objetivo/nivel. Para clasificación comparar mismo objetivo/etiquetas; el corpus de reglas actual y un corpus individual nuevo se informan por separado.

Para recomendaciones, A y B usan el mismo conjunto candidato permitido y presupuesto; una ablación sin filtros de seguridad se analiza únicamente offline y nunca se ofrece a usuarios. Comparar también B actual (2C) con B propuesto (2D), para atribuir mejora incremental y no a funciones ya existentes.

Separar personas completas entre entrenamiento/validación/prueba y reservar prueba final sin tocar. Dentro de entrenamiento, seleccionar hiperparámetros solo con validación agrupada. Con historial, construir features usando exclusivamente eventos anteriores a la solicitud. Evaluar aparte usuarios nuevos y seguimiento temporal de usuarios conocidos. En el corpus actual sin personas, mantener agrupación estructural; no presentarla como separación de usuarios. En ventanas sensoriales, agrupar sujeto y sesión.

El número mínimo de personas se define por precisión/potencia del efecto acordado, no por contar miles de series de pocas personas. Guardar identificadores seudónimos, particiones y exclusiones; no publicar datos sensibles.

### Métricas y criterios

| Dimensión | Prueba/medida |
|---|---|
| Clasificación | Accuracy, precision/recall/F1 por clase y macro, matriz de confusión, soporte y baseline; probabilidades solo con evaluación de calibración. |
| Recomendación | Precision@k/NDCG@k con relevancia independiente, aceptación con motivo, cobertura de catálogo elegible y cobertura por usuario; no premiar variedad inapropiada. |
| Capacidad/dificultad | Violaciones de restricciones y dificultad compatible según evaluación disponible; diferenciar rechazo, desconocido y falta de evidencia. |
| Tiempo | Estimación incluyendo trabajo, descanso y transiciones; proporción dentro del presupuesto y error frente a duración observada. |
| Recuperación | Consistencia con historial, músculos principales/secundarios y planificación; duplicados y contradicciones. Sin biomarcadores, resultado se llama cumplimiento de heurística, no recuperación fisiológica. |
| Cargas | Toda referencia debe tener usuario, ejercicio/configuración, unidad y fecha verificables. Cero kg inferidos solo por edad/peso/altura/género. Medir abstenciones correctas, vigencia y confusión entre referencia y prescripción. |
| Explicaciones | Cada motivo coincide con un dato/regla usada; no atribuir al RF características que no recibe. |
| Equidad | Métricas y abstenciones por subgrupo, con tamaño e intervalos; informar grupos insuficientes, no concluir igualdad por falta de potencia. |

Contrafactuales: mismo contexto/semilla cambiando únicamente género debe mantener propuesta bajo el diseño recomendado; cambiar altura sin dato de ajuste no inventa incompatibilidad; cambiar masa sin series comparables no crea kg; cambiar edad no implica pérdida de capacidad. En contraste, declarar equipo incompatible, retirar capacidad o añadir historial relevante debe cambiar elegibilidad/explicación cuando corresponda.

Ablaciones: retirar historial, capacidad, ajuste, planificación, cada atributo físico por separado y todos juntos; comparar con variables directas para detectar proxies redundantes. Reportar intervalos de confianza con remuestreo por persona, no por filas correlacionadas; ajustar comparaciones múltiples o marcar exploratorias.

Criterios propuestos para preregistro: cero violaciones de restricciones explícitas en fixtures, trazabilidad de 100% de referencias de carga, ausencia de regresión contractual y explicaciones fieles. Para calidad, acordar antes el margen mínimo útil y exigir mejora fuera de muestra con intervalo compatible con ese margen, sin deterioro material por subgrupo. No inventar ahora un umbral universal de F1 o número de usuarios. Pruebas funcionales perfectas no certifican seguridad clínica.

### Ejecución local futura

Usar PostgreSQL desechable y datos ficticios para integración; no usar Neon ni credenciales productivas. Verificar URL/puerto y aislamiento antes de migrar. Mantener pruebas RF existentes sin reentrenar. Ejecutar web tests/TypeScript/build, backend unitarias/integración, Python y Chrome; comprobar login/perfil/contrato Android por HTTP. Para análisis científico autorizado, trabajar con copias consentidas/seudonimizadas aisladas y un manifiesto reproducible.

Un eventual estudio prospectivo de eficacia o seguridad requiere protocolo ético, revisión profesional y consentimiento; no se deduce de accuracy ni se ejecuta como prueba automática de software.

## 9. Decisiones pendientes de aprobación

1. Aprobar primero la alternativa híbrida y un alcance pequeño de trazabilidad/calidad de observaciones, sin diferencias demográficas forzadas.
2. Resolver licencia/utilidad y autorizar expresamente adquisición mínima de datos externos seleccionados.
3. Aprobar rúbrica, revisores, protocolo de captura, privacidad y criterios de evaluación antes de recolectar datos.
4. Decidir reentrenamiento solo si existen etiquetas independientes y resultados de auditoría que lo justifiquen; conservar el modelo actual mientras tanto.

**No se implementó 2D, no se reentrenó, no se descargaron datasets, no se modificó Flutter ni producción y no se implementó la notificación de descanso.** Quedan pendientes licencias señaladas, catálogo real de variantes/equipos y evidencia individual suficiente. El requisito de contribución física demostrada de las cuatro características continúa abierto; el diseño establece cómo investigarlo y también cómo descartar un atributo si no aporta.
