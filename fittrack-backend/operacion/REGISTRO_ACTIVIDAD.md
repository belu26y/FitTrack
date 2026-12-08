# Registro de actividad de FITTRACK

El registro se consulta desde Admin y se ordena por fecha. PostgreSQL almacena las fechas como instantes y la interfaz presenta la hora de La Paz. La consulta reutiliza los historiales existentes de cambios de estado de cuentas, catálogo y atención de soporte. Proyecta solo los metadatos del evento. El buscador admite nombre, apellido, nombre de usuario o correo. La tabla muestra el nombre completo, el nombre de usuario o el correo, en ese orden.

La tabla nueva guarda identificadores, fecha, códigos de categoría, acción y resultado. El servidor no copia solicitudes, credenciales, tokens, correos, notas ni resultados de entrenamiento o IA al guardar eventos. El correo se consulta como último identificador visible para la administradora. Ante un fallo de persistencia, el servidor registra un aviso genérico y conserva el resultado de la operación principal.

Conservar los eventos nuevos durante 90 días como plazo operativo recomendado. Revisar manualmente el volumen y el plazo al final de ese período. Esta entrega no ejecuta purgas ni cambia la retención de los historiales anteriores.
