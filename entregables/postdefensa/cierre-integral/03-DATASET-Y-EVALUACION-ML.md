# Dataset y evaluación ML

El XLSX productivo conserva 900 filas de catálogo (100 ejercicios × 3 objetivos × 3 niveles), 747 combinaciones, 83 estructuras y 10 músculos. Cada fila tiene nueve predictores categóricos: objetivo, nivel, músculo, tipo, dificultad, patrón, modalidad, lateralidad y estabilidad. La etiqueta `PRIORIDAD_FINAL` distribuye BAJA 63, MEDIA 609 y ALTA 228. La procedencia es sintética mediante rúbrica: 611 casos sin revisión documentada, 289 revisados en el libro y 21 cambios de clase. No consta revisión profesional independiente. Espalda 135 filas, glúteos y cuádriceps 126 cada uno, pecho 117, hombros 90, bíceps, tríceps e isquiotibiales 72 cada uno, pantorrillas y abdominales 45 cada uno.

Se separaron 729 filas de desarrollo y 171 de reserva por estructura. Las fracciones de curva son del entrenamiento dentro de cada fold; la selección final al 80 % del desarrollo entero incluyó 576 filas de 53 estructuras. La estabilidad se juzgó por mejora marginal, dispersión, recall BAJA y cobertura muscular. La diferencia entre 80 % y 100 % es 0,0027 F1. La reserva del candidato dio F1 macro 0,9279: **9 de los 12 BAJA reales fueron predichos BAJA**, recall 0,75. Los otros tres fueron MEDIA y corresponden al mismo E012 bajo objetivos distintos. La reserva es interna a esta rúbrica y cubre seis músculos.

| Tramo | 10 % | 20 % | 40 % | 60 % | 80 % | 100 % |
|---|---:|---:|---:|---:|---:|---:|---:|
| F1 macro interno | 0,7971 | 0,8914 | 0,9131 | 0,9492 | 0,9518 | 0,9545 |

La curva justifica una referencia experimental dentro del dominio disponible. No prueba suficiencia universal. Ampliar requiere fuentes nuevas independientes, especial atención a BAJA y grupos poco cubiertos, rúbrica acordada y particiones por estructuras/personas. No se volvió a consultar la reserva para elegir modelos.

## Actualización

El último corte local verificado trajo cero experiencias reales autorizadas y revisadas. No se consultó producción. Se revisaron artefactos locales de etapas 4–6. El V4 experimental ya contiene los **63 recortes técnicos** de tabuladores y la procedencia de etiquetas, con las 900 filas aún presentes. En el cierre se añaden, corrigen o excluyen **cero filas nuevas**. El delta previo con una fila MEDIA es ficticio y desaparece tras revocación. Las 526 sesiones del historial sintético sirven para regresión de progreso. Ninguna fuente justifica una nueva versión material ni reentrenar. El conteo de solo lectura y la exportación vigente quedan ejecutables para el piloto, con fecha de recopilación y revisión preservadas en el historial operativo y fecha de creación en el manifiesto. La próxima evaluación debe incluir reserva nueva y desempeño por clase.

[Curva original de la etapa 2](../experimentos-ml/CURVA-APRENDIZAJE.png) · [Curva resumida verificable](../etapa-06/CURVA-RESUMEN-VERIFICADO.csv) · [V4 experimental](../etapa-04/DATASET-EXPERIMENTAL-V4.csv) · [Auditoría y hashes](../etapa-06/AUDITORIA-VERIFICADA.json) · [Conteo para piloto autorizado](release/conteo-piloto.sql)
