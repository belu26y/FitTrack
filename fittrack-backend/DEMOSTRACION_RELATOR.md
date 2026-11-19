# FITTRACK: demostración breve para el relator

## Recorrido público, cinco minutos

1. Abrir https://fittrack-web-one.vercel.app e ingresar con una cuenta demo ya autorizada y su contraseña habitual. No utilizar credenciales de usuarios reales.
2. Ir a Rutinas → Generar rutina con IA. Solicita objetivo, duración máxima y nivel; el grupo muscular se resuelve en el servidor.
3. Elegir Ganar masa muscular, 45 minutos e Intermedio. Generar y mostrar ejercicios, series, repeticiones, descansos y duración estimada. Explicar que 45 es un máximo: no se agregan series para llenar tiempo.
4. Abrir Qué información influyó y qué falta. Mostrar las decisiones y abstenciones, sin atribuir al modelo datos que no recibió.
5. Mostrar Perfil y su evaluación inicial; Rutinas; Progreso e historial; Notificaciones. En un entrenamiento pendiente, se puede enseñar el campo RIR y su ayuda sin guardar ni alterar la sesión existente.
6. Cambiar ES/EN y tema desde Preferencias. La interfaz también fue comprobada a 390 px de ancho.

En las cuentas públicas Camila, Mateo y Valentina se observaron 14, 23 y 14 minutos. Esas diferencias se explican por planificación. No presentarlas como prueba de que el sistema usó capacidad, carga o RIR cuando faltaba evidencia comparable.

## Comparación individual controlada: entorno local

Abrir http://127.0.0.1:18081/login en ESTE equipo. Se reutilizan PostgreSQL 55438, Spring 18080 y FastAPI 58001, exclusivamente en loopback. Las cuentas y la contraseña ficticia ya existentes están en `target/demo-generador/entorno.json`. No se publican en la nube ni se cambian credenciales reales.

Para la comparación interactiva usar `demo.nuevo@example.test`, `demo.historial@example.test` y `demo.equipo_limitado@example.test`. Mantener objetivo, 45 minutos e Intermedio iguales. Estas tres fixtures comparten declaraciones ficticias PUEDO; nuevo significa sin historial, no sin declaraciones.

- Sin historial: punto de partida sin carga inventada.
- Historial comparable: comprobar más series respaldadas y referencia histórica con configuración, convención y fecha. La referencia no es una orden de aumentar kilos.
- Equipo limitado: comprobar que cambian los ejercicios por disponibilidad, manteniendo el resto del contexto inicial.
- Opcional: `demo.capacidad_no_probada@example.test` permite mostrar familiarización. NO_PROBADO no significa incapacidad ni diagnóstico.

Para la prueba estricta sin declaraciones, exclusión individual, capacidad de un solo ejercicio, carga, RIR, exposición y masa corporal, abrir `target/demostracion-controlada/matriz-real.json` y PERSONALIZACION_VERIFICADA.md. Son respuestas reales de Spring y FastAPI con fixtures locales; no son resultados obtenidos con las cuentas públicas.

La demo local tiene captura RIR. 0 significa que la persona cree que no podía hacer otra repetición; vacío significa desconocido. RIR es subjetivo. Los registros repetidos comparables pueden mostrarse como contexto; no aumentan cargas automáticamente.

## Explicación oral recomendada

«Random Forest clasifica prioridades de ejercicios con sus nueve variables originales. Spring consulta datos individuales y aplica restricciones, selección muscular y reglas de dosificación versionadas. La traza permite comprobar qué dato modificó la propuesta y cuándo el sistema se abstuvo. Las pruebas de software demuestran esa adaptación; todavía no demuestran eficacia física ni validan una progresión automática».

Edad, estatura y género permanecen como contexto sin inferir fuerza. Un peso corporal fechado puede afectar si una ejecución corporal previa sigue siendo comparable. No es un predictor nuevo del Random Forest ni una fórmula para levantar kilos.

## Uso del entorno local preparado

```powershell
& 'C:\src\FITTRACK-integracion\fittrack-backend\target\demo-generador\demo-local.ps1' Estado
```

La demo se deja iniciada al concluir la validación. Si después se detiene, utilizar el mismo script con Iniciar; no hacerlo si ya está iniciada. Para detener solo la demo y conservar datos ficticios, usar Detener. Los artefactos bajo target son locales e ignorados por Git; no ejecutar clean antes de la reunión.

La compilación local separada está en `target/demo-generador/dist`, con API 127.0.0.1:18080 y Google deshabilitado únicamente en esa compilación. No sustituye el dist genérico ni modifica Vercel. Si se pierden los artefactos, será necesario volver a preparar la demo antes de utilizarla; el commit por sí solo no instala PostgreSQL ni crea estas cuentas.

## Límites para presentar con honestidad

- Las fixtures son sintéticas; las heurísticas no son una prescripción física validada.
- No afirmar que edad, género, estatura o RIR son predictores del Random Forest.
- No confundir una declaración PUEDO con una prueba objetiva de fuerza.
- No mostrar una carga histórica como progresión prescrita.
- Google OAuth/vinculación y entrega de correo reales siguen pendientes; las pruebas automatizadas de esos contratos usan dobles locales.
- No se publicaron los cambios locales de evaluación física; no se alteró Neon y no se modificó Flutter ni el modelo.


## Única intervención externa pendiente

Con una cuenta de prueba Google y un buzón de prueba que controles, completar en la web pública el ingreso/vinculación Google y el recorrido de registro, recepción/verificación, reenvío y recuperación/restablecimiento. Esta intervención requiere acceso personal a Google y correo; los contratos locales ya aprobaron. No utilizar cuentas reales ajenas, no cambiar credenciales de las cuentas existentes y no presentar esos recorridos externos como aprobados hasta completarlos. El cambio posterior contexto-fisico-v1/dosificacion-v2 está disponible en la demo local; necesita autorización de publicación backend/frontend para aparecer en la web pública.
