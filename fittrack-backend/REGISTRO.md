> Documento histórico. La fase 4E sustituye las políticas de contraseña y correo descritas aquí. Véase [SEGURIDAD_CUENTA.md](SEGURIDAD_CUENTA.md).

# Registro de usuario

`POST /api/v1/usuarios/registro` devuelve HTTP 201 y únicamente `idUsuario`, `correo`,
`estado`, `rol` y `correoVerificado`. No implementa autenticación.

El correo es obligatorio, se normaliza con `trim` y `toLowerCase(Locale.ROOT)` antes
de validarlo como email de hasta 150 caracteres. La contraseña es obligatoria,
de 8 a 72 caracteres y como máximo 72 bytes UTF-8; no se recorta ni normaliza.
El límite en bytes evita truncamiento BCrypt para caracteres multibyte.
Se usa `spring-security-crypto`, BCrypt con coste 10 y salt aleatorio por registro.
No se incorpora el starter Security ni una cadena de filtros.

El servicio ejecuta el registro en una transacción, busca exclusivamente el rol
USUARIO activo y guarda estado ACTIVO y correoVerificado false. Un rol ausente
o inactivo produce HTTP 500 controlado. El DTO no permite elegir esos campos.
Las entradas inválidas producen HTTP 400 sin incluir valores rechazados.

La consulta de duplicados ignora mayúsculas, incluso para filas antiguas. Todos
los registros públicos persisten correos normalizados; el UNIQUE existente y
`saveAndFlush` resuelven carreras entre registros públicos con HTTP 409 para
SQLSTATE 23505. Otras violaciones de integridad producen HTTP 500 seguro.
No se altera el esquema.

Limitación: otro escritor que inserte correos sin normalizar puede eludir la
unicidad entre mayúsculas y minúsculas bajo concurrencia. Antes de incorporar
otros escritores, deben seguir esta normalización o añadirse una restricción
case-insensitive mediante una nueva migración en otra fase.

## Validación real manual

Codex no ejecutó estos pasos contra PostgreSQL. No guardar credenciales en
archivos ni compartirlas en el chat. Usar una cuenta de prueba nueva.

1. Abrir PowerShell en `C:\Users\Yara\OneDrive\Desktop\FITTRACK\fittrack-backend`.
   Leer la contraseña de la base sin mostrarla y ejecutar el JAR:

   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot'
   $secretoDb = Read-Host 'Contrasena PostgreSQL' -AsSecureString
   $env:FITTRACK_DB_PASSWORD = [System.Net.NetworkCredential]::new('', $secretoDb).Password
   try {
       & "$env:JAVA_HOME\bin\java.exe" -jar .\target\fittrack-backend-0.0.1-SNAPSHOT.jar
   } finally {
       Remove-Item Env:FITTRACK_DB_PASSWORD -ErrorAction SilentlyContinue
       Remove-Variable secretoDb -ErrorAction SilentlyContinue
   }
   ```

   El arranque comprueba las migraciones existentes; esta fase no añade ninguna.

2. En otra PowerShell, registrar una cuenta nueva. La contraseña de prueba
   permanece sólo en memoria durante la petición:

   ```powershell
   $correoPrueba = Read-Host 'Correo nuevo de prueba'
   $secretoPrueba = Read-Host 'Contrasena de prueba (8 caracteres minimo)' -AsSecureString
   $cuerpoRegistro = @{
       correo = $correoPrueba
       contrasena = [System.Net.NetworkCredential]::new('', $secretoPrueba).Password
   } | ConvertTo-Json
   try {
       $respuesta = Invoke-WebRequest -Method Post -Uri 'http://localhost:8080/api/v1/usuarios/registro' -ContentType 'application/json; charset=utf-8' -Body ([System.Text.Encoding]::UTF8.GetBytes($cuerpoRegistro))
       $respuesta.StatusCode
       $respuesta.Content
       # Repetir con mayúsculas: debe devolver 409.
       $duplicado = $cuerpoRegistro | ConvertFrom-Json
       $duplicado.correo = $correoPrueba.Trim().ToUpperInvariant()
       try {
           Invoke-WebRequest -Method Post -Uri 'http://localhost:8080/api/v1/usuarios/registro' -ContentType 'application/json; charset=utf-8' -Body ([System.Text.Encoding]::UTF8.GetBytes(($duplicado | ConvertTo-Json)))
       } catch {
           [int]$_.Exception.Response.StatusCode
       }
   } finally {
       Remove-Variable cuerpoRegistro, secretoPrueba, duplicado -ErrorAction SilentlyContinue
   }
   ```

   Esperar 201, rol USUARIO, estado ACTIVO, correoVerificado false y luego 409.

3. En la herramienta PostgreSQL habitual, consultar usando el correo normalizado
   de la prueba. No imprimir el hash completo:

   ```sql
   SELECT u.id_usuario, u.correo, r.nombre AS rol, u.estado,
          u.correo_verificado,
          u.contrasena_hash ~ '^\$2[aby]\$10\$' AS formato_bcrypt,
          length(u.contrasena_hash) = 60 AS longitud_bcrypt
   FROM usuarios u
   JOIN roles r ON r.id_rol = u.id_rol
   WHERE lower(u.correo) = lower('REEMPLAZAR_POR_CORREO_DE_PRUEBA');
   ```

   Ambos indicadores BCrypt deben ser true. Un hash de 60 caracteres con ese
   prefijo no coincide con la contraseña de prueba elegida. Las pruebas
   automáticas también verifican `PasswordEncoder.matches` y desigualdad.
   Detener el backend con Ctrl+C para limpiar la variable temporal de conexión.
