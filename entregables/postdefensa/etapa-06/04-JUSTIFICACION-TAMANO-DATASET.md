# Justificación del tamaño del dataset

Se verificaron directamente 900 filas de la hoja de entrenamiento, 100 ejercicios, 10 grupos musculares, 9 predictores y una etiqueta. Una fila es una combinación de ejercicio de catálogo, objetivo y nivel, evaluada mediante reglas y revisión interna de prioridad. Hay tres objetivos y tres niveles, con 300 filas por categoría y 100 por cruce objetivo–nivel. Cobertura muscular: espalda 135, glúteos 126, cuádriceps 126, pecho 117, hombros 90, bíceps 72, tríceps 72, isquiotibiales 72, pantorrillas 45 y abdominales 45. Las clases BAJA/MEDIA/ALTA contienen 63/609/228 filas. Los nueve atributos exactos se enumeran en el informe 01 y la auditoría JSON.

Se reconstruyó la reserva agrupada de 171 filas y el desarrollo de 729, verificando sus IDs y la separación de estructuras, ejercicios y predictores repetidos. Se reprodujo el subconjunto guardado con semilla 4200, por los **mismos 53 grupos y 576 filas**, que contienen 64 ejercicios y 477 combinaciones. Es el tamaño efectivo del tramo nominal del 80 % **del desarrollo**; representa 64 % de las 900 filas. Las fracciones de la curva se aplican a la porción de entrenamiento de cada fold. Por eso los tamaños por fold en el tramo del 80 % fueron 459–468.

| Fracción | F1 macro medio | DE entre diez observaciones |
|---:|---:|---:|
| 10 % | 0,7971 | 0,1000 |
| 20 % | 0,8914 | 0,0668 |
| 40 % | 0,9131 | 0,0539 |
| 60 % | 0,9492 | 0,0480 |
| 80 % | 0,9518 | 0,0476 |
| 100 % | 0,9545 | 0,0458 |

Se recalcularon las medias desde el CSV por fold; no se volvió a ajustar ni a evaluar contra la reserva. El salto de 80 % a 100 % fue de 0,0027. El 80 % cumplió el criterio previo de estabilidad, cobertura y recall BAJA en el desarrollo. El F1 de reserva conservado fue 0,9279 con recall BAJA de 0,75 (9 de 12). El conjunto de reserva representa seis músculos y sigue compartiendo procedencia de etiquetado con el desarrollo. La dispersión entre folds no equivale a incertidumbre clínica ni a muestras independientes.

576 filas son una referencia experimental defendible para **reproducir la rúbrica en este catálogo**. La evaluación no establece un mínimo universal de aprendizaje. Repetir las mismas reglas en más combinaciones podría inflar cantidad y mantener los mismos sesgos. Para ampliar se necesitan familias de ejercicios y personas independientes, cobertura de BAJA y de músculos escasos, etiquetas con procedencia y evaluación externa congelada. Se conserva el modelo de 900 filas y se evita descartar datos por la cifra del experimento.

[Auditoría y hashes](AUDITORIA-VERIFICADA.json) · [Resumen recalculado](CURVA-RESUMEN-VERIFICADO.csv)
