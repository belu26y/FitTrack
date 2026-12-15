# Metodología de comparabilidad

La consulta de `EntrenamientoRepository.comparacionHistorica` filtra por cuenta autenticada, ejercicio efectivamente realizado, fecha hasta el día local y estado COMPLETADO. Agrupa por sesión con al menos una serie registrada. Selecciona los extremos cronológicos por fecha, hora de cierre o de inicio e ID. Esto evita reemplazar el último registro con el mayor valor histórico. Dos sesiones el mismo día se ordenan por hora e ID. Una sesión muestra únicamente lo observado y cero sesiones producen un estado vacío. El texto distingue el total encontrado de las sesiones mostradas.

| Medida | Cálculo sobre series iniciales | Requisito adicional |
|---|---|---|
| Carga | Máxima carga registrada, convertida a kg por el sistema de captura | Igual perfil ordenado de repeticiones y tiempos |
| Repeticiones | Máximo de repeticiones por serie | Igual perfil ordenado de carga normalizada y tiempos |
| Volumen | Suma de kg × reps con kg positivos | Igual perfil ordenado de repeticiones y tiempos |
| Duración | Segundos acumulados de las series del ejercicio | Igual perfil ordenado de carga y repeticiones |

Para calcular diferencias se requieren métricas presentes en ambos extremos, igual cantidad de series, igual modalidad de registro y una configuración registrada uniforme y coincidente dentro de y entre sesiones. Esto incluye equipo, identidad, ajuste, convención, asistencia y peso corporal, cuando se consignaron. Con dos fichas ausentes, la equivalencia es solo del contexto registrado. Si uno de los extremos incluye segmentos adicionales, se muestran las métricas de las series principales sin diferencia. Esta decisión evita mezclar un esfuerzo con dropset y una serie simple. La consulta compara las secuencias de series, por lo que reordenar una dosis equivalente también puede impedir el cálculo. Las diferencias quedan reservadas a evidencia estricta y pueden omitirse aunque existan sesiones intermedias compatibles.

La diferencia es actual menos inicial. El porcentaje es diferencia dividida entre el valor inicial, multiplicada por 100 y redondeada a dos decimales. Con base cero solo se calcula la diferencia absoluta. Estable en la comparación significa igualdad de valores en las dos sesiones. Los umbrales de una tendencia de varias fechas siguen siendo los de `tendencias.sql`.

Sin carga externa se pueden comparar repeticiones o duración si sus demás condiciones coinciden. Cero explícito y carga ausente conservan significado distinto. El volumen externo no es una medida de esfuerzo corporal. La carga asentada, la equivalencia de registros y la regresión no demuestran un cambio de fuerza o una adaptación fisiológica.

