# Candidata, publicación y recuperación

La fuente candidata incorpora V37 sobre `15a8fee`. Los archivos de build, hashes y commit funcional figuran en el [manifiesto](release/MANIFIESTO-RELEASE.json). El manifiesto apunta a la revisión que produce los binarios; el commit documental posterior solo agrega la entrega. No hubo publicación.

## Android

Se inspeccionó el APK local distribuido de referencia, **1.0.8 (9)**, paquete `com.yara.fittrack`, arquitecturas arm64-v8a, armeabi-v7a y x86_64. El certificado SHA-256 es `4ce665ad3671959c4e87ac4a673951af9af3e35845f258b54f6c46f2949e92b8`. Confirmar que 9 sigue siendo el mayor código distribuido antes de usar **1.0.9 (10)**. La firma original no estaba disponible mediante las variables esperadas en este entorno. No se produjo un APK release. La compilación debug usa un endpoint de pruebas y no es distribuible como actualización.

En una copia escribible del proyecto, con el almacén original y su contraseña ya configurados fuera de Git como `FITTRACK_ANDROID_KEYSTORE` y `FITTRACK_ANDROID_STORE_PASSWORD`:

```powershell
Set-Location fittrack-mobile
flutter pub get --offline
flutter gen-l10n
flutter build apk --release --no-pub --build-name=1.0.9 --build-number=10 `
  --dart-define=FITTRACK_API_URL=https://fittrack-backend-126q.onrender.com `
  "--dart-define=FITTRACK_GOOGLE_SERVER_CLIENT_ID=$env:FITTRACK_GOOGLE_SERVER_CLIENT_ID"
```

Usar el Client ID público ya autorizado para Android y el backend existente. Gradle conserva alias `fittrack`. Verificar `aapt dump badging`, `apksigner verify --print-certs` y `Get-FileHash -Algorithm SHA256` sobre `build/app/outputs/flutter-apk/app-release.apk`. Confirmar paquete, código y huella del certificado contra el APK de referencia. Verificar actualización encima de la versión anterior en emulador o dispositivo de prueba, conservando datos. Si la huella difiere, detener distribución. No crear otra clave.

## Preflight y orden

1. Con la autorización, registrar en Vercel y Render la rama, IDs de despliegue, commits y configuración anterior. Identificar el propietario de migraciones y rol de ejecución en Neon. Guardar un respaldo y comprobar que la recuperación es viable. Leer el historial Flyway y confrontar versiones y checksums. La última evidencia histórica pública documentó V34; la versión actual de producción sigue sin confirmar. Revisar las pendientes hasta V37 y ensayar desde la versión observada sobre una copia aislada si difiere de la validada.
2. Confirmar variables existentes sin copiar valores: `VITE_API_BASE_URL`, Client ID Google público y orígenes autorizados; en Spring, JDBC/TLS, JWT, proveedor de correo, URL de frontend y `FITTRACK_ML_BASE_URL`; en FastAPI/Spring, clave ML compartida. Confirmar hashes del XLSX y joblib. Mantener Render, Vercel y Neon actuales.
3. Publicar primero el FastAPI candidato en el servicio `fittrack-ml`: el cambio añade trazabilidad y hashes para las experiencias sin reemplazar el bosque. Verificar salud y contrato desde la red del backend. Si falla, conservar las revisiones anteriores y parar.
4. En ventana con respaldo, aplicar una sola vez las migraciones pendientes con el propietario autorizado y evitar que dos instancias migren simultáneamente. V36 agrega estructura; V37 otorga permisos limitados al rol documentado. Si el rol exacto es otro, validar sus ACL antes de arrancar. Verificar historial, lectura de registros existentes, escritura de cierre/feedback y privilegios efectivos. El runtime no necesita permisos de propietario para operar.
5. Publicar Spring en Render. Verificar configuración, autenticación, autorización, guardado, cálculo de progreso y operación con un cliente anterior. Confirmar que una solicitud generada registra hashes y vector cuando corresponda. Validar rol Admin y revocación con cuentas aprobadas.
6. Publicar Vue en Vercel con el mismo dominio. Confirmar rutas directas, perfil, generación, progreso y revisión en español e inglés. Distribuir APK firmada solo al concluir la prueba de actualización. Registrar los tres IDs sanos y el hash del APK.

El sondeo público del 18-12-2026 obtuvo Web 200, Spring 401 sin token y FastAPI 200 tras reintentar. 401 acredita respuesta de una ruta protegida, sin identificar revisión ni probar comunicación Spring–FastAPI. La primera consulta a Render agotó el tiempo de espera. [Registro HTTPS](evidencias/endpoints-publicos.log).

## Recuperación

Detener la publicación al fallar una comprobación. Revertir primero el cliente Web si el fallo es de UI. Mantener el APK anterior disponible; reparar uno ya distribuido con la clave original y código superior al distribuido. Si Spring falla, volver a su despliegue sano, verificar contratos y conservar las migraciones aditivas salvo decisión explícita del responsable de datos. Si FastAPI falla, restaurar su despliegue sano y revalidar el contrato y huellas. Un rollback de aplicación no revierte la base; restaurar Neon requiere autorización y evaluación del impacto en escrituras posteriores al respaldo. No eliminar tablas ni reescribir el historial Flyway como medida rápida.
