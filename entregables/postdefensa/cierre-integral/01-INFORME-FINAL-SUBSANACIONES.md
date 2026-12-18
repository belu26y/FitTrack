# Cierre integral postdefensa

Fecha de verificación local: 18 de diciembre de 2026, Bolivia. Base de código `15a8fee`. Rama candidata `codex/postdefensa-cierre-integral`. Se conserva la historia de las etapas 3–6. La candidata tiene compilación local y documentación de publicación, con controles externos aún pendientes.

| Nº | Observación | Clasificación | Evidencia y alcance |
|---|---|---|---|
| 1 | Comparación inicial y progreso | ATENDIDA CON EVIDENCIA | Contrato y pruebas Spring por ejercicio/cuenta; Chrome con fixtures. Cambios de carga reportada, no adaptación física |
| 2 | Ayuda específica mediante IA | ATENDIDA TÉCNICAMENTE, CON VALIDACIÓN EXTERNA PENDIENTE | Matriz y ablación reproducible. Perfil, reglas e historial adaptan la propuesta. La prioridad RF cambia algunas elecciones, otras solo en orden. Falta medir utilidad con usuarios |
| 3 | Cantidad adecuada de datos | ATENDIDA TÉCNICAMENTE, CON VALIDACIÓN EXTERNA PENDIENTE | Curva de aprendizaje y reserva agrupada; 576 filas reconstruidas en desarrollo. El caso BAJA y la cobertura externa limitan la conclusión |
| 4 | Diagrama de componentes | ATENDIDA CON EVIDENCIA | SVG y fuente editable preparados. Falta insertarlos en el documento académico por su autora |
| 5 | Diagrama de despliegue | ATENDIDA CON EVIDENCIA | Topología y estados separados. Los IDs de despliegue y esquema productivo se confirman desde paneles antes de publicar |
| 6 | Retroalimentar el dataset | PARCIALMENTE ATENDIDA | Android, Admin, consentimiento, exportación y revocación verificados. Un candidato ficticio antes de revocar, cero después. Cero ejemplos reales nuevos confirmados, sin reentrenamiento ni actualización productiva |

Se añadió V37 al verificar que V36 no otorgaba permisos de los objetos nuevos al rol restringido documentado para Render. V37 conserva la migración anterior y limita permisos a las operaciones necesarias. Se añadió su prueba dirigida. Los módulos de progreso, recomendación y Android conservan la implementación anterior. No se accedió a datos protegidos ni se modificó producción o el documento académico.

[Casos y capturas](02-PERSONALIZACION-Y-PROGRESO.md) · [Dataset](03-DATASET-Y-EVALUACION-ML.md) · [Diagramas](04-ARQUITECTURA-Y-DIAGRAMAS.md) · [Pruebas](05-VALIDACION-INTEGRAL.md) · [Publicación](06-RELEASE-Y-DESPLIEGUE.md)
