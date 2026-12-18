# Personalización y progreso

Día conserva tiempo, músculos e iconos, ejercicios, series y distribución. Semana y Mes agregan por período. Todo el tiempo mantiene indicadores, resultados por ejercicio, evolución, mapa muscular, peso, constancia y récords. La comparación usa la primera y última sesión completadas con datos del ejercicio. Exige equivalencia para calcular cambio; si la última sesión no es comparable, muestra los extremos y explica la limitación. La base cero permite diferencia absoluta pero omite el porcentaje. Las pruebas cubren registro único, cuenta vacía, canceladas, unidades KG/LB, tiempo, disminución, igualdad y posible meseta. Las capturas son ejecuciones Chrome del build con API ficticia; Spring verifica por separado la API real en condiciones aisladas.

| Caso sintético validado | Resultado |
|---|---|
| Principiante sin historial, máquinas y peso corporal | Catálogo acotado por dificultad y equipo, sin inventar historial; selección de pecho igual con y sin RF (49, 51, 50, 54) |
| Intermedio con historial comparable | El control Spring de mismo ejercicio pasa de 2 series y hasta 12 reps a 3 y hasta 10; el historial no entra al clasificador |
| Avanzado, pecho e hipertrofia | Con mismos candidatos/reglas, híbrido 44, 56, 52, 46; referencia neutral 44, 56, 51, 45 |
| Intermedio, equipo distinto | Máquinas frente a barra/banco cambian el conjunto elegible. En ambos casos el bosque puede cambiar solo orden dentro del conjunto |
| Restricción sin alternativas | Spring devuelve 422 sin omitir el filtro. Historial ajeno no altera la jornada |

Los filtros usan nivel, equipo disponible, grupos y restricciones. Peso vigente y estatura solo condicionan comparabilidad y compatibilidad ergonómica respaldadas, con ajustes del equipo cuando corresponden. Edad y género no son predictores ni multiplicadores de intensidad. Las explicaciones en español e inglés describen condiciones de catálogo, selección y evidencia en términos de entrenamiento. Referencias de carga no obligan a incrementarla.

[Comparativa Chrome](evidencias/visual-increase-es-light.png) · [Extremos no comparables](evidencias/visual-different-en-dark.png) · [Registro único](evidencias/visual-single-es-light.png) · [Sin historial](evidencias/visual-empty-en-dark.png) · [Rutina nueva responsive](evidencias/movil-visual-explicacion-new-es.png) · [Historial responsive](evidencias/movil-visual-explicacion-history-en.png) · [Matriz y trazas de etapa 6](../etapa-06/02-MATRIZ-CASOS-INDIVIDUALES.csv)
