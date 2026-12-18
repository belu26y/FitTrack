# Historial sintético experimental actualizado

`HISTORIAL-SINTETICO-V2.json` es un paquete por referencia: manifiesto con las huellas de los once Excel base intactos y un delta nuevo para pruebas. Su corte es el **15 de diciembre de 2026**, fecha local de ejecución. No cambia la fecha de registros existentes ni contiene sesiones posteriores al corte. `ampliar_historial.py` construye secuencias deterministas sin aleatoriedad y permite repetirlas con `--fecha 2026-12-15 --salida otra-ruta.json`. La validación comprueba claves, orden cronológico, vínculo perfil/rutina/sesión/ejercicio y ausencia de ejecución en sesiones canceladas.

| Entidad | Base auditada | Delta | Total |
|---|---:|---:|---:|
| Perfiles | 10 | 9 | 19 |
| Sesiones | 483 | 43 | 526 |
| Ejecuciones | 2.122 | 42 | 2.164 |
| Mediciones | 53 | 0 | 53 |
| Rutinas | 34 | 8 | 42 |
| Ejercicios planificados | 146 | 8 | 154 |
| Patrones esperados | 12 | 17 | 29 |

Los nueve perfiles cubren carga creciente con récord de 85 kg anterior al registro de 80 kg, incremento de repeticiones con carga fija, más series y volumen sin mejora inferida, posible estancamiento con ocho registros en 49 días, irregularidad y tres fechas consecutivas para constancia, cancelación, duración sin carga, base cero, una única sesión y ausencia de historial. No se añadieron medidas corporales porque esos controles no las requieren. Se incluyen las cantidades mínimas de sesiones que permiten representar cada secuencia y, para meseta, superar los umbrales del análisis existente. Cada registro de delta se marca sintético y usa IDs referidos al catálogo de ejercicios (E044, E016, E099).

Las pruebas Python verifican el paquete, los extremos y condiciones temporales. Además se cargó una muestra del delta en el esquema desechable de FinalPostgresTests: extremos cronológicos con récord intermedio, duración, base cero, perfil vacío y meseta. Se verificaron las respuestas reales del dashboard y de tendencias. El paquete no se cargó en Neon ni se incorporó al corpus de prioridad.
