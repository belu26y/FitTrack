# Diseño para vincular recomendaciones con experiencias

La tabla actual `solicitudes_rutina_ia` ya guarda ID, traza, respuesta, hash de modelo y decisión de guardar/descartar. El diseño futuro debe capturar una versión inmutable de ejercicios propuestos más manifiesto modelo/dataset/reglas y un enlace a la versión editada. Registrar eventos con ID idempotente, hora, tipo (aceptado/sustituido/descartado), ejercicio original y nuevo cuando exista, y motivo opcional codificado. Vincular sesión completada y ejercicio efectivamente realizado cuando se pueda probar la relación con esa versión de rutina.

| Señal | Significado |
|---|---|
| Ejecución | Un ejercicio fue registrado en una sesión, con su modalidad y condiciones |
| Preferencia | El usuario eligió, cambió u omitió un ejercicio |
| Utilidad voluntaria | Valoración de propuesta y ejercicio, con opción de abstenerse |
| Etiqueta supervisada | Caso evaluado conforme a protocolo, procedencia y adjudicación verificables |

Guardar o completar no significa que la propuesta haya sido útil ni que produzca beneficio. La cohorte futura requiere consentimiento y criterios explícitos antes de extraer datos. Usar IDs seudonimizados y una zona analítica sin nombres, correos, texto libre ni atributos innecesarios. Separar permisos de acceso y permitir revocación y retención limitada. Al preparar un lote, versionar manifiesto, política de inclusión, deduplicación, etiquetas, corte temporal y huellas. Separar personas, familias, fechas y fuentes antes de evaluar. La promoción de un modelo requeriría revisión de resultados y aprobación explícita. En esta etapa el mecanismo queda diseñado, sin cambios de esquema, captura privada ni reentrenamiento.

