# Cobertura y etiquetado

## Deficiencias verificadas

- **Cantidad y diversidad.** 900 escenarios de catálogo equivalen a 83 grupos de ejercicios relacionados. Pantorrillas tiene 45 filas y 4 estructuras, abdominales 45 y 5, frente a espalda con 135 y 14. Cualquier incremento debe agregar familias distintas y mantener particiones agrupadas. La banda representa solo 18 filas en el inventario de la etapa 2.
- **Cruces de objetivo y nivel.** Cada celda tiene 100 ejercicios por diseño. La clase BAJA se concentra en 21 ejercicios del nivel principiante, 21 filas por objetivo. Bíceps carece de BAJA y resistencia muscular carece de ALTA. Son ceros de la política de etiquetas que deben discutirse con profesionales antes de intentar balancearlos.
- **Errores históricos.** Tres BAJA→MEDIA y dos MEDIA→ALTA corresponden a un solo ejercicio, E012 (dominada pronada avanzada, peso corporal, bilateral). Los tres errores BAJA son el mismo ejercicio bajo los tres objetivos para principiante. La repetición identifica una familia prioritaria y no tres causas independientes. Los dos errores restantes fueron E054 y E089. El patrón observado no identifica qué predictor causó cada error. El CSV conserva la combinación real y el origen de la etiqueta.
- **Información marginal.** En desarrollo, lateralidad tuvo la menor asociación individual con la clase (0,0094 nats), seguida por músculo (0,0344). Objetivo (0,1461), estabilidad (0,1066) y dificultad (0,0979) tuvieron mayor asociación marginal. Esto describe la rúbrica y no mide ganancia causal ni justifica eliminar variables. Un ensayo de ablación requeriría una validación interna agrupada y una reserva nueva para confirmar su utilidad.

## Límites de representación

E009 y E010 son jalones con agarres distintos que V17 documenta con la misma proyección estructural. E035 y E036 son prensas con orientaciones diferentes que comparten proyección. Un modelo con los mismos nueve predictores no distingue sus votos para igual objetivo, nivel y grupo. La identidad de equipo, ajuste verificable, agarre, asistencia efectiva, configuración corporal y registros comparables pueden cambiar la recomendación práctica. FITTRACK ya maneja parte de ese contexto mediante reglas de Spring. No se identificó evidencia suficiente para entrenar esos atributos ni se propone agregarlos automáticamente al payload ML.

## Escenarios para revisión

V12 y V17 del catálogo versionado documentan `FT037` (aducción guiada, aductores, máquina, nivel inicial), `FT046` (curl de muñeca, antebrazos, mancuerna y banco, nivel inicial) y `FT036/E025` (abducción guiada, máquina, nivel inicial). V12 clasifica FT036 con abductores y el catálogo fuente E025 en V17 describe glúteos como principal. Revisar esa diferencia semántica antes de generar etiquetas. Comparar variantes de aducción/abducción con ejes y soporte distintos, muñeca del lado derecho/izquierdo sin contar lados equivalentes como familias separadas y dominadas con asistencia explícita frente a dominadas sin asistencia. Registrar fuente del ejercicio y confirmar equipo, técnica, dificultad y estabilidad. Las fuentes son fichas de software, no evidencia longitudinal. Los ejercicios sin enlace pueden seguir participando mediante reglas operativas.

## Etiquetado y revisión

Los puntajes de compatibilidad de nivel/dificultad y objetivo/tipo asignan ALTA con 4, MEDIA con 2–3 y BAJA con 1 o menos. `REVISION_CASOS` modifica casos según claves de evaluación. La consistencia del recálculo con el libro no convierte las reglas en juicios independientes. BAJA expresa prioridad relativa para la situación, sin indicar peligro. Los ejemplos a revisar primero son E012 y variantes asistidas, estructuras de músculos poco cubiertos y decisiones donde experiencia/equipo alteran pertinencia con el mismo vector.

La [plantilla](PLANTILLA-EVALUACION-PROFESIONAL.csv) se entrega vacía. La evaluación independiente debe registrar primero el juicio y la justificación sin mostrar etiqueta previa ni voto. Posteriormente se puede adjuntar procedencia y acuerdo o adjudicación. Si una revisión es interna o de la responsable, documentar autor y fecha cuando consten. Una etiqueta externa requiere valoración realmente realizada y trazable.

