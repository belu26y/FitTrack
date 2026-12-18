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

## Google Sign-In Android

El paquete actual es `com.yara.fittrack`. En Google Cloud, abre el
proyecto OAuth de FITTRACK y crea un cliente de tipo **Android** en Google Auth
Platform → Clients. Introduce el paquete y el SHA-1 del certificado que firma
el APK que se instalará. Obtén las huellas con:

```powershell
Set-Location 'C:\src\FITTRACK\fittrack-mobile\android'
.\gradlew.bat :app:signingReport
```

Para distribución, registra la huella de la firma de distribución. Si Google
Play firma las instalaciones, usa la huella de **App signing** de Play Console.
Registra cada combinación de paquete y certificado que vayas a usar.

Usa un Client ID de tipo **Web application** como audiencia del ID token. La
web obtiene el suyo de `VITE_GOOGLE_CLIENT_ID`. Confirma el valor autorizado del
entorno de prueba y pásalo vía `--dart-define=FITTRACK_GOOGLE_SERVER_CLIENT_ID`.
El cliente Android registra el paquete y la firma. Su ID no se pasa como
`serverClientId`. Si el proyecto OAuth está en modo de prueba, agrega la cuenta
de Google que usarás a sus usuarios de prueba.

Para Spring Boot local, incluye ese Client ID web público en
`FITTRACK_GOOGLE_CLIENT_IDS`. Si se usa el mismo Client ID web que el backend ya
acepta, la audiencia no cambia. Si eliges un Client ID web separado, añade su
audiencia al entorno autorizado conservando las existentes. No se necesita un
Client Secret en Flutter. Para una cuenta existente que requiera vinculación,
inicia sesión con contraseña y completa la vinculación en FITTRACK Web.

```powershell
Set-Location 'C:\src\FITTRACK\fittrack-mobile'
$clientId = Read-Host 'Client ID OAuth de tipo Web autorizado para pruebas'
& 'C:\src\flutter\bin\flutter.bat' run -d 13012704AF002597 `
    --dart-define=FITTRACK_API_URL=http://127.0.0.1:8080 `
    "--dart-define=FITTRACK_GOOGLE_SERVER_CLIENT_ID=$clientId"
```

## APK

El APK de laboratorio se construye con
`flutter build apk --debug --dart-define=FITTRACK_API_URL=http://127.0.0.1:8080`.
Requiere Spring Boot local, ADB reverse y, para IA, FastAPI configurado en el
backend. HTTP loopback solo se acepta en debug.

Una compilación para distribución requiere la URL HTTPS verificada del backend
publicado, la configuración OAuth correspondiente y una firma de publicación.
Gradle usa el almacén de publicación indicado por `FITTRACK_ANDROID_KEYSTORE`
y la contraseña de proceso `FITTRACK_ANDROID_STORE_PASSWORD`. Conserva la clave
original para que Android acepte la actualización y Google OAuth reconozca su firma.

## Recordatorio diario de entrenamiento

En Android, abre **Notificaciones → Recordatorio de entrenamiento** para activarlo o desactivarlo por cuenta. FITTRACK programa un aviso para las 06:00 en la zona horaria del dispositivo. En Android 13 o posterior, concede el permiso de notificaciones. El ahorro de batería puede retrasar la entrega y una detención forzada puede interrumpirla hasta que vuelvas a abrir la aplicación.

FITTRACK consulta el plan al abrir o volver a la aplicación y al editar el plan o sus rutinas en Android. Si cambias el plan desde la web con Android cerrado, el aviso puede usar los últimos datos descargados hasta que vuelvas a abrir la aplicación. Tras siete días sin actualizar el plan, Android usa un mensaje general.

## Cierre postdefensa

Después de guardar una sesión derivada de IA, el usuario puede valorar la rutina y los ejercicios o continuar sin valorar. El permiso de uso para investigación futura se concede por experiencia y se puede retirar desde el perfil. Consulta la [guía final](../entregables/postdefensa/cierre-integral/08-GUIA-FINAL-PARA-YARA.md) y el [procedimiento de firma y actualización](../entregables/postdefensa/cierre-integral/06-RELEASE-Y-DESPLIEGUE.md).
