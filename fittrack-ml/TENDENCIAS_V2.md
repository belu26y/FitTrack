# Análisis de progreso: medianas relativas v2

## Método anterior

La versión v1 tomaba las sesiones completadas de los 84 días hasta la última sesión. Normalizaba la carga a kg usando la columna calculada por PostgreSQL. Calculaba la carga máxima por ejercicio entre tramos con kg y reps positivas y el volumen de cada sesión como la suma de kg × reps. Promediaba las sesiones de una misma fecha y aplicaba mínimos cuadrados ordinarios contra días calendario. Exigía 4 fechas en 14 días. Clasificaba progreso con pendiente positiva ajustada equivalente al 5 % de la media y R² ≥ 0,35; meseta de carga con 8 fechas en 42 días y cambio ajustado absoluto inferior al 3 %. El resto era estabilidad.

El 50 % provenía de solo cuatro comparaciones directas. Al reproducir v1, el hip thrust de Camila obtuvo +4,35 % de cambio ajustado (12 fechas, R² 0,436), por debajo del 5 %. Las mejoras en reps y volumen no entraban en esa señal. El volumen global de Lucía (+11,59 %, 36 fechas, R² 0,005) y Mariana (+27,14 %, 35 fechas, R² 0,029) superó el cambio requerido, pero falló el mínimo de R². El método anterior no separaba mejora por ejercicio de variación entre sesiones.

## Método actual

- Mantiene 84 días hasta la última sesión completada. Usa carga máxima, volumen externo, repeticiones del mejor tramo dentro del 5 % de la carga máxima de esa sesión y conteo de series distintas. Las repeticiones de sesiones de distinta carga no equivalen a una prueba a carga fija; el volumen y la carga acompañan la interpretación.
- Para ejercicio sin carga externa, usa repeticiones o segundos registrados y series. No asigna volumen de cero. Las series son evidencia de dosis y no bastan por sí solas para afirmar progreso. No se eliminan observaciones. Se comparan medianas del primer y último tercio, y se conservan pendiente y R² como diagnóstico.
- Con 4 fechas y 14 días, una señal de rendimiento mejora al subir 5 % respecto a su mediana inicial. El compuesto requiere al menos una señal favorable y ausencia de caída del 10 % en carga, volumen o duración. Un posible estancamiento requiere 8 fechas, 42 días y cambios inferiores al 5 % en las señales suficientes. Las demás combinaciones se guardan como estabilidad; esa categoría incluye señales mixtas.
- El grupo usa ejercicios donde es músculo principal. El grupo y el rendimiento general requieren dos ejercicios evaluables. Progreso si al menos la mitad mejora; meseta si más de la mitad se estanca. Cada ejercicio cuenta una vez por ámbito. No se suman kilos de distintos ejercicios para inferir progreso. El volumen global queda como indicador independiente.
- La frecuencia usa hasta 8 semanas completas, incluidas semanas sin sesiones. Exige 4 semanas y disponibilidad de perfil. Señala irregularidad con al menos dos semanas por debajo del 60 % de disponibilidad y una diferencia de dos sesiones entre la semana más y menos activa. Disponibilidad es un proxy de objetivo, no una prescripción. El resultado regular indica que no se activó la regla; no garantiza cumplimiento.
- Cooldown de 7 días por usuario, ejercicio o grupo y tipo. La meseta de carga puede notificarse si el compuesto queda estable; no dispara aviso de meseta cuando el compuesto progresa. La base conserva análisis por señal con V18.

## Validación independiente

Las etiquetas se leen únicamente en `23_validar_tendencias.py`, después de fijar el SQL. El evaluador consume el mismo SQL que Spring y no modifica PostgreSQL. Las métricas describen ejemplos sintéticos; no miden generalización ni eficacia clínica.

La carga de Camila pasó de 76,25 a 78,75 kg entre medianas; reps 9,5 a 10,5 y volumen 1921,25 a 2601,25 kg·rep. El compuesto sí indica progreso; la etiqueta estricta de carga sigue en desacuerdo. Mateo tiene carga plana de 50 kg, volumen 1025 a 1000 kg·rep y reps 7,5 a 7. Su carga muestra meseta y el compuesto queda estable.

Sobre 8 tendencias comparables, coinciden 6. Orden de clases: estabilidad, posible estancamiento, progreso. Matriz: `[[0,0,1],[0,2,0],[0,1,4]]`. Accuracy 0,75; precisión macro 0,49; recall macro 0,60; F1 macro 0,53. Adherencia: 0/1; Diego no activa la regla. No se reajustaron umbrales para corregir discrepancias.

Nicolás coincide en espalda y carga de sentadilla. Lucía coincide en volumen. Mariana coincide en rendimiento general de la ventana, que no aísla una fase inicial. Valentina sale progreso, en desacuerdo con la etiqueta global. Sofía no tuvo ejercicios insuficientes en la ventana observada. Andrés presenta meseta en cuádriceps, progreso en isquiotibiales y datos insuficientes en glúteos; no hay etiqueta directa de un grupo único. Gabriel no tiene clasificación equivalente a progreso temprano.

## Navegador

`fittrack-frontend/scripts/ia-browser.cjs` realiza login con el formulario real y reenvía peticiones al backend local. Camila editó y guardó una propuesta de FastAPI; Mateo abrió la notificación de press banca y volvió a Progreso. Con FastAPI detenido, Chrome mostró el aviso y no apareció una propuesta. El script lee la contraseña demo del entorno. Requiere frontend compilado, Spring en 18084 con origen 18085 permitido y FastAPI en 18086.

`GuardadoBrowserTests` conserva los clics reales, el guardado con y sin imagen y la verificación de duplicados. La prueba espera las opciones del catálogo y comprueba que los controles obligatorios se marcaron antes de intentar enviar. El fallo anterior se quedaba en el formulario sin emitir POST. No se cambió el módulo de ejercicios.
