# Arquitectura y diagramas

[Componentes UML (SVG editable)](diagramas/componentes.svg) · [Despliegue UML (SVG editable)](diagramas/despliegue.svg) · [Fuente común reproducible](diagramas/generar_diagramas.py)

Los estereotipos identifican componentes, nodos de ejecución, artefactos, dispositivos y dependencias externas. La flecha indica dependencia o sentido de la solicitud. El contorno discontinuo identifica un proceso experimental o un cambio local candidato. Regenerar con Python 3 sin dependencias externas.

Spring centraliza autorización, perfil, catálogo, rutinas, planificación, sesiones, progreso y Admin. `EntrenamientoRepository` y `ComparacionHistorica` calculan diferencias de registros. `TendenciaController` pide a PostgreSQL las agregaciones y funciones de regresión lineal en `tendencias.sql` y aplica persistencia y avisos. FastAPI clasifica prioridad con el bosque y aplica reglas base de jornada. Spring filtra candidatos y adapta la propuesta al contexto. La valoración y revisión autorizada usa Spring y PostgreSQL. El exportador local lee una vista bajo control y no tiene enlace de reentrenamiento automático a FastAPI.

| Nodo | Correspondencia | Protocolo y estado |
|---|---|---|
| Navegador / teléfono | Vue SPA / Flutter com.yara.fittrack | Descarga Web HTTPS, API HTTPS; APK candidata pendiente de firma |
| Vercel | Proyecto `fittrack-web`, URL pública `fittrack-web-one.vercel.app` | HTTPS estático y SPA; contenido exacto por confirmar desde el panel |
| Render | `fittrack-backend`, host público conocido | Spring/JVM, HTTPS a ML, JDBC/TLS a Neon en configuración de despliegue |
| Render | `fittrack-ml`, host conocido | FastAPI/Python, carga XLSX y joblib locales; se conserva el modelo |
| Neon | PostgreSQL existente | Persistencia y esquema Flyway; versión efectiva por confirmar mediante lectura autorizada |
| Identidad / correo | Google Identity Services y `SmtpCorreoService` | ID token y verificación HTTPS. Correo elige Brevo, Resend o SMTP según configuración; proveedor efectivo pendiente de confirmación |
| Candidata | Código local, V36/V37, capturas y builds | V36/V37 validadas en PostgreSQL local. No se presentan como publicadas |

El diagrama de despliegue separa topología registrada y delta candidato; los sondeos de red no identifican un commit publicado ni el estado de Neon. Sin cambios al documento académico original.
