# Fase 2D.3 — evidencia física verificable

Base local: 2d83ef6. La regla corporal se aplica después de ordenar la propuesta web. Su resultado decide si existe evidencia de ejecución comparable y qué explicación mostrar. No cambia por sí solo el ejercicio, el volumen ni los kg. La solicitud conserva objetivo, minutos y nivel.

## Registro y decisión

- El peso declarado como medido el día de la sesión se vincula a la fecha registrada de esa sesión. No hay fecha de medición independiente. El peso actual del perfil nunca rellena ese campo. La vigencia operativa de 42 fechas de calendario coincide con la ventana del historial de cargas y no es un umbral fisiológico.
- La ejecución corporal comparable exige el mismo ID de ejercicio realizado, la misma configuración declarada, pesos de sesión y asistencia iguales, y series simples con repeticiones entre el máximo propuesto y ese máximo más dos. Los datos justifican comparar condiciones registradas. No prueban equivalencia biomecánica ni seguridad.
- V22 permite declarar cero asistencia. NULL sigue significando asistencia desconocida. Una ejecución con carga externa positiva queda fuera de la comparación corporal. La referencia externa de 2D.2 sigue disponible para ejercicios pertinentes.
- Se exigen dos series coincidentes por sesión, en dos fechas distintas o tres para principiante, incluida la sesión más reciente. Variantes distintas, peso diferente o asistencia desconocida pueden reducir las fechas aceptadas y provocar abstención. Si falta evidencia se solicita un registro en condiciones comparables o se recuerda la posibilidad de usar una variante ya probada. La adaptación automática se mantiene ligada a la evaluación explícita y al catálogo de variantes curadas.
- La auditoría usa la versión personalizacion-v6, identifica las series, sesiones y fechas y explica las discrepancias por código. No copia el peso, la asistencia ni la descripción de la variante al resultado de la auditoría. FastAPI y sus nueve predictores conservan sus responsabilidades.

## Equipo y atributos del perfil

V20 ya registra tipo de equipo, identificador, comprobación individual, fecha de declaración y procedencia autodeclarada. La incompatibilidad explícita sigue excluyendo el ejercicio vinculado. Una declaración compatible conserva elegibilidad, sujeta a las demás reglas. Sin inventario de modelos y dimensiones documentadas no se puede deducir compatibilidad por estatura.

La estructura mínima futura es vincular el identificador registrado a una ficha de equipo con modelo, fuente documental y versión, ajuste medible y rango en unidad explícita. La comprobación requiere datos funcionales pertinentes como alcance, posición o recorrido observados y ajuste individual trazable. No se introduce una tabla vacía ni dimensiones ficticias.

La edad está disponible como contexto. Inicio gradual, nivel, capacidad y disponibilidad intervienen según sus propias reglas. No se agrega un umbral cronológico. El género web mantiene Hombre/Mujer y su validación. Una futura auditoría de equidad puede comparar proporciones de abstención, exclusiones y utilidad de las propuestas con datos consentidos, tamaños por grupo e incertidumbre. Género declarado y medidas fisiológicas son variables diferentes. No se agrega género al ranking ni se recopilan datos para esa auditoría en esta fase.

## Evidencia de pruebas

| Entrada o cambio aislado | Regla | Decisión esperada |
|---|---|---|
| 65 kg en dos sesiones, configuración igual, 0 kg de asistencia y 12 repeticiones | Coincidencia de evidencia y fechas | EVIDENCIA_CORPORAL, sin referencia externa |
| Cambiar 65 a 66 en la última sesión | Comparar peso medido por sesión | Ejecución conservada en dos días, con contexto distinto y sin comparación estricta |
| Fecha ausente, antigua o peso ausente | Vigencia y procedencia | Fecha inválida excluye la ejecución de la ventana. Peso ausente conserva ejecución y excluye comparación |
| Cambiar asistencia, cambiar variante o añadir carga externa | Comparar modalidad y condiciones | Abstención si las fechas coincidentes ya no alcanzan |
| Cambiar solo edad, género o estatura sin dimensiones del equipo | Las reglas usan capacidad y restricciones observadas | La selección no se altera por el atributo aislado |
| Comprobación individual incompatible | Filtro previo al ranking | Ejercicio excluido |
| Segundo usuario sin histórico | Consulta aislada por propietario | Sin evidencia de la primera cuenta |
| Guardado legado sin contexto, sin cambiar carga o unidad | Compatibilidad 2D.2 | Conserva configuración. Un null explícito o cambio de carga/unidad la invalida |

Para justificar un reentrenamiento harían falta observaciones individuales consentidas, mediciones con procedencia y tareas/etiquetas independientes, evaluación por usuario y tiempo y evidencia de mejora sobre el motor actual. Las pruebas ficticias acreditan el funcionamiento, no la eficacia física.
