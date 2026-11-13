# FITTRACK Móvil

Aplicación Android con Flutter 3.50.0 y Dart 3.14.0.

## Probar en el Infinix

Utiliza una instancia local de Spring Boot configurada con datos y correo de prueba.
Comprueba su puerto antes de iniciar la app. Desde esta carpeta, con el USB
conectado y la depuración autorizada:

```powershell
adb -s 13012704AF002597 reverse tcp:8080 tcp:8080
flutter run -d 13012704AF002597 --dart-define=FITTRACK_API_URL=http://127.0.0.1:8080
```

Para un emulador Android, usa `http://10.0.2.2:8080`. El HTTP local se
habilita en debug. Si se utiliza un entorno remoto autorizado, configura su URL
HTTPS. La app no tiene una URL de producción predeterminada.

## Alcance de autenticación

El login utiliza los contratos REST de Spring Boot y un refresh token protegido
por el almacenamiento seguro de Android. Registro, reenvío, verificación,
recuperación y restablecimiento usan los endpoints existentes. Los enlaces que
envía Spring Boot siguen abriendo la web. En las pantallas móviles de verificación
y restablecimiento se puede pegar manualmente el código que sigue a `#token=`.
La apertura automática desde el correo queda pendiente.

Google Android se activará después de confirmar el identificador definitivo y las
huellas de firma aplicables. Se deberá verificar que la audiencia del ID token
sea aceptada por Spring Boot y conservar el cliente web existente. El backend ya
expone endpoints para iniciar sesión y vincular una cuenta con Google.
