# Resultados de pruebas

| Alcance | Resultado | Registro |
|---|---|---|
| Spring dirigido, PostgreSQL temporal, V36 y V24 | 41 aprobadas y cero omisiones | [spring-dirigidas-final.log](spring-dirigidas-final.log) |
| Suite Spring con FastAPI en loopback y PostgreSQL desechable | 500 reportadas, 479 aprobadas y 21 omitidas por sus condiciones. V24 incluida | [spring-suite-final.log](spring-suite-final.log) |
| Spring dirigido sobre el delta histórico V2 | 1 aprobada con cinco escenarios en PostgreSQL desechable | [spring-historial-v2.log](spring-historial-v2.log) |
| Vue | 333 aprobadas | [vue-test-final.log](vue-test-final.log) |
| TypeScript y build Web | Aprobados | [vue-build.log](vue-build.log) |
| Flutter completo en copia aislada | 30 aprobadas. Incluye omitir, permiso desmarcado, fallo y reintento | [flutter-suite-validada.log](flutter-suite-validada.log) |
| Python de recomendación original | 8 aprobadas | [python-jornada.log](python-jornada.log) |
| Experimentos Python | 2 aprobadas. Exportación con revocación, deduplicación y conflicto, e integridad del delta | [python-pruebas-final.log](python-pruebas-final.log) |
| Web visual | Revisión administrativa mediante fixture | [vue-visual.log](vue-visual.log) |

Las corridas definitivas anteriores no registraron fallos. Spring integró aislamiento, alta idempotente, rechazo de etiqueta incompatible, revocación, captura desde la sesión iniciada y continuidad de las etapas 3 y 4. Los intentos iniciales con incidencias de consulta SQL y configuración de las pruebas visuales se conservan como registros separados. El clúster desechable se inicializó con PostgreSQL 18 y se detuvo después de cada corrida. Las imágenes usan datos ficticios. Android se verificó con pruebas de widget, sin dispositivo ni APK de release.

## Reproducir

- Desde `fittrack-frontend`: `pnpm test` y `pnpm build`. Desde la raíz ejecutar `node entregables/postdefensa/etapa-05/evidencia-web.cjs` para capturar el panel con API ficticia.
- Desde `fittrack-mobile`: `flutter pub get --offline`, `flutter gen-l10n` y `flutter test --no-pub`. Si OneDrive bloquea activos, usar copia temporal de fuentes, assets, ARB, pruebas y lockfile. El directorio ARB debe ser escribible. Las variables de captura de la prueba son `FITTRACK_EVIDENCIA_ANDROID` (PNG), `FITTRACK_EVIDENCIA_TEXTO` (TTF del sistema) y `FITTRACK_EVIDENCIA_ICONOS` (MaterialIcons del SDK).
- Desde `fittrack-backend`: configurar `FITTRACK_TEST_DB_URL`, `FITTRACK_TEST_DB_USER` y `FITTRACK_DB_PASSWORD` para un PostgreSQL desechable en `127.0.0.1` con base `postgres` (requisito de V24) y ejecutar `mvnw.cmd -o test`. Para repetir la integración del generador, iniciar FastAPI local, configurar en ambos procesos una clave ficticia y apuntar `FITTRACK_ML_BASE_URL` a loopback con `FITTRACK_JORNADA_QA=true`.
- En el entorno Python del proyecto, desde esta carpeta: `python -B -m unittest -v test_experimentos`; `python ampliar_historial.py --fecha 2026-12-15 --salida otro-historial.json`. Para la demostración usar `python exportar_experiencias.py --fixture FIXTURE-EXPERIENCIAS.json --version fixture-v1 --salida otro-lote` y una clave de prueba de al menos 32 caracteres en `FITTRACK_EXPORT_HMAC`. Para un lote autorizado, usar `--postgres` con URL local, puerto y base explícitos, `PGOPTIONS` para el esquema de pruebas si corresponde y un destino fuera de Git. El proceso usa una transacción de solo lectura y omite secretos en la URL.

[Captura Web](visual-web-admin.png) · [Captura Android del widget](visual-android-widget.png)
