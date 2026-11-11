# Contrato de generación

Vue envía el ID del objetivo del perfil, el ID del grupo de PostgreSQL, los minutos y los códigos de equipo. Spring conserva los IDs para autorización y catálogo; envía categorías textuales a FastAPI. El generador usa equipo como filtro de disponibilidad antes de predecir. No es el predictor `MODALIDAD`. El generador incluye peso corporal como opción disponible y no sustituye el equipo elegido.

| Origen PostgreSQL | Entrada FastAPI |
| --- | --- |
| GANAR_MASA_MUSCULAR | HIPERTROFIA |
| AUMENTAR_FUERZA | FUERZA |
| CORE (Abdomen/Core) | ABDOMINALES |
| BANDAS | BANDA_ELASTICA |
| CORPORAL | PESO_CORPORAL |
| BANCO_PREDICADOR | BANCO_PREDICADOR |

Los códigos ya canónicos se conservan. Perder peso, mejorar condición y mantener actividad no tienen equivalencia directa. FastAPI admite RESISTENCIA_MUSCULAR, pero no se infiere desde esos objetivos. Spring rechaza grupos y equipos no representados con 422; no los ignora ni los sustituye.

FastAPI admite niveles PRINCIPIANTE, INTERMEDIO y AVANZADO. Sus grupos son ABDOMINALES, ANTEBRAZOS, BICEPS, CUADRICEPS, ESPALDA, GLUTEOS, HOMBROS, ISQUIOTIBIALES, PANTORRILLAS, PECHO y TRICEPS. Equipos: BANCO, BANCO_PREDICADOR, BANDA_ELASTICA, BARRA, BARRA_DOMINADAS, BARRA_EZ, CAJON_PLATAFORMA, MANCUERNAS, MAQUINA, PARALELAS, PESO_CORPORAL, PLATAFORMA_ELEVACION y POLEA. El encoder del artefacto no contiene ANTEBRAZOS; su aceptación por el generador no garantiza candidatos.

Los demás predictores vienen del catálogo, no del formulario. Tipo: AISLAMIENTO o COMPUESTO. Dificultad: BASICA, INTERMEDIA o AVANZADA. Modalidad: BANDA, MAQUINA, PESO_CORPORAL, PESO_LIBRE o POLEA. Lateralidad: BILATERAL o UNILATERAL. Estabilidad: BAJA, MEDIA o ALTA; el encoder también conserva un valor histórico con tabulador antes de MEDIA. Patrones: ABDUCCION_CADERA, ABDUCCION_HOMBRO, ABDUCCION_HORIZONTAL_HOMBRO, ADUCCION_HORIZONTAL_HOMBRO, BISAGRA_CADERA, DESCENSO_PLATAFORMA, EMPUJE_HORIZONTAL, EMPUJE_PIERNAS, EMPUJE_VERTICAL, ESTABILIZACION_CORE, EXTENSION_CADERA, EXTENSION_CODO, EXTENSION_HOMBRO, EXTENSION_RODILLA, FLEXION_CADERA, FLEXION_CODO, FLEXION_PLANTAR, FLEXION_RODILLA, FLEXION_TRONCO, FONDOS, SENTADILLA, SUBIDA_PLATAFORMA, TIRON_HORIZONTAL, TIRON_VERTICAL y ZANCADA.

El caso avanzado, 45 minutos y BANCO_PREDICADOR devolvió 400 con `musculo: CORE` y `Grupo muscular no válido`. Con `musculo: ABDOMINALES` devolvió 200, INCOMPLETA, 3 de 4: E100, E096 y E099. Los tres son de peso corporal; el banco predicador se conservó en la solicitud, pero el catálogo no lo requiere para esos ejercicios. Vue informa que la propuesta es parcial. Spring registra la categoría segura de los errores 400/422 del proveedor sin publicar su cuerpo.
