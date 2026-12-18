# Importación controlada del historial demo

## Propósito y alcance

El paquete contiene diez personas ficticias para demostraciones, pruebas y análisis posteriores. El importador crea cuentas normales activas y verificadas, perfiles, objetivos, mediciones, rutinas e historial. No entrena modelos ni altera el catálogo, los Excel, el frontend, Flutter o las migraciones V1–V17.

El ejecutable es `fittrack-ml/22_importar_historial_demo_postgres.py`. Todas las operaciones usan las tablas existentes; no se añade ninguna migración o tabla de soporte.

## Variables y dependencias

Variables obligatorias: `FITTRACK_DB_URL`, `FITTRACK_DB_USER`, `FITTRACK_DB_PASSWORD`. Se aceptan URLs `postgresql://...`, `postgres://...` y `jdbc:postgresql://...`.

`--apply` requiere `FITTRACK_DEMO_PASSWORD` cuando el paquete todavía no está importado. Nunca se imprime la contraseña ni se escribe en archivos o Excel. La configuración aplicada en este equipo está en la variable de entorno de usuario de Windows `FITTRACK_DEMO_PASSWORD`; los procesos ya abiertos deben recargarla.

El hash usa exactamente la configuración del backend: Argon2id, versión 19, memoria 19456 KiB, dos iteraciones, paralelismo 1, sal de 16 bytes y salida de 32 bytes. Cada cuenta recibe una sal distinta. La contraseña se normaliza a Unicode NFC.

Se reutiliza openpyxl. Dependencias nuevas: `psycopg[binary]==3.3.8` para transacciones PostgreSQL y `argon2-cffi==25.1.0` para hashes compatibles con Spring. `requirements.txt` conserva su codificación UTF-16 original.

Ejemplo PowerShell, desde `fittrack-ml`, sin mostrar secretos:

```powershell
.\.venv\Scripts\Activate.ps1
$env:FITTRACK_DB_URL = 'jdbc:postgresql://localhost:5432/fittrack'
$env:FITTRACK_DB_USER = 'fittrack_app'
$env:FITTRACK_DB_PASSWORD = [Environment]::GetEnvironmentVariable('FITTRACK_DB_PASSWORD', 'User')
$env:FITTRACK_DEMO_PASSWORD = [Environment]::GetEnvironmentVariable('FITTRACK_DEMO_PASSWORD', 'User')
python 22_importar_historial_demo_postgres.py --dry-run
```

## Auditoría, dry-run y respaldo

El importador ejecuta primero las reglas de `21_validar_dataset_historial.py`, sin regenerar su reporte. Después comprueba rol USUARIO activo, objetivos, ejercicios activos de sistema por `codigo_dataset`, correos y nombres técnicos libres. `--dry-run` y `--verify` usan transacciones `READ ONLY`; no consumen secuencias ni crean registros.

El dry-run aprobado indicó cero existentes, cero conflictos y cero errores: 10 cuentas/perfiles, 16 objetivos, 53 mediciones, 34 rutinas, 146 ejercicios de rutina, 483 sesiones, 2122 ejecuciones y 6672 series.

Antes de aplicar se creó un respaldo completo nuevo con `pg_dump -Fc`; `pg_restore --list` comprobó que fuera legible. No se sobrescribió ningún respaldo. Ubicación local, excluida de Git:

`C:/Users/Yara/OneDrive/Desktop/FITTRACK/evidencias/importacion_demo/fittrack_pre_demo_20261110_194651_053.dump`

Para una nueva importación, cree otro respaldo con un nombre único antes de `--apply`. Un dry-run aprobado no sustituye el respaldo. Los logs y las evidencias locales se encuentran en `evidencias/importacion_demo/`, también fuera de Git.

## Aplicar, verificar e idempotencia

Para rotar solo los hashes de las diez cuentas demo existentes, ejecuta desde `fittrack-backend`:

```powershell
$env:FITTRACK_DEMO_PASSWORD = [Environment]::GetEnvironmentVariable('FITTRACK_DEMO_PASSWORD', 'User')
$env:FITTRACK_DB_PASSWORD = [Environment]::GetEnvironmentVariable('FITTRACK_DB_PASSWORD', 'User')
$env:FITTRACK_ROTAR_DEMOS = 'true'
try {
    .\mvnw.cmd -q '-Dtest=RotarContrasenasDemoTest' test
} finally {
    Remove-Item Env:FITTRACK_ROTAR_DEMOS, Env:FITTRACK_DEMO_PASSWORD, Env:FITTRACK_DB_PASSWORD
}
```

La utilidad exige diez correos con sufijo `@fittrack-demo.test`, usa el encoder del backend y confirma una sola transacción.

```powershell
python 22_importar_historial_demo_postgres.py --apply
python 22_importar_historial_demo_postgres.py --verify
```

La aplicación completa ocurre en una sola transacción. Cualquier fallo revierte las inserciones de todas las cuentas; las secuencias PostgreSQL pueden dejar huecos tras un rollback y eso es normal. Un bloqueo transaccional asesor serializa las importaciones del paquete.

El importador busca los diez correos exactos del paquete y comprueba el rol USUARIO. Reconoce el nombre técnico `demo_u001` a `demo_u010` o, para verificar una cuenta cuyo nombre técnico cambió, un marcador de rutina válido. Los marcadores `FITTRACK_DEMO_DATASET2_V1` incluyen IDs fuente, orden de ciclo y huella SHA-256. La eliminación conserva el requisito de nombre técnico y marcadores de propiedad.

La primera importación comprueba los conteos, perfiles, objetivos, rutinas y valores históricos de la semilla dentro de la transacción. En la base viva, `--verify` y una segunda ejecución de `--apply` comprueban identidad, marcadores de origen que aún existen y referencias del historial. Los conteos vivos son informativos. Las creaciones, ediciones y bajas posteriores son válidas. Un marcador duplicado o desconocido y una referencia histórica ajena provocan error. No se vuelven a insertar filas ni se cambian contraseñas.

## Ampliación sintética hasta el 18 de diciembre de 2026

Los Excel existentes incluyen 181 sesiones nuevas marcadas `DEMO_SINTETICO_20261218`. Se reutilizaron el ciclo de rutinas, los días habituales y las últimas cargas de cada persona. Las pausas de Diego y Sofía son intencionales. Este historial no se incorpora al dataset de clasificación.

Con respaldo verificado y las diez cuentas originales presentes, ejecutar `python 22_importar_historial_demo_postgres.py --extend`. Solo inserta sesiones posteriores a la última sesión previa de cada cuenta. Reporta omisiones por historial solapado y una segunda ejecución añade cero sesiones.

## Mapping al esquema real

| Fuente | Destino / criterio |
|---|---|
| U001–U010 | `usuarios.id_usuario` generado por secuencia; correo demo exacto |
| PERFIL | `perfiles`, nombre/apellidos originales; `nombre_usuario` derivado del ID fuente |
| Fecha nacimiento serial | Fecha Excel convertida usando la época del libro |
| FEMENINO / MASCULINO | MUJER / HOMBRE |
| HIPERTROFIA | Objetivo existente GANAR_MASA_MUSCULAR |
| FUERZA | Objetivo existente AUMENTAR_FUERZA |
| RESISTENCIA_MUSCULAR | MEJORAR_CONDICION, equivalencia amplia, no identidad terminológica |
| Objetivos originales | También conservados en `usuarios_objetivos.objetivo_personalizado` |
| MEDICIONES | `mediciones_corporales`, todas las fechas y pesos |
| RUTINAS / RUTINA_EJERCICIOS | `rutinas`, `rutinas_grupos_musculares`, `rutina_ejercicios` |
| E001–E100 | Ejercicio activo oficial identificado por `ejercicios.codigo_dataset`, nunca por número de PK o nombre |
| ABDOMINALES | Grupo existente CORE |
| COMPLETADA / CANCELADA | COMPLETADO / CANCELADO |
| Duración en minutos | `duracion_segundos = minutos × 60` |
| EJECUCIONES | `sesion_ejercicios`, snapshots de los nombres fuente |
| S1–S4 | Una fila por serie en `series_entrenamiento`; carga, KG, carga normalizada y repeticiones conservadas |

Los IDs ficticios de sesiones y ejecuciones se guardan en notas y se mapean en memoria a las PK generadas. No se fuerzan las secuencias. Los ejercicios planificados apuntan al ejercicio de rutina de origen. Los 49 accesorios E061 tienen planificado y origen de ejercicio de rutina nulos, realizado presente y `es_sustitucion=false`. Las series extra de un ejercicio se representan mediante `series_adicionales`.

La fecha inicial del perfil corresponde a la primera sesión observada, no a una fecha previa inventada. Las mediciones solo tienen fecha civil: se almacenan a las 00:00 de America/La_Paz como convención técnica, sin afirmar que sea su hora real. Las sesiones no incluyen horas de inicio/fin conocidas y esos campos permanecen nulos.

## Datos que no se fabrican

No se crean `planes_entrenamiento` ni `plan_dias`: las hojas documentan orden cíclico, sin una asignación explícita a días de la semana. No se infiere esa asignación a partir del historial.

Los 48 indicadores DROPSET se conservan en notas de la ejecución. No existen segmentos detallados suficientes; `serie_segmentos` permanece sin segmentos importados. El volumen se calcula sobre las series disponibles, sin inventar descensos, multiplicar mancuernas ni imputar peso corporal.

Se conserva la semana de Mateo del 2026-10-26 con dos sesiones completadas y una cancelada. Es una advertencia informativa útil para adherencia.

## Usuarios creados

| Fuente | ID PostgreSQL | Nombre técnico | Correo |
|---|---:|---|---|
| U001 | 10 | demo_u001 | camila.vargas@fittrack-demo.test |
| U002 | 11 | demo_u002 | mateo.salazar@fittrack-demo.test |
| U003 | 12 | demo_u003 | valentina.rojas@fittrack-demo.test |
| U004 | 13 | demo_u004 | diego.mendoza@fittrack-demo.test |
| U005 | 14 | demo_u005 | sofía.fernández@fittrack-demo.test |
| U006 | 15 | demo_u006 | nicolás.romero@fittrack-demo.test |
| U007 | 16 | demo_u007 | lucía.herrera@fittrack-demo.test |
| U008 | 17 | demo_u008 | andrés.castillo@fittrack-demo.test |
| U009 | 18 | demo_u009 | mariana.lópez@fittrack-demo.test |
| U010 | 19 | demo_u010 | gabriel.torres@fittrack-demo.test |

Estos IDs describen esta importación; otras bases generarán IDs diferentes.

## Limpieza explícita

```powershell
python 22_importar_historial_demo_postgres.py --remove
```

Este comando elimina permanentemente las cuentas demo reconocidas y sus datos dependientes. No se ejecutó contra desarrollo durante esta tarea. Se probó únicamente en esquemas temporales, junto a una cuenta ajena que permaneció intacta.

Antes del primer DELETE se comprueban todas las identidades. Si un demo creó ejercicios/grupos privados o tiene referencias cruzadas de otro usuario, la eliminación se rechaza para revisión manual. No se eliminan ejercicios del sistema ni se buscan usuarios por un patrón de correo amplio. Conserve un respaldo antes de usar esta opción.

## Pruebas reproducibles

```powershell
$env:FITTRACK_TEST_DB_URL = $env:FITTRACK_DB_URL
python -m unittest test_importar_historial_demo_postgres.py -v
python -m unittest test_validar_dataset_historial.py
```

Sin `FITTRACK_TEST_DB_URL`, los tests PostgreSQL se omiten de forma explícita. Cuando está definida, crean y eliminan únicamente esquemas aleatorios `demo_test_*`; no escriben en public. Cubren parsing, hash, mapping, objetivos, series, canceladas, adicionales, idempotencia, conflictos, rollback, dry-run sin consumo de secuencia y eliminación que conserva cuentas ajenas.

## Límites de visualización actuales

El backend de progreso devuelve 30 sesiones recientes, 12 puntos de evolución y 12 semanas de frecuencia; los meses completos permanecen en PostgreSQL. Perfil muestra el último peso. No existe una vista de historial corporal completo en el frontend actual; las 53 mediciones sí se conservan en la base. No se añade interfaz ni análisis IA en esta tarea.

La distribución muscular descriptiva usa las relaciones existentes del catálogo. Persisten las diferencias heredadas de roles musculares documentadas durante V17; no se modifican al importar el historial.

El peso inicial declarado en PERFIL no tiene una columna equivalente separada en el esquema. No se inventó una medición adicional para guardarlo; se importaron exactamente las 53 mediciones fechadas. El dato declarado permanece en el Excel original.

## Resultado comprobado en desarrollo

- Dry-run aprobado antes de aplicar; respaldo creado antes de la primera escritura.
- Importación: 10 usuarios, 10 perfiles completos, 16 objetivos, 53 mediciones, 34 rutinas, 146 ejercicios de rutina, 480 completadas, 3 canceladas, 2122 ejercicios de sesión y 6672 series.
- Segunda ejecución de `--apply`: `YA_IMPORTADO`, 10 existentes y cero insertados. `--verify` aprobada.
- SQL real: diez cuentas ACTIVO, verificadas, con rol USUARIO; 49 adicionales sin sustitución; cero canceladas con ejecuciones; cero esquemas `demo_test_*` restantes.
- Login real contra el backend existente de Camila y Mateo: correcto. Consultas de perfil, objetivos, rutinas, progreso y evolución correctas. Rutinas y sesiones del otro usuario devuelven 404 en ambas direcciones; intentar indicar otro usuario en la consulta de perfil conserva identidad y último peso propios.
- Revisión visual del frontend existente mediante un proxy local de QA: perfil, objetivos, último peso, rutinas e historial distintos para Camila/Mateo. El proxy obtiene sus sesiones mediante el endpoint real de login; no fabrica tokens ni respuestas de dominio.
- Camila: 84 completadas, volumen 421128.5 kg·rep, 5919 minutos y cuatro rutinas. Mateo: 62 completadas, volumen 268954.5 kg·rep, 4259 minutos y tres rutinas. Los volúmenes coinciden con la suma de sus series fuente.
- Las gráficas de volumen, frecuencia y evolución de carga renderizan datos; el historial de Mateo muestra la sesión cancelada del 30/10 y las completadas del 26/10 y 28/10.
- Tests del importador: diez aprobados, incluidos tests reales PostgreSQL en esquemas aislados. Tests del validador existente: once aprobados.
- Todos los registros preexistentes de las 31 tablas públicas conservan sus huellas. Los doce Excel, el reporte previo de validación y las migraciones V1–V17 conservan SHA-256. El catálogo y los personalizados existentes no cambiaron.
- `--remove` no se ejecutó en desarrollo; solo se verificó su comportamiento en esquemas temporales. El servidor de QA se cerró al concluir la revisión.
- No hubo cambios en backend, frontend, Flutter o documentación académica durante esta etapa. No se ejecutó IA ni se hizo commit o push.
