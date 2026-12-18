# Validación integral

Ejecución local del 18-12-2026 en Bolivia. Se reutilizaron la curva, la reserva, la matriz de la ablación y los registros de retroalimentación de las etapas previas. La ronda Spring inicial se repitió tras detectar la falta de permisos para el rol restringido.

| Validación | Resultado | Evidencia |
|---|---|---|
| Spring íntegro y JAR de candidata | **481 aprobadas**, 21 omitidas, cero fallos. FastAPI real en loopback y PostgreSQL 18 desechable | [spring-final.log](evidencias/spring-final.log) |
| V37 desde V36 | 1 dirigida aprobada. Otorga vinculación, registro, revisión y revocación, sin permiso de editar estrellas ni borrar evaluaciones | [spring-v37.log](evidencias/spring-v37.log) |
| Vue | **333 aprobadas**; TypeScript y Vite compilaron | [vue.log](evidencias/vue.log) · [web-build.log](evidencias/web-build.log) |
| Chrome de escritorio y responsive | 4 escenarios de progreso y 2 de rutinas a 430 px. Build real y proxy de respuestas sintéticas | [Progreso](evidencias/chrome-progreso.log) · [Responsive](evidencias/chrome-rutinas-final.log) |
| Flutter | **30 aprobadas** en copia aislada, incluidas valoraciones voluntarias y roles | [flutter.log](evidencias/flutter.log) |
| Android debug | APK de prueba compilada, luego de regenerar registro de plugins en la copia. Firma de release ausente | [android-debug-final.log](evidencias/android-debug-final.log) |
| Android en emulador API 37 | Compiló e instaló. La integración quedó incompleta: el fixture espera un botón de cierre de sesión que ahora está en el menú lateral. | [Registro](evidencias/android-integracion.log) |
| Python/FastAPI | **22 aprobadas**, incluidas 8 de jornada, y 9 omitidas al requerir importador PostgreSQL habilitado | [python.log](evidencias/python.log) |
| Exportación e historial sintético | **2 aprobadas**. Reglas de autorización, revocación, deduplicación, conflictos y coherencia cronológica | [experimentos.log](evidencias/experimentos.log) |

La suite Spring cubre autorización por cuenta y rol, fallo de ML, `V24`, `V36`, `V37`, regresión de progreso, personalización y revisión. El test dirigido actualizó un esquema desechable de V36 a V37 con un rol de referencia NOLOGIN. Los 21 omitidos dependen de banderas de la suite — navegador y otros escenarios optativos, incluidas tareas de demostración que no corresponden al cierre. No se renovaron credenciales.

Para repetir: PostgreSQL desechable con base `postgres` en loopback (V24), rol global de prueba `fittrack_app_render NOLOGIN`, `FITTRACK_V37_QA=true`, `FITTRACK_JORNADA_QA=true` y FastAPI local, luego `mvnw.cmd -o verify` desde backend. En Vue, `pnpm test` y `pnpm build`; scripts Chrome en `evidencias/` después del build, con `FITTRACK_VIEWPORT=430` para rutina responsive. En Flutter: `flutter pub get --offline`, `flutter gen-l10n`, `flutter test --no-pub`, en una copia con ARB escribibles. En ML: `python -B -m unittest discover -v` y, desde etapa 5, `python -B -m unittest -v test_experimentos`.

Los sondeos públicos se limitaron a HTTPS sin credenciales. La respuesta de salud y el build local no acreditan versiones publicadas ni configuración activa de Google/correo. Persiste el control sobre dispositivo físico, actualización con certificado original y verificación posterior al despliegue autorizado.
