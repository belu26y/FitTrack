# Pruebas y reproducción

| Alcance | Resultado | Registro |
|---|---|---|
| Spring completo con FastAPI real, PostgreSQL 18 desechable y perfil de pruebas | 501 detectadas, 480 aprobadas, 21 omitidas por condiciones de suite, cero fallos | [spring-final.log](spring-final.log) |
| Feedback dirigido y prueba final de tabulador | Aislamiento, 422 para vector incompleto, aceptación para nueve campos y revocación | [spring-feedback.log](spring-feedback.log) · [spring-feedback-trim.log](spring-feedback-trim.log) |
| Vue | 333 aprobadas | [vue.log](vue.log) |
| TypeScript y build Vite | Aprobados | [vue-build.log](vue-build.log) |
| Flutter | 30 aprobadas, copia aislada y dependencias offline | [flutter.log](flutter.log) |
| Jornada FastAPI | 8 aprobadas, incluyendo aportes RF, filtros y regresión | [fastapi.log](fastapi.log) |
| Exportación experimental anterior | 2 aprobadas, incluye integridad histórica y control de conflictos | [exportacion.log](exportacion.log) |
| Exportación de la cadena Spring | 1 fila sintética autorizada y 0 después de revocar | [autorizada](exportacion-AUTORIZADA.log) · [revocada](exportacion-REVOCADA.log) |
| Contrafactuales y auditoría de dataset | 10 configuraciones más voto aislado por nivel; 576 filas reconstruidas y 60 observaciones de curva reagrupadas | [verificacion.log](verificacion.log) |

La suite Spring se ejecutó antes del ajuste final de recorte de espacios y el caso dirigido se repitió después. Las pruebas de regresión incluyen endpoint de progreso, dataset histórico V2, explicación y trazabilidad de jornadas, V24 y aplicación de V36 en clúster temporal. Las 21 omisiones dependen de las banderas de la suite, incluidas automatizaciones de navegador y escenarios especiales. No se ejecutó Android en dispositivo. No hubo acceso a producción ni medición deportiva.

## Comandos

- Raíz del repositorio: `fittrack-ml/.venv/Scripts/python.exe -B -X utf8 entregables/postdefensa/etapa-06/verificar_etapa6.py`. Requiere el directorio local conservado `entregables/postdefensa/experimentos-ml/`. Reconstruye la selección y relee métricas sin ejecutar entrenamiento ni consultar la reserva para escoger modelos.
- `fittrack-frontend`: `pnpm test` y `pnpm build`. `fittrack-mobile`: `flutter pub get --offline`, `flutter gen-l10n`, `flutter test --no-pub` en copia temporal escribible para evitar atributos de OneDrive. `fittrack-ml`: `python -B -m unittest -v test_jornada`.
- `fittrack-backend`: `mvnw.cmd -o test`, con `FITTRACK_TEST_DB_URL`, `FITTRACK_TEST_DB_USER` y `FITTRACK_DB_PASSWORD` apuntando a un clúster local desechable. Para cubrir V24, la URL local usa `127.0.0.1` y base `postgres`. Para las jornadas, activar `FITTRACK_JORNADA_QA=true`, indicar `FITTRACK_ML_BASE_URL` en loopback e iniciar `uvicorn api_fittrack:app` con una clave ficticia coincidente en ambos procesos. Solo el clúster temporal recibió migraciones.
- Para evidencia del flujo, indicar la carpeta de salida mediante `FITTRACK_ETAPA6_EVIDENCIA` y ejecutar `mvnw.cmd -o '-Dtest=FinalPostgresTests#experienciaIaAislaConsentimientoRevisionYDuplicados' test`. Sus JSON contienen IDs ficticios de prueba. Ejecutar el exportador de etapa 5 con `--fixture FIXTURE-SPRING-AUTORIZADA.json` y con `--fixture FIXTURE-SPRING-REVOCADA.json`, respectivamente, `--salida` nueva, `--version` explícita y un `FITTRACK_EXPORT_HMAC` de prueba de al menos 32 caracteres. La reserva anterior y el dataset productivo permanecen intactos.

El checkpoint local de la etapa 5 es `b69486d`. Toda la etapa 6 se trabajó en `codex/postdefensa-etapa-06`. Los logs originales se conservan. Los informes previos sin seguimiento y los entregables ajenos se mantienen fuera del commit.
