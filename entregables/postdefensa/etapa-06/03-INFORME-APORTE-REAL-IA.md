# Aporte real del modelo

Se ejecutó el mismo `jornada.construir` dos veces por solicitud. La referencia reemplaza temporalmente el estimador solo dentro del proceso de prueba: prioridad intermedia y puntuación cero, iguales a los valores de respaldo que usa el ranking cuando no tiene voto. Su vector nulo es un artefacto de prueba, sin interpretación probabilística. El modelo productivo, candidatos, reglas de cobertura, compatibilidad, tiempo, diversidad, desempates y dosis provisional se mantienen. La marca cruda `modeloAplicado` en la referencia refleja instrumentación del motor y no prueba uso del bosque. La comparación del historial y de las restricciones reales se hace en Spring, que no se reemplaza por la simulación.

| Contraste sintético | Híbrido | Referencia |
|---|---|---|
| A, principiante con máquina y corporal | 49, 51, 50, 54 | 49, 51, 50, 54 |
| B/D2, intermedio con catálogo de pecho | 44, 52, 46, 47 | 44, 51, 46, 47 |
| C, avanzado | 44, 56, 52, 46 | 44, 56, 51, 45 |
| E1, disponibilidad de máquinas | 54, 51, 49, 50 | 49, 51, 50, 54 |
| E2, barra y banco | 44, 46, 55, 54 | 44, 46, 54, 55 |
| F1, candidato 44 excluido | 46, 52, 47, 48 | 46, 51, 47, 48 |
| I, mantener actividad | 44, 51, 46, 47 | 44, 51, 46, 47 |

Los contrastes conservan los mismos minutos estimados y cobertura entre brazos. A no cambia con RF porque los cuatro candidatos elegibles caben y las reglas mantienen su orden. I no genera votos para ese objetivo general. En E cambia el orden, y el cambio de equipo por sí mismo ya modifica el conjunto elegible. El voto fijo de E049 también varía al cambiar únicamente nivel. En F2, FastAPI recibe lista vacía y retorna cero ejercicios; Spring con evaluación real rechaza la jornada sin alternativas con HTTP 422. El retiro de un candidato ocurre antes de la inferencia.

Por tanto, el bosque aporta priorización dentro de una solución híbrida en ciertos escenarios. La personalización por equipo, perfil e historial también ocurre con reglas de negocio. Estos resultados demuestran comportamiento funcional y trazabilidad. Faltan evaluaciones independientes de utilidad, seguridad o resultados deportivos para afirmar que una selección distinta es mejor.

[Entradas, votos, selección y dosis](CONTRAFACTUALES.json)
