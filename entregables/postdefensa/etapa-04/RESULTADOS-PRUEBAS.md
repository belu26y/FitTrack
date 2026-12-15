# Resultados de pruebas

| Validación | Resultado | Registro original |
|---|---|---|
| Spring dirigido, PostgreSQL local descartable y FastAPI real | 50 aprobadas, sin fallos ni omisiones | [spring-dirigidas.log](spring-dirigidas.log) |
| Vue | 333 aprobadas | [vue-test.log](vue-test.log) |
| TypeScript y compilación Web | Aprobadas mediante `pnpm build` | [vue-build.log](vue-build.log) |
| Flutter, suite completa en copia aislada | 29 aprobadas. Incluye apertura del bloque de motivos en ES/EN, motivo desconocido omitido y flujo de guardado existente | [flutter-aislado-suite.log](flutter-aislado-suite.log) |
| Python, jornada con el RF original | 8 aprobadas | [python-jornada.log](python-jornada.log) |
| Python, contratos contrafactuales | 6 escenarios de entrada guardados con ranking y dosis comprobados | [contrafactuales.log](contrafactuales.log) |
| Chrome headless, build Web con respuestas ficticias | 2 escenarios aprobados, usuario nuevo en español claro y con historial en inglés oscuro | [web-visual.log](web-visual.log) |
| Auditoría reproducible y manifiesto | 900 filas alineadas, hashes y metadatos comprobados | [auditoria-dataset.log](auditoria-dataset.log) |

Spring cubrió generación con y sin historial, equipo, restricciones, aislamiento, ausencia de carga automática y motivos sobre la propuesta final. Volvió a ejecutar cálculos y endpoints de comparación de la etapa 3, incluidos KG/LB y diferencia entre último registro y récord. Vue mostró la interfaz en el build real y Flutter se verificó mediante widgets, no en un dispositivo Android. Los screenshots se hicieron sobre respuestas ficticias etiquetadas en el script.

Se conservan las primeras salidas de Flutter. La caché `build/unit_test_assets` no permitía eliminación y se conservó al lado con sufijo `pre-etapa-04`. La generación de idiomas sobre OneDrive falló por atributos de solo lectura. La corrida definitiva copió fuentes y assets a un directorio temporal, quitó solo el atributo de lectura de la carpeta copiada `lib/l10n`, resolvió dependencias offline, regeneró localizaciones y ejecutó la suite. Los fallos de entorno no requirieron editar fuentes del SDK ni de la etapa 3.

## Reproducir

Desde la raíz, en PowerShell:

```powershell
$env:OPENBLAS_NUM_THREADS='1'
$env:LOKY_MAX_CPU_COUNT='2'
.\fittrack-ml\.venv\Scripts\python.exe -B -X utf8 entregables/postdefensa/etapa-04/auditar_dataset.py
.\fittrack-ml\.venv\Scripts\python.exe -B -X utf8 entregables/postdefensa/etapa-04/contrafactuales.py
node entregables/postdefensa/etapa-04/evidencia-web.cjs
```

Para Chrome, ejecutar primero `pnpm build` desde `fittrack-frontend`. Allí `pnpm test` ejecuta Vitest. Desde `fittrack-ml`, `python -B -m unittest -v test_jornada` dentro del entorno del proyecto. Para Flutter con fuentes y carpeta ARB escribibles, ejecutar `flutter pub get --offline`, `flutter gen-l10n` y `flutter test --no-pub`. Si la carpeta sincronizada bloquea permisos, usar una copia de `lib/`, `test/`, `assets/`, `pubspec.yaml`, el lockfile y `l10n.yaml` en una carpeta temporal, sin copiar `build/` ni localizaciones generadas.

Para Spring, configurar la URL, usuario y clave de PostgreSQL local de pruebas, y el FastAPI existente en loopback a través de `FITTRACK_ML_BASE_URL` con la misma clave ficticia en ambos servicios. Activar `FITTRACK_JORNADA_QA=true`. Desde `fittrack-backend`:

```powershell
.\mvnw.cmd -o '-Dtest=ComparacionHistoricaTests,ComparacionProgresoTests,PersonalizacionJornadaTests,DosificacionJornadaTests,ContextoFisicoJornadaTests,FinalPostgresTests#preferenciasDePerfilCambianEquipoYVolumenSinCambiarElContratoAnterior+jornadaAutomaticaConModeloRealRespetaHistorialTiempoYAislamiento+evaluacionFiltraSoloEjercicioVinculadoYVariantesVerificadas+dashboardsUsanEntrenamientosCompletadosYAislanUsuarios+comparativaHistoricaNormalizaLibrasYConservaRegistroUnico' test
```

## Evidencias

- [Web, punto de partida sin historial](visual-explicacion-new-es.png)
- [Web, explicación de evidencia comparable](visual-explicacion-history-en.png)
- [Versiones y hashes](VERSIONES-Y-HASHES.json)
- [Resultados exactos de los contrafactuales](CONTRAFACTUALES-FASTAPI.json)
- [Matriz de personalización](MATRIZ-PERSONALIZACION-ANTES-DESPUES.csv)

