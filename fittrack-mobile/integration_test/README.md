# Android E2E local

Preparar la aplicación con `flutter pub get --offline` desde `fittrack-mobile`.
Usar el emulador existente y Spring accesible por `http://10.0.2.2:18080`.
Spring debe usar PostgreSQL desechable en `127.0.0.1:55438` y FastAPI local.
El test no acepta una URL productiva.

Desde `fittrack-backend`, con los servicios locales y el emulador arrancados:

```powershell
$env:FITTRACK_PERSONALIZACION_BROWSER_QA='true'
$env:FITTRACK_ANDROID_ONLY='true'
$env:FITTRACK_ANDROID_SERIAL='emulator-5570'
$env:FITTRACK_ANDROID_FLUTTER_PROJECT=(Resolve-Path ../fittrack-mobile).Path
$env:FITTRACK_FLUTTER_ROOT='C:/src/flutter'
$env:FITTRACK_TEST_DB_URL='jdbc:postgresql://127.0.0.1:55438/postgres'
$env:FITTRACK_TEST_DB_USER='fittrack_test'
$env:FITTRACK_ML_BASE_URL='http://127.0.0.1:58001'
.\mvnw.cmd -o '-Dtest=PersonalizacionBrowserTests#preferenciasYGeneracionEnNavegadorReal' test
```

Configurar `FITTRACK_DB_PASSWORD` con la contraseña del clúster desechable local.
El fixture Spring crea dos cuentas sintéticas y pasa sus datos a la compilación de prueba.
Una cuenta cubre el entrenamiento, los resúmenes y el perfil. La otra aísla los avisos de ayer.
El resumen mensual se genera con el cierre del mes anterior dentro de su ventana de publicación.
La APK de demostración se compila aparte, sin los parámetros `FITTRACK_TEST_*`.

```powershell
flutter pub get --offline
flutter build apk --debug --no-pub --dart-define=FITTRACK_API_URL=http://10.0.2.2:18080
```
