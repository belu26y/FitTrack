# Retroalimentación y actualización controlada

## Flujo comprobado

1. La solicitud de IA guarda la selección, el hash del modelo y el del workbook. La sesión de una rutina aceptada conserva el ID de esa recomendación. Se verificó con Spring y FastAPI locales.
2. Android guarda el entrenamiento por separado. El widget de prueba verifica que se pueda omitir, que la autorización inicial esté desmarcada y que un primer error permita reintentar. El backend exige sesión completada vinculada y cuenta propietaria, valida 1–5 estrellas y evita duplicados.
3. Solo una administración autenticada puede revisar. Se reprodujo la autorización de un caso ficticio, su evaluación y la decisión MEDIA con rúbrica; se rechazó el acceso ajeno, una razón incoherente y una traza incompleta.
4. La prueba Spring capturó una fila de la vista autorizada tras la revisión y volvió a leerla después de revocar. El mismo exportador de etapa 5 obtuvo **una fila MEDIA antes, cero eventos y cero filas después**. Las salidas tienen marca de fixture; el CSV contiene nueve predictores más etiqueta, y el manifiesto conserva procedencia y SHA-256. Los tests Python cubren además deduplicación y conflicto de etiquetas.
5. Revocar impide futuras lecturas y exportaciones sin invalidar la sesión completada. Una copia emitida antes no desaparece automáticamente. Para reutilizarla se debe actualizar el lote según la vigencia. La etiqueta exige criterio explícito; las estrellas siguen siendo percepción de utilidad.

## Corrección verificada

Antes, Spring podía aceptar un registro cuyo vector era un objeto incompleto; el exportador lo descartaba después. Se armonizó `ExperienciaIaController`: para marcar etiquetable y aceptar, la traza debe contener exactamente los nueve campos, con valores categóricos válidos tras quitar espacios periféricos. Se mantienen las comprobaciones de ejecución y hashes. El ensayo exige HTTP 422 para la traza de dos campos y éxito para la completa. Se verificó también una categoría con tabulador inicial. La exportación sigue comprobando la pareja de huellas exacta. La corrección no cambia el modelo, el ranking ni el esquema.

## Cuatro fuentes separadas

| Fuente | Uso y estado |
|---|---|
| Historial | 526 sesiones en el paquete sintético V2 para probar progreso; no alimentan etiquetas |
| Clasificación | 900 filas de escenarios etiquetados del catálogo para el artefacto original |
| Valoraciones y experiencias | Registros privados de operación, sujetos a autorización y revisión. Ejecutar o valorar no crea una etiqueta |
| Ejemplos preparados | Un candidato de demostración en fixture y cero reales acreditados en esta entrega |

Para una actualización futura se necesita evidencia real autorizada, revisada y agrupada por persona y estructura, junto con evaluación independiente. La dominada pronada avanzada sigue como caso prioritario. No se reentrenó.

[Manifiesto antes de revocar](exportacion-AUTORIZADA/MANIFIESTO.json) · [Manifiesto después de revocar](exportacion-REVOCADA/MANIFIESTO.json) · [Privacidad de la etapa 5](../etapa-05/INFORME-PRIVACIDAD-Y-TRAZABILIDAD.md)
