# Mejora y versionado del dataset experimental

**Resultado.** La versión `v4-procedencia-1` conserva 900 filas, 747 combinaciones únicas y 83 estructuras, con 63 BAJA, 609 MEDIA y 228 ALTA. Se añadió una capa de procedencia sin alterar los nueve predictores ni la etiqueta respecto de la etapa 2. El programa verifica el orden y la equivalencia fila por fila con `DATASET_ML_COMPLETO` y `DATASET_ENTRENAMIENTO`. Se conservan los 100 ejercicios y los 153 registros con coincidencia estructural. La selección experimental de 576 filas caracterizó una curva y no autoriza descartar el resto.

`DATASET-EXPERIMENTAL-V4.csv` agrega procedencia sintética, origen de la etiqueta, prioridad de la rúbrica antes de revisión y estado de validación externa. Los informes de versión registran fecha efectiva con zona, conteos y SHA-256. Origen común: archivo maestro FITTRACK y normalización experimental de 63 tabuladores de la etapa 2. Hay 611 etiquetas de rúbrica base y 289 con revisión documentada en el libro; 21 cambian la clase sugerida. No se atribuye autoría individual a una revisión sin evidencia. No consta revisión profesional independiente.

Se incorporaron **cero ejemplos nuevos**. Las fuentes identificadas ayudan a escoger escenarios, pero no acreditan etiquetas nuevas ni facultan a atribuir significado al rendimiento real. Por eso se generó un dataset versionado de procedencia, no un archivo de ampliación ni una curva actualizada. La comparación reutiliza las mismas diez particiones internas agrupadas de la etapa 2; la reserva antigua se usa exclusivamente para describir sus errores ya registrados. No hubo ajuste nuevo ni prueba externa.

| Referencia histórica, CV interna agrupada | Accuracy | F1 macro ± DE | Recall BAJA | Recall MEDIA | Recall ALTA |
|---|---:|---:|---:|---:|---:|
| RF original | 0,9799 | 0,9597 ± 0,0472 | 0,9278 | 0,9819 | 0,9887 |
| RF depurado | 0,9779 | 0,9545 ± 0,0458 | 0,9333 | 0,9800 | 0,9827 |
| Rúbrica sin revisión | 0,9795 | 0,9292 ± 0,0517 | 0,6917 | 1,0000 | 1,0000 |
| Dummy mayoritario | 0,6802 | 0,2698 ± 0,0056 | 0,0000 | 1,0000 | 0,0000 |

`RESULTADOS-COMPARATIVOS.csv` contiene precisión, recall, balanced accuracy y variabilidad. En la reserva histórica, el candidato de 576 filas y 53 estructuras obtuvo accuracy 0,9591 y F1 macro 0,9279 con matriz BAJA–MEDIA–ALTA `[[9,3,0],[0,110,3],[0,1,45]]`. Este resultado acredita concordancia con la política sintética del libro. La rúbrica antes de revisión tiene accuracy parecida al RF y menor recall BAJA en los folds conservados. La tabla de revisión reproduce la etiqueta por construcción. No hay evidencia independiente de una ventaja en utilidad de recomendación.

Para obtenerla, formar un conjunto con familias inéditas cuya etiqueta provenga de dos evaluadores a ciegas respecto del RF y de la rúbrica. Medir desacuerdos antes de adjudicar. Separar reserva por familia y procedencia. Comparar contra reglas explícitas y Dummy, y repetir curvas solo si llegan nuevos grupos suficientes. El criterio debe considerar rendimiento por clase, cobertura y variabilidad. Permanece pendiente justificar suficiencia para escenarios externos.


