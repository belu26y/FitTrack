# Entrega de FITTRACK 2A

## Contrato y compatibilidad

Spring agrega `ejercicios[].registrosAnteriores` a las respuestas de sesiones activas o pendientes al consultar, iniciar o sustituir un ejercicio. El campo usa el ID del ejercicio realizado y la última sesión completada de la cuenta autenticada. Los cambios de aplicación están en `EntrenamientoRepository.withPreviousSets` y sus llamadas desde `EntrenamientoService`. El contrato para guardar series y el esquema de PostgreSQL siguen vigentes.

Con el Spring anterior, Android 1.0.3 puede mostrar el temporizador y registrar series con el contrato existente. El panel de historial aparece cuando la API entrega el campo. Un arreglo vacío significa que la cuenta no tiene series previas de ese ejercicio. La misma regla se aplica al nuevo cliente Web.

## Validación antes de publicar

1. Anota los identificadores exactos de los despliegues sanos de Render y Vercel. Confirma qué revisión ejecuta cada servicio. La punta de Git por sí sola no identifica un despliegue.
2. Ejecuta `pnpm test` y `pnpm build` en el frontend. Ejecuta `flutter test` y comprueba firma, paquete y código de versión del APK contra 1.0.2.
3. Ejecuta las pruebas Spring con un PostgreSQL desechable. El caso `FinalPostgresTests#comparteSeriesPreviasPorCuentaYEjercicioRealizado` comprueba lectura cruzada, aislamiento por cuenta y sustituciones. La prueba dedicada a la migración V24 exige la instancia desechable del puerto 55438. Esta etapa agrega cero migraciones.
4. En un entorno de pruebas, inicia sesión por correo y Google. Comprueba perfil, ejercicios personalizados, rutinas manuales y con Random Forest, planificación, entrenamientos, progreso, historial y administración. Guarda series desde Web y Android con una cuenta sintética y consulta el resultado desde el otro cliente. Repite con otra cuenta y confirma el aislamiento. Prueba un ejercicio sin historial, uno sin carga, un cambio de ejercicio, el temporizador y el recordatorio Android de las 06:00.

## Orden y reversión

1. Con autorización, publica primero Spring en Render. Compara el estado de Flyway del entorno con la revisión de referencia antes de publicar. Si hay migraciones pendientes ajenas a esta etapa, detén el despliegue y revísalas aparte.
2. Confirma arranque, autorización, guardado de series y el nuevo campo con los clientes anteriores y nuevos en el entorno de validación. Después publica Web en Vercel con su configuración existente. Distribuye el APK firmado 1.0.3 tras aprobar esa validación.
3. Ante un fallo Web, restaura primero el despliegue Web anterior. Si falla Spring, restaura su despliegue anterior y comprueba de nuevo autenticación, sesión activa y guardado. La ausencia del campo oculta el panel en los clientes 2A. Conserva PostgreSQL y las series registradas durante el despliegue.
4. Para corregir un APK 1.0.3 ya instalado, compila el código Android del punto 1.0.2 con la firma original y un código de versión superior a 4. Mantén el mismo paquete y valida la instalación encima de 1.0.3, la sesión y los recordatorios. Un APK 1.0.2 intacto sirve como referencia y respaldo de distribución.

## Continuidad de Android tras la segunda etapa web

- Validar valores numéricos estrictamente. Exigir carga y repeticiones, admitir cero y decimales en la carga y limitar repeticiones a 50. Respetar la respuesta de perfil incompleto del generador de rutinas mediante IA.
- Reutilizar la consulta de sesiones y los contratos para agregar y registrar series. Integrar `DELETE /api/v1/sesiones/{id}/ejercicios/{ejercicio}/series/{numero}` para quitar una serie editable, conservar al menos una y aplicar la respuesta de sesión actualizada. El backend protege las sesiones cerradas y elimina los segmentos de la serie retirada.
- Mostrar felicitación al registrar la última serie de toda la sesión. Ofrecer «Guardar rutina» mediante el cierre existente y «Continuar editando». Reutilizar el resumen, el historial, los grupos musculares, el estado diario y la racha que devuelve el backend.
- Adaptar el resumen a los datos registrados y mostrar la fotografía junto al saludo. Reutilizar la API de foto de perfil y los códigos musculares de los ejercicios para las ilustraciones.
- Mostrar tarjetas compactas con bordes verde, rojo y azul y abrir el detalle en un diálogo. Reutilizar los contratos de listado, detalle incluido en la respuesta y lectura de notificaciones. Conservar el análisis y la generación existentes.
- Mantener el temporizador interactivo exclusivamente en Android. La duración programada mínima será de 180 segundos. Ofrecer pausa, reanudación, reinicio y salto voluntario.

## Permiso de producción para quitar series

El 7 de diciembre de 2026 se aplicó `GRANT DELETE ON TABLE public.series_entrenamiento TO fittrack_app_render` en la rama de producción de Neon. La verificación devolvió Flyway V34, historial exitoso y permiso efectivo. El rol ya contaba con los permisos de actualización requeridos para renumerar.

## Referencia vigente para el próximo despliegue

Este archivo conserva el alcance histórico de 2A. Para la candidata postdefensa y las migraciones V36–V37, seguir el [plan de publicación y recuperación del cierre](entregables/postdefensa/cierre-integral/06-RELEASE-Y-DESPLIEGUE.md). Registrar los despliegues sanos y la versión actual de Neon antes de autorizar la ventana.
