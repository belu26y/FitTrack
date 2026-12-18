# Personalización individual

La jornada automática de Vue y Flutter envía objetivo, minutos, nivel solicitado y grupos opcionales. También reconoce avisos de sesiones del día anterior. Spring toma el perfil y el contexto de la cuenta autenticada. Su controlador `RutinaIaController.jornadaAutomatica` aplica elegibilidad y prepara el catálogo y los grupos. `MlClient.generarJornada` invoca FastAPI. Después Spring valida la respuesta, adapta la dosis y construye explicaciones por ejercicio. Flutter y Vue las muestran en el desplegable de la etapa 4.

| Variable | Origen, procesamiento y efecto | ¿La recibe RF? | Evidencia |
|---|---|---|---|
| Objetivo | ID seleccionado, catálogo activo, código de estrategia. Hipertrofia y fuerza pueden votar. Los objetivos generales se resuelven por reglas | Sí, cuando tiene categoría aprendida | Caso I y pruebas de criterios de objetivo Python |
| Nivel confirmado y registrado | Nivel de formulario y perfil. `ContextoFisicoJornada.nivelAplicado` limita el aplicado; filtra dificultad, cambia dosis y puede cambiar voto | Sí, nivel aplicado | Casos D1/D2 y voto aislado E049. `experienciaRegistradaMenorConservaDescansoYReduceSeries` |
| Grupo muscular | Elegido o calculado por actividad y agenda, intersectado con ficha principal/secundaria, con traducción CORE a ABDOMINALES | Sí, para grupos reconocidos | Casos FastAPI con pecho; prueba Spring del cambio por historial |
| Seis atributos | Tipo, dificultad, patrón, modalidad, lateralidad y estabilidad del catálogo XLSX, enlazados por código; dificultad también limita catálogo y patrón aporta diversidad | Sí | `jornada.py` y entradas exactas de `CONTRAFACTUALES.json` |
| Equipo | Preferencia confirmada y relaciones del catálogo, filtro opcional antes de enviar candidatos; corporal puede admitirse | No, modalidad sí es atributo del ejercicio | E1/E2 y verificación real Spring de filtro activo |
| Minutos, disponibilidad, plan y zona | Formulario, perfil y agenda. Minutos limitan dosis y cupo; disponibilidad y plan pueden modificar reparto; zona fija el día | No | Pruebas de tiempo, disponibilidad, plan y avisos |
| Preferencias y restricciones | Evaluación y variantes, exclusiones por vínculo y preferencia de inicio gradual. Una preferencia puede desempatar en FastAPI sin entrar a la predicción | No | Casos F y pruebas Spring de exclusión y ausencia de alternativas |
| Historial previo y frecuencia | Sesiones completadas de la cuenta. Exposición reciente altera grupos y solapamiento; series comparables del mismo ejercicio ajustan dosis o permiten una referencia; frecuencia se trata mediante contexto/plan y análisis, no como variable RF | No | B, G y H, más aislamiento de sesión ajena |
| Peso y estatura | Peso vigente, carga corporal documentada y límites de equipo; estatura contrastada con rangos ergonómicos de un equipo identificado. Fuera del contexto pertinente no se infiere capacidad | No | `EvaluacionJornada`, prueba Spring de equivalencia por estatura y pruebas de peso fechado |
| Edad, género y RIR | Perfil valida contexto; edad o género no clasifican capacidad. RIR aporta referencia solo si la evidencia se repite y resulta compatible | No | `ContextoFisicoJornadaTests`, `DosificacionJornadaTests` y trazabilidad de RIR |

Los resultados FastAPI incluyen candidatos, orden, votos y dosis provisional. La matriz distingue ese nivel de los resultados Spring, donde aparecen dosis definitiva y motivos. Un usuario nuevo con perfil válido puede generar sin entrenamientos previos. Las explicaciones se basan en filtros y reglas observados o en votos reales, sin prometer resultados físicos.

Casos B/G/H. La prueba real de jornada mantiene el perfil y comprueba que una sesión ajena deja intactos días y motivos. Añadir la sesión propia en su agenda de prueba cambia los grupos y activa `TRABAJO_RECIENTE`; la agenda forma parte de ese control. La prueba unitaria H aísla el historial manteniendo perfil, candidatos y declaraciones: sin antecedentes, 2 series y hasta 12 repeticiones; con 9 series comparables, 3 series y hasta 10. G distingue `INSUFICIENTE` de `CONTRADICTORIO`. La evidencia insuficiente conserva un inicio prudente y no impone kilos. No se registraron datos privados.

[Casos](02-MATRIZ-CASOS-INDIVIDUALES.csv) · [Trazas experimentales](CONTRAFACTUALES.json)
