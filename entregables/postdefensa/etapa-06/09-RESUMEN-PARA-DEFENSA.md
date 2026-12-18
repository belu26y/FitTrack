# Resumen para defensa

**¿Cómo se adapta una propuesta?** El usuario elige objetivo, tiempo y nivel. FITTRACK comprueba qué ejercicios son compatibles con el equipo, las restricciones y la planificación. Si dispone de antecedentes pertinentes, ajusta series o repeticiones con evidencia comparable. Si la persona es nueva, ofrece un punto de partida, sin inventar historial.

**¿Qué hace Random Forest?** Da prioridad a un ejercicio para un objetivo, un nivel y un grupo usando seis atributos del ejercicio. Esa prioridad interviene en el orden. Spring aplica, entre otras reglas, qué ejercicios pueden competir y cómo ajustar la dosis. Quitar experimentalmente los votos cambia algunas selecciones y deja otras iguales. La prioridad no es una probabilidad de ganar fuerza.

**¿Cuántos datos usa?** El artefacto original usa un catálogo de 900 filas, con 100 ejercicios y 83 estructuras relacionadas. Las filas etiquetan prioridad; no son sesiones de entrenamiento. El historial sintético de 526 sesiones sirve para probar progreso y está separado.

**¿Cómo se justificó el tamaño?** Se apartaron 171 filas por estructura. Se hicieron particiones agrupadas del desarrollo, se compararon tamaños y se observaron pequeñas ganancias después del 80 %. El tamaño efectivo elegido fue 576 filas de desarrollo. En reserva se reconocieron 9 de 12 BAJA. La curva respalda una referencia para este catálogo, con margen para evaluar ejemplos nuevos e independientes.

**¿Cómo se agregan experiencias?** Una sesión vinculada admite valoración voluntaria. El usuario puede autorizar su uso y retirar ese permiso. Una revisión posterior aporta una etiqueta y una razón solo si la evidencia es apta. La exportación selecciona casos autorizados y revisados con procedencia y excluye duplicados o conflictos. La demostración usa fixtures.

**¿Cuándo actualizar?** Cuando haya casos reales consentidos y revisados, cobertura de escenarios difíciles y una reserva independiente de personas y estructuras. Hasta entonces se conserva el bosque actual. Las pruebas funcionales demuestran que el flujo funciona y que responde a distintos contextos. Aún falta medir la utilidad real para usuarios.
