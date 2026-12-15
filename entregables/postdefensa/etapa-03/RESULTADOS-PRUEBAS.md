# Resultados de pruebas

Validación en la rama local `codex/postdefensa-etapa-03`, basada en `799c8a1`. Las integraciones usan cuentas ficticias y esquemas de prueba descartables. Los registros originales de consola quedan junto a este informe.

| Comprobación | Resultado | Registro |
|---|---|---|
| Spring dirigido: comparativa, personalización y tres integraciones PostgreSQL | 45 aprobadas, sin fallos ni omisiones | [spring-dirigidas-final.log](spring-dirigidas-final.log) |
| Suite Spring aplicable | 498 reportadas: 473 aprobadas, 25 omitidas por condiciones de la suite, cero fallos/errores | [spring-suite-aplicable.log](spring-suite-aplicable.log) |
| Spring con FastAPI real en loopback y PostgreSQL de prueba | 2 aprobadas. Equipo, estatura sin cambio cuando no hay una ficha pertinente, duración, aislamiento e historial propio | [spring-fastapi-controlado.log](spring-fastapi-controlado.log) |
| Vue Vitest | 333 aprobadas | [web-test.log](web-test.log) |
| TypeScript y compilación web | Aprobadas | [web-typecheck.log](web-typecheck.log) y [web-build.log](web-build.log) |
| Python, diagnóstico de jornada | 8 aprobadas, con RF original | [ml-diagnostico.log](ml-diagnostico.log) |
| Contrafactuales adicionales de RF y filtrado | Experiencia cambia voto; retirar candidato preserva los votos comunes | [ml-contrafactuales.log](ml-contrafactuales.log) |
| Chrome con compilación real y API ficticia | 4 escenarios aprobados, incluyendo navegación y selectores | [web-visual-selectores.log](web-visual-selectores.log) |

## Cobertura del cambio

- `ComparacionHistoricaTests`: aumento, disminución y estabilidad de carga, récord intermedio distinto del último dato, aumento de reps a carga igual, series y cargas incompatibles, ejercicio sin carga, duración, base cero, una sesión y ausencia de historial.
- `FinalPostgresTests#comparativaHistoricaNormalizaLibrasYConservaRegistroUnico`: 20 kg a 55,12 lb, registrados como 25 kg, diferencia 5 kg y 25 %, una sesión y separación del alcance semanal.
- `FinalPostgresTests#dashboardsUsanEntrenamientosCompletadosYAislanUsuarios`: seis sesiones completadas pese a una abierta/cancelada, cuenta ajena sin datos, configuración distinta que impide calcular diferencia y último registro 18 kg frente a un máximo intermedio 25 kg.
- `FinalPostgresTests#evaluacionFiltraSoloEjercicioVinculadoYVariantesVerificadas` y suite de jornada: diagnóstico de restricciones, compatibilidad, contexto y selección. Ver la [matriz](MATRIZ-PRUEBAS-PERSONALIZACION.csv).

La corrida completa inicial conserva un fallo de integración detectado y corregido al alinear los tipos de agregados de PostgreSQL. Antes de la corrida válida se apartó en `target` una copia compilada obsoleta de otra V35 que Flyway detectaba como duplicada. No era una migración de las fuentes. La suite aplicable excluye solo `FinalPostgresTests#v24EsAditivaYConservaTodasLasSeriesHistoricasSinInferirRir`, que exige una URL local terminada en `/postgres` y no corresponde al PostgreSQL de esta ronda. Los registros iniciales se conservaron para trazabilidad.

## Reproducción local

Desde `fittrack-frontend`, ejecutar `pnpm test`, `pnpm typecheck` y `pnpm build`. Desde la raíz, `node entregables/postdefensa/etapa-03/evidencia-web.cjs` usa Chrome headless y el build recién generado. El fixture intercepta peticiones de la interfaz y no se conecta a cuentas de FITTRACK. La integración real del endpoint se cubre en Spring, de manera independiente a las capturas.

Configurar `FITTRACK_TEST_DB_URL`, `FITTRACK_TEST_DB_USER` y `FITTRACK_DB_PASSWORD` para PostgreSQL local de pruebas con permiso de crear esquemas descartables. Desde `fittrack-backend`:

```powershell
.\mvnw.cmd -o '-Dtest=ComparacionHistoricaTests,PersonalizacionJornadaTests,DosificacionJornadaTests,ContextoFisicoJornadaTests,FinalPostgresTests#dashboardsUsanEntrenamientosCompletadosYAislanUsuarios+comparativaHistoricaNormalizaLibrasYConservaRegistroUnico+evaluacionFiltraSoloEjercicioVinculadoYVariantesVerificadas' test
.\mvnw.cmd -o '-Dtest=*,!FinalPostgresTests#v24EsAditivaYConservaTodasLasSeriesHistoricasSinInferirRir' test
```

Para el diagnóstico real, iniciar el módulo existente con `python -m uvicorn api_fittrack:app --host 127.0.0.1 --port 58173` desde `fittrack-ml` y apuntar `FITTRACK_ML_BASE_URL` a ese proceso. Con `FITTRACK_JORNADA_QA=true` y la misma clave ficticia del proceso local, correr:

```powershell
.\mvnw.cmd -o '-Dtest=FinalPostgresTests#preferenciasDePerfilCambianEquipoYVolumenSinCambiarElContratoAnterior+jornadaAutomaticaConModeloRealRespetaHistorialTiempoYAislamiento' test
```

Desde `fittrack-ml`, `.\.venv\Scripts\python.exe -B -m unittest -v test_jornada` verifica el contrato y la contribución del artefacto. Los hashes productivos comprobados son `06ec4ed8858f399387db2395f5106f852524cb07e6c6ae3f2f8575a15e7297fd` (dataset) y `dd4d4172365e744c7cf5871a6abc976e0946467cc7c76a8666ad9e7aa7e4926f` (modelo).

## Evidencia visual

- [Aumento y gráfica, español y claro](visual-increase-es-light.png)
- [Registros no comparables, inglés y oscuro](visual-different-en-dark.png)
- [Una sesión, español y claro](visual-single-es-light.png)
- [Sin historial, inglés y oscuro](visual-empty-en-dark.png)

