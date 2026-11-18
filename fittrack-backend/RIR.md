# RIR opcional — alcance y compatibilidad

V24 añade únicamente series_entrenamiento.rir SMALLINT nullable, validado entre 0 y 10. No asigna valores históricos. 0 es una respuesta declarada (ninguna repetición adicional percibida); NULL es desconocido. El límite 10 es un rango de captura del producto, no un umbral fisiológico ni una transformación a RPE. No se debe convertir una respuesta desconocida en cero.

El usuario, ejercicio, serie y fecha se resuelven mediante las relaciones existentes de serie → ejercicio de sesión → sesión del propietario, y fecha_registro/fecha_entrenamiento. No se duplican identificadores de usuario. Los permisos y bloqueos existentes se conservan. RIR por sí solo no completa una serie sin datos de ejecución.

La petición acepta rir opcional: omitirlo preserva un valor existente al editar; null lo borra; 0 lo guarda. Las solicitudes antiguas sin rir siguen siendo válidas. La respuesta añade el campo sin eliminar ni cambiar campos anteriores. Flutter no se modifica. Se rechazan decimales, cadenas, booleanos y enteros fuera del rango.

Spring recupera RIR solo de sesiones completadas del usuario autenticado. Usa la comparabilidad ya existente (fecha, ejercicio, repeticiones, carga, equipo/configuración y condiciones corporales). No compara descensos con series simples. Dentro de los últimos tres días de entrenamiento comparables, exige las respuestas de todas las series consideradas y al menos dos series por sesión, con dos días distintos o tres en el nivel principiante, reutilizando la política de evidencia existente. Son requisitos conservadores de calidad del producto; no umbrales clínicos validados.

Sin RIR: SIN_RIR. Con respuestas aisladas o faltantes: INSUFICIENTE. Sin comparabilidad: NO_COMPARABLE. Con evidencia repetida: REFERENCIA_REPETIDA, con mínimo/máximo observados, días, respuestas e IDs de series. No se completa ni estima ningún RIR ausente. La referencia cambia el contexto de esfuerzo presentado para revisar la propuesta; NO modifica series, repeticiones, descansos o kg. Se conserva la dosificación v1 y el RF con sus nueve predictores. No se califica un RIR alto/bajo como seguro ni se indica entrenar al fallo.

Procedencia: la literatura estudia RIR como estimación perceptiva, cuya precisión individual no es perfecta, no como medida objetiva de fuerza: [Zourdos et al., 2016](https://pubmed.ncbi.nlm.nih.gov/26049792/), [Steele et al., 2017](https://pubmed.ncbi.nlm.nih.gov/29204323/). Esos estudios no validan una progresión automática en FITTRACK.

Para modificar dosis a partir de RIR faltan validación longitudinal en la población de uso, reproducibilidad por ejercicio/nivel/condiciones, manejo de sesgos y respuestas contradictorias, reglas prospectivas evaluadas y confirmación técnica. Esta mejora incorpora captura y revisión contextual; se abstiene de automatizar progresión.
