# Perfil y onboarding (F3.1)

## Contrato

Todos los endpoints requieren el Bearer existente. El propietario procede del principal autenticado;
los identificadores de usuario enviados en el cuerpo o la URL no deciden la propiedad.

- `GET /api/v1/perfil`: identidad (`idUsuario`, `correo`, `rol`), datos personales, edad calculada,
  última medición de peso, colección `objetivos` activos y `perfilCompleto`. Sin perfil devuelve datos
  nulos y `perfilCompleto: false`, con HTTP 200.
- `PUT /api/v1/perfil`: reemplaza los campos editables, devuelve la misma representación y HTTP 200.
  `nombre` y `fechaNacimiento` son obligatorios por el modelo histórico. Los demás datos pueden
  estar pendientes en la API; la pantalla pide todos los necesarios para completar el onboarding.
  `pesoKg: null` conserva la última medición, no borra el historial. Un peso igual al último,
  incluso con distinta escala decimal, no crea otra medición. No es una API de registro diario.
  `idsObjetivos` contiene los identificadores seleccionados. Una lista vacía o nula retira las
  selecciones de catálogo y deja el perfil incompleto. Los identificadores repetidos se normalizan.
  Los objetivos retirados se conservan como historial inactivo; los que permanecen no se duplican.
- `GET /api/v1/objetivos`: solamente objetivos activos (`idObjetivo`, `nombre`). Los nombres
  iniciales son identificadores estables traducidos en Vue, no instrucciones de entrenamiento.

No se cambia `GET /api/v1/usuarios/me`. El correo solo se expone dentro de `identidad`, nunca se
guarda en `perfiles`. El PUT no admite `perfilCompleto` como autoridad.

## Reglas

- `nombre`: nombres; `apellidos`: apellidos. Hasta 100 caracteres cada uno; se recortan extremos.
- `nombreUsuario`: alias visible, 3–30 caracteres ASCII (letras, números y `_`). Se normaliza a
  minúsculas y tiene unicidad insensible a mayúsculas en PostgreSQL. No es un nuevo login.
- Nacimiento: fecha válida entre hoy menos 120 años y hoy. No se almacena edad.
- Estatura: 50–300 cm; peso: 1–500 kg. Hasta dos decimales. Son límites de captura de datos.
- Experiencia: `PRINCIPIANTE`, `INTERMEDIO`, `AVANZADO`. Disponibilidad: entero 1–7.
- Género opcional: `null`, `NO_ESPECIFICADO`, `MUJER`, `HOMBRE`, `NO_BINARIO`, `OTRO`.
  No interviene en completitud ni se usa para inferencias o recomendaciones.
- Selección: uno o más objetivos de catálogo activos, sin depender de `prioridad`. V11 sustituye
  la unicidad del principal por unicidad de la pareja usuario/objetivo activa. Las prioridades
  históricas y los objetivos personalizados se conservan, sin añadir funciones para gestionarlos.
- Completitud: nombres, apellidos, alias, nacimiento, estatura, última medición, experiencia,
  disponibilidad y al menos un objetivo válido seleccionado. El backend la calcula al guardar y al consultar.
- El PUT bloquea la fila de `usuarios` para serializar guardados, incluso antes del primer perfil.
  Perfil, objetivo y medición comparten transacción. Conflicto de unicidad: 409; validación: 400;
  ambos usan `ProblemDetail`, sin exponer SQL ni datos ajenos.

## Migración y pruebas

V10 amplía las tablas existentes y carga cinco objetivos. V11 admite selección múltiple y mantiene
todas las filas: si existían duplicados activos del mismo objetivo, conserva uno activo y cierra
los repetidos. V1–V10 permanecen intactas. El contrato actual usa `idsObjetivos` en PUT y
`objetivos` en GET/respuesta de PUT; frontend y backend deben actualizarse juntos.
No se eliminan ni reinterpretan nombres históricos. Las columnas nuevas son opcionales para
preservar compatibilidad con cuentas anteriores.

`mvnw.cmd verify` ejecuta la batería normal. Para incluir `PerfilPostgresTests`, configurar
`FITTRACK_TEST_DB_URL` con la URL JDBC de una base PostgreSQL de pruebas accesible,
`FITTRACK_TEST_DB_USER` (por defecto `fittrack_app`) y `FITTRACK_DB_PASSWORD` mediante
el entorno seguro. El rol necesita permiso CREATE de esquemas. No usar una base de producción.

La suite crea esquemas únicos `f31_test_<uuid>`: prueba actualización V9→V11, V10→V11, instalación V1→V11,
endpoints, rollback, aislamiento e idempotencia concurrente. Elimina únicamente sus propios
esquemas al terminar, sin escribir datos de aplicación en `public`. Sin la URL explícita,
esa suite se omite; las pruebas unitarias siguen ejecutándose.

El onboarding web es opcional: el dashboard consulta el perfil y ofrece completarlo o posponerlo.
Tras guardar correctamente se actualiza el store y se vuelve al dashboard. Un error conserva el
formulario y no redirige. La posposición y los datos cargados solo viven en memoria y se limpian al cambiar/cerrar sesión.
No se implementan ejercicios, rutinas, ejecución deportiva, progreso ni IA.
