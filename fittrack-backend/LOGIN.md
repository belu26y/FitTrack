> Documento histórico. La fase 4E sustituye las políticas de contraseña y correo descritas aquí. Véase [SEGURIDAD_CUENTA.md](SEGURIDAD_CUENTA.md).

# Login: fase de emisión de tokens

`POST /api/v1/usuarios/login` recibe `correo`, `contrasena` y, opcionalmente,
`dispositivo` (hasta 150 caracteres después de trim). Rechaza campos adicionales.
Normaliza correo con trim y lowercase. La contraseña conserva sus caracteres.

La respuesta contiene `accessToken`, `refreshToken`, `tipoToken: Bearer`,
`accessExpiresInSeconds: 900` y `usuario: {idUsuario, correo, rol}`.
La respuesta indica `Cache-Control: no-store`.

Access JWT: HS256, 15 minutos, claims `sub`, `correo`, `rol`, `iat`, `exp`, `jti`.
Se usa `spring-security-oauth2-jose`, versión administrada por Spring Boot
(7.1.2), con Nimbus JOSE JWT transitivo. API consultada:
https://docs.spring.io/spring-security/reference/api/java/org/springframework/security/oauth2/jwt/NimbusJwtEncoder.SecretKeyJwtEncoderBuilder.html

`FITTRACK_JWT_SECRET` es obligatorio, sin valor por defecto. Se interpreta como
texto UTF-8 de al menos 32 bytes; usar un secreto aleatorio. La clave ficticia
está exclusivamente en `src/test/resources/application-test.properties`.

Refresh: 32 bytes de SecureRandom (256 bits), Base64 URL-safe sin padding.
Solo se guarda SHA-256 hexadecimal del texto transportado en `sesiones_usuario`.
Cada login inserta una sesión nueva mediante `SesionUsuarioRepository`.
`SesionUsuario` mapea la relación obligatoria con usuario y las fechas TIMESTAMPTZ
mediante OffsetDateTime. Creación y expiración se calculan juntas en UTC.
La duración se configura con `fittrack.auth.refresh-token-duration=30d` y debe ser positiva.
Login y persistencia están en una transacción; una falla no entrega tokens al cliente.

Credenciales incorrectas o correo inexistente: 401, `Credenciales inválidas.`.
Cuenta INACTIVO/BLOQUEADO o rol ausente/inactivo: 403, `Cuenta no disponible.`.
ACTIVO con rol activo permite login aunque `correo_verificado=false`; no modifica ese atributo.
No se actualiza manualmente ningún usuario. No se revocan sesiones anteriores.

`spring.jpa.open-in-view=false`. Los DTO se construyen dentro de las transacciones.
Sin SecurityFilterChain, filtros JWT, autorización, refresh endpoint ni logout.
Registro y endpoints ML mantienen acceso público.

## Validación manual posterior (solo por la usuaria)

Estos pasos crean una sesión real por cada login correcto. No ejecutarlos como
parte de la suite automática. No compartir contraseñas ni tokens en el chat.

1. Abrir PowerShell 7 en el backend. Leer contraseña PostgreSQL sin escribirla en
   comandos y generar una clave temporal aleatoria solo para esta ejecución:

```powershell
Set-Location 'C:\Users\Yara\OneDrive\Desktop\FITTRACK\fittrack-backend'
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot'
$dbClave = Read-Host 'Contraseña PostgreSQL' -AsSecureString
$env:FITTRACK_DB_PASSWORD = [System.Net.NetworkCredential]::new('', $dbClave).Password
$jwtBytes = [byte[]]::new(32)
[System.Security.Cryptography.RandomNumberGenerator]::Fill($jwtBytes)
$env:FITTRACK_JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
try {
    & "$env:JAVA_HOME\bin\java.exe" -jar target/fittrack-backend-0.0.1-SNAPSHOT.jar
} finally {
    Remove-Item Env:FITTRACK_DB_PASSWORD, Env:FITTRACK_JWT_SECRET -ErrorAction SilentlyContinue
    Remove-Variable dbClave, jwtBytes -ErrorAction SilentlyContinue
}
```

2. En pgAdmin o psql, ejecutar esta consulta de solo lectura antes del login.
   Anotar `sesiones_antes`:

```sql
SELECT count(*) AS sesiones_antes
FROM sesiones_usuario s
JOIN usuarios u ON u.id_usuario = s.id_usuario
WHERE u.correo = 'yara.prueba@fittrack.com';
```

3. Abrir otra consola PowerShell 7. Ejecutar login sin mostrar tokens ni guardar
   contraseña literal en el historial:

```powershell
$credencial = Get-Credential -UserName 'yara.prueba@fittrack.com' -Message 'Login FitTrack'
$cuerpo = @{
    correo = $credencial.UserName
    contrasena = $credencial.GetNetworkCredential().Password
    dispositivo = 'Prueba manual PowerShell'
} | ConvertTo-Json
$respuesta = Invoke-WebRequest -Method Post -Uri 'http://localhost:8080/api/v1/usuarios/login' -ContentType 'application/json' -Body $cuerpo
$login = $respuesta.Content | ConvertFrom-Json
$refreshHash = [Convert]::ToHexString([System.Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($login.refreshToken))).ToLowerInvariant()
[pscustomobject]@{
    HTTP = $respuesta.StatusCode
    AccessRecibido = -not [string]::IsNullOrWhiteSpace($login.accessToken)
    RefreshRecibido = -not [string]::IsNullOrWhiteSpace($login.refreshToken)
    Tipo = $login.tipoToken
    AccessSegundos = $login.accessExpiresInSeconds
    HashDistintoDelOriginal = $refreshHash -ne $login.refreshToken
    HashParaConsulta = $refreshHash
}
Remove-Variable cuerpo, credencial
```

Esperado: HTTP 200, ambos tokens recibidos, Bearer, 900 segundos y hash distinto.
El hash mostrado permite comprobar la fila; los tokens permanecen en memoria.

4. Repetir el conteo: debe aumentar en uno. Consultar la fila cuyo hash coincide
   con `HashParaConsulta`, sustituyendo el marcador por ese valor hexadecimal:

```sql
SELECT s.id_sesion, s.dispositivo, s.fecha_creacion, s.fecha_expiracion,
       s.fecha_expiracion - s.fecha_creacion AS duracion,
       s.fecha_revocacion,
       s.refresh_token_hash = '<HASH_CALCULADO>' AS hash_correcto
FROM sesiones_usuario s
JOIN usuarios u ON u.id_usuario = s.id_usuario
WHERE u.correo = 'yara.prueba@fittrack.com'
  AND s.refresh_token_hash = '<HASH_CALCULADO>';
```

Esperado: una fila, `hash_correcto=true`, duración 30 días y revocación NULL.
No insertar, actualizar ni borrar al usuario de prueba.

5. Probar una contraseña deliberadamente incorrecta:

```powershell
$fallo = Invoke-WebRequest -Method Post -Uri 'http://localhost:8080/api/v1/usuarios/login' -ContentType 'application/json' -Body '{"correo":"yara.prueba@fittrack.com","contrasena":"deliberadamente-incorrecta-para-prueba"}' -SkipHttpErrorCheck
$fallo.StatusCode
($fallo.Content | ConvertFrom-Json).detail
Remove-Variable login, respuesta, refreshHash, fallo
```

Esperado: 401 y `Credenciales inválidas.`; el conteo de sesiones no aumenta.
Detener la aplicación con Ctrl+C; cerrar ambas consolas para descartar variables.
La clave JWT temporal cambia al reiniciar con este procedimiento.
