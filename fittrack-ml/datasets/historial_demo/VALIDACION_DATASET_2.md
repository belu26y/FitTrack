# Validación Dataset 2

Fecha de validación: 2026-11-10T17:18:24-04:00 (America/La_Paz).

**VALIDACIÓN DATASET 2: APROBADA**

## Criterios

Lectura con openpyxl, sin guardar Excel. Normalización Unicode NFC y espacios exteriores; sin corregir nombres, IDs o grupos.
Fecha de corte tomada de RESUMEN/Fecha máxima, no del reloj. Período por usuario: corte menos semanas documentadas + 1 día.
Historial aproximado permitido: 8–22 semanas. Semanas reales: días entre primera y última sesión / 7; tolerancia de una semana.
Frecuencia: semanas calendario lunes–domingo del período documentado, incluidas semanas vacías; mayoría estricta con 3–5 completadas.
Frecuencia irregular genera advertencia, no error. Duración completada: 5–240 min. Límites amplios: 1000 kg y 200 reps por serie.
Ejercicios adicionales: SUSTITUCION=NO, ausentes de rutina base, añadidos al final y con todo el plan conservado en sus posiciones. Se contabilizan sin advertencia; si no puede demostrarse esta estructura, se mantiene advertencia de caso ambiguo.
Estos límites son controles técnicos de plausibilidad, no criterios clínicos ni validación de rendimiento humano.
Series: cada par S<n> con carga o reps representa una serie; pares incompletos son errores. Carga cero es válida.
Volumen externo = suma carga × reps; peso corporal no se imputa. Mancuernas conservan carga por mancuerna según CONVENCIONES.
Patrones: solo referencias, catálogo conceptual y cobertura; no se infieren tendencias ni se clasifica ML.
Las hojas PERFIL/RESUMEN/CONVENCIONES contienen títulos y bloques; sus filas de estructura incluyen metadatos, no solo registros.

## Estadísticas reales

- Usuarios: 10; sesiones: 483; completadas: 480; canceladas: 3.
- Ejercicios ejecutados: 2122; series representadas: 6672; ejercicios únicos ejecutados: 30.
- Mediciones: 53; sustituciones: 0; adicionales identificados: 49.
- Fechas reales: 2026-06-15 a 2026-11-07; corte documentado: 2026-11-08.
- Grupos ejecutados: BICEPS, CUADRICEPS, ESPALDA, GLUTEOS, HOMBROS, ISQUIOTIBIALES, PANTORRILLAS, PECHO, TRICEPS.
- Carga externa mínima/máxima (kg): 4–137.5; reps: 4–15.
- Peso corporal mínimo/máximo (kg, perfiles y mediciones): 55.8–87.2.
- Volumen externo total aproximado: 2,124,713.00 kg·reps.
- Errores: 0; advertencias: 1.

## Resultados por usuario

| ID / usuario | Primera | Última | Semanas reales / meses aprox. | Sesiones / completadas | Ejecuciones | Series | Frecuencia | Errores / avisos |
|---|---|---|---|---|---|---|---|---|
| U001 Camila Vargas | 2026-06-15 | 2026-11-07 | 20.71 / 4.77 | 84 / 84 | 386 | 1211 | OK | 0 / 0 |
| U002 Mateo Salazar | 2026-06-15 | 2026-11-06 | 20.57 / 4.73 | 63 / 62 | 279 | 868 | ADVERTENCIA INFORMATIVA | 0 / 1 |
| U003 Valentina Rojas | 2026-07-13 | 2026-11-06 | 16.57 / 3.81 | 51 / 51 | 223 | 698 | OK | 0 / 0 |
| U004 Diego Mendoza | 2026-07-13 | 2026-11-06 | 16.57 / 3.81 | 65 / 65 | 283 | 890 | OK | 0 / 0 |
| U005 Sofía Fernández | 2026-08-10 | 2026-11-06 | 12.57 / 2.89 | 39 / 39 | 161 | 519 | OK | 0 / 0 |
| U006 Nicolás Romero | 2026-08-10 | 2026-11-07 | 12.71 / 2.93 | 52 / 51 | 234 | 722 | OK | 0 / 0 |
| U007 Lucía Herrera | 2026-08-10 | 2026-11-06 | 12.57 / 2.89 | 39 / 39 | 169 | 548 | OK | 0 / 0 |
| U008 Andrés Castillo | 2026-09-07 | 2026-11-06 | 8.57 / 1.97 | 27 / 27 | 114 | 366 | OK | 0 / 0 |
| U009 Mariana López | 2026-09-07 | 2026-11-07 | 8.71 / 2.01 | 36 / 35 | 162 | 496 | OK | 0 / 0 |
| U010 Gabriel Torres | 2026-09-07 | 2026-11-06 | 8.57 / 1.97 | 27 / 27 | 111 | 354 | OK | 0 / 0 |

### U001

- Perfil: {'Camila Vargas · U001': None, 'Campo': 'Valor', 'ID_USUARIO': 'U001', 'Nombre': 'Camila', 'Apellido': 'Vargas', 'Correo demo': 'camila.vargas@fittrack-demo.test', 'Género de perfil': 'FEMENINO', 'Fecha nacimiento': 37329, 'Estatura cm': 164, 'Peso inicial kg': 61.5, 'Nivel': 'INTERMEDIO', 'Objetivos': 'HIPERTROFIA|FUERZA', 'Disponibilidad': 5, 'Semanas historial': 21, 'Frecuencia objetivo': 4, 'Patrón sintético': 'PROGRESO_GENERAL', 'Descripción': 'Progreso sostenido con pequeñas fluctuaciones; buena adherencia.'}.
- Completadas por semana (fecha del lunes): {'2026-06-15': 4, '2026-06-22': 4, '2026-06-29': 4, '2026-07-06': 4, '2026-07-13': 4, '2026-07-20': 4, '2026-07-27': 4, '2026-08-03': 4, '2026-08-10': 4, '2026-08-17': 4, '2026-08-24': 4, '2026-08-31': 4, '2026-09-07': 4, '2026-09-14': 4, '2026-09-21': 4, '2026-09-28': 4, '2026-10-05': 4, '2026-10-12': 4, '2026-10-19': 4, '2026-10-26': 4, '2026-11-02': 4}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 21, 'E009': 21, 'E010': 21, 'E016': 21, 'E019': 21, 'E025': 21, 'E030': 21, 'E034': 21, 'E037': 21, 'E044': 21, 'E047': 21, 'E058': 21, 'E059': 21, 'E061': 8, 'E073': 21, 'E086': 21, 'E087': 21, 'E091': 21, 'E095': 21}.

### U002

- Perfil: {'Mateo Salazar · U002': None, 'Campo': 'Valor', 'ID_USUARIO': 'U002', 'Nombre': 'Mateo', 'Apellido': 'Salazar', 'Correo demo': 'mateo.salazar@fittrack-demo.test', 'Género de perfil': 'MASCULINO', 'Fecha nacimiento': 36394, 'Estatura cm': 178, 'Peso inicial kg': 79, 'Nivel': 'INTERMEDIO', 'Objetivos': 'FUERZA|HIPERTROFIA', 'Disponibilidad': 4, 'Semanas historial': 21, 'Frecuencia objetivo': 3, 'Patrón sintético': 'PROGRESO_Y_ESTANCAMIENTO', 'Descripción': 'Progreso inicial; press banca se estabiliza en la segunda mitad.'}.
- Completadas por semana (fecha del lunes): {'2026-06-15': 3, '2026-06-22': 3, '2026-06-29': 3, '2026-07-06': 3, '2026-07-13': 3, '2026-07-20': 3, '2026-07-27': 3, '2026-08-03': 3, '2026-08-10': 3, '2026-08-17': 3, '2026-08-24': 3, '2026-08-31': 3, '2026-09-07': 3, '2026-09-14': 3, '2026-09-21': 3, '2026-09-28': 3, '2026-10-05': 3, '2026-10-12': 3, '2026-10-19': 3, '2026-10-26': 2, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 21, 'E009': 21, 'E010': 20, 'E016': 21, 'E030': 21, 'E037': 21, 'E044': 21, 'E047': 20, 'E058': 21, 'E059': 20, 'E061': 10, 'E073': 20, 'E086': 21, 'E091': 21}.

### U003

- Perfil: {'Valentina Rojas · U003': None, 'Campo': 'Valor', 'ID_USUARIO': 'U003', 'Nombre': 'Valentina', 'Apellido': 'Rojas', 'Correo demo': 'valentina.rojas@fittrack-demo.test', 'Género de perfil': 'FEMENINO', 'Fecha nacimiento': 37630, 'Estatura cm': 168, 'Peso inicial kg': 64, 'Nivel': 'INTERMEDIO', 'Objetivos': 'HIPERTROFIA', 'Disponibilidad': 4, 'Semanas historial': 17, 'Frecuencia objetivo': 3, 'Patrón sintético': 'ESTABILIDAD', 'Descripción': 'Rendimiento estable con mejoras pequeñas y oscilaciones normales.'}.
- Completadas por semana (fecha del lunes): {'2026-07-13': 3, '2026-07-20': 3, '2026-07-27': 3, '2026-08-03': 3, '2026-08-10': 3, '2026-08-17': 3, '2026-08-24': 3, '2026-08-31': 3, '2026-09-07': 3, '2026-09-14': 3, '2026-09-21': 3, '2026-09-28': 3, '2026-10-05': 3, '2026-10-12': 3, '2026-10-19': 3, '2026-10-26': 3, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 17, 'E009': 17, 'E010': 17, 'E016': 17, 'E030': 17, 'E037': 17, 'E044': 17, 'E047': 17, 'E058': 17, 'E059': 17, 'E061': 2, 'E073': 17, 'E086': 17, 'E091': 17}.

### U004

- Perfil: {'Diego Mendoza · U004': None, 'Campo': 'Valor', 'ID_USUARIO': 'U004', 'Nombre': 'Diego', 'Apellido': 'Mendoza', 'Correo demo': 'diego.mendoza@fittrack-demo.test', 'Género de perfil': 'MASCULINO', 'Fecha nacimiento': 35737, 'Estatura cm': 181, 'Peso inicial kg': 84, 'Nivel': 'INTERMEDIO', 'Objetivos': 'FUERZA|HIPERTROFIA', 'Disponibilidad': 5, 'Semanas historial': 17, 'Frecuencia objetivo': 4, 'Patrón sintético': 'ADHERENCIA_IRREGULAR', 'Descripción': 'Semanas de 3 a 5 sesiones; progresión no lineal.'}.
- Completadas por semana (fecha del lunes): {'2026-07-13': 5, '2026-07-20': 5, '2026-07-27': 3, '2026-08-03': 4, '2026-08-10': 4, '2026-08-17': 4, '2026-08-24': 5, '2026-08-31': 4, '2026-09-07': 4, '2026-09-14': 3, '2026-09-21': 3, '2026-09-28': 3, '2026-10-05': 3, '2026-10-12': 5, '2026-10-19': 4, '2026-10-26': 3, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 32, 'E009': 32, 'E016': 17, 'E035': 17, 'E037': 17, 'E044': 31, 'E048': 16, 'E058': 31, 'E061': 6, 'E064': 17, 'E068': 17, 'E075': 16, 'E083': 17, 'E091': 17}.

### U005

- Perfil: {'Sofía Fernández · U005': None, 'Campo': 'Valor', 'ID_USUARIO': 'U005', 'Nombre': 'Sofía', 'Apellido': 'Fernández', 'Correo demo': 'sofía.fernández@fittrack-demo.test', 'Género de perfil': 'FEMENINO', 'Fecha nacimiento': 38156, 'Estatura cm': 160, 'Peso inicial kg': 56, 'Nivel': 'PRINCIPIANTE', 'Objetivos': 'HIPERTROFIA', 'Disponibilidad': 3, 'Semanas historial': 13, 'Frecuencia objetivo': 3, 'Patrón sintético': 'DATOS_LIMITADOS', 'Descripción': 'Tres meses de historial, con algunos ejercicios de baja recurrencia.'}.
- Completadas por semana (fecha del lunes): {'2026-08-10': 3, '2026-08-17': 3, '2026-08-24': 3, '2026-08-31': 3, '2026-09-07': 3, '2026-09-14': 3, '2026-09-21': 3, '2026-09-28': 3, '2026-10-05': 3, '2026-10-12': 3, '2026-10-19': 3, '2026-10-26': 3, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 13, 'E009': 13, 'E010': 13, 'E017': 13, 'E032': 13, 'E035': 13, 'E041': 13, 'E047': 13, 'E049': 13, 'E058': 13, 'E061': 5, 'E083': 13, 'E084': 13}.

### U006

- Perfil: {'Nicolás Romero · U006': None, 'Campo': 'Valor', 'ID_USUARIO': 'U006', 'Nombre': 'Nicolás', 'Apellido': 'Romero', 'Correo demo': 'nicolás.romero@fittrack-demo.test', 'Género de perfil': 'MASCULINO', 'Fecha nacimiento': 34846, 'Estatura cm': 176, 'Peso inicial kg': 77.5, 'Nivel': 'AVANZADO', 'Objetivos': 'FUERZA|HIPERTROFIA', 'Disponibilidad': 5, 'Semanas historial': 13, 'Frecuencia objetivo': 4, 'Patrón sintético': 'PROGRESO_MIXTO', 'Descripción': 'Buen progreso en espalda; sentadilla se estabiliza en la segunda mitad.'}.
- Completadas por semana (fecha del lunes): {'2026-08-10': 4, '2026-08-17': 4, '2026-08-24': 4, '2026-08-31': 4, '2026-09-07': 4, '2026-09-14': 4, '2026-09-21': 4, '2026-09-28': 4, '2026-10-05': 4, '2026-10-12': 4, '2026-10-19': 4, '2026-10-26': 4, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 13, 'E009': 13, 'E010': 13, 'E016': 25, 'E030': 13, 'E035': 12, 'E037': 25, 'E047': 13, 'E059': 13, 'E061': 5, 'E064': 13, 'E068': 13, 'E073': 13, 'E083': 12, 'E086': 13, 'E091': 25}.

### U007

- Perfil: {'Lucía Herrera · U007': None, 'Campo': 'Valor', 'ID_USUARIO': 'U007', 'Nombre': 'Lucía', 'Apellido': 'Herrera', 'Correo demo': 'lucía.herrera@fittrack-demo.test', 'Género de perfil': 'FEMENINO', 'Fecha nacimiento': 36780, 'Estatura cm': 166, 'Peso inicial kg': 62, 'Nivel': 'INTERMEDIO', 'Objetivos': 'HIPERTROFIA|RESISTENCIA_MUSCULAR', 'Disponibilidad': 4, 'Semanas historial': 13, 'Frecuencia objetivo': 3, 'Patrón sintético': 'MEJORA_VOLUMEN', 'Descripción': 'Carga sube lentamente; volumen mejora por repeticiones y algunas series extra.'}.
- Completadas por semana (fecha del lunes): {'2026-08-10': 3, '2026-08-17': 3, '2026-08-24': 3, '2026-08-31': 3, '2026-09-07': 3, '2026-09-14': 3, '2026-09-21': 3, '2026-09-28': 3, '2026-10-05': 3, '2026-10-12': 3, '2026-10-19': 3, '2026-10-26': 3, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 13, 'E009': 13, 'E010': 13, 'E016': 13, 'E030': 13, 'E037': 13, 'E044': 13, 'E047': 13, 'E058': 13, 'E059': 13, 'E073': 13, 'E086': 13, 'E091': 13}.

### U008

- Perfil: {'Andrés Castillo · U008': None, 'Campo': 'Valor', 'ID_USUARIO': 'U008', 'Nombre': 'Andrés', 'Apellido': 'Castillo', 'Correo demo': 'andrés.castillo@fittrack-demo.test', 'Género de perfil': 'MASCULINO', 'Fecha nacimiento': 35831, 'Estatura cm': 183, 'Peso inicial kg': 86, 'Nivel': 'INTERMEDIO', 'Objetivos': 'HIPERTROFIA', 'Disponibilidad': 3, 'Semanas historial': 9, 'Frecuencia objetivo': 3, 'Patrón sintético': 'ESTANCAMIENTO_TREN_INFERIOR', 'Descripción': 'Tren superior progresa lentamente; tren inferior se estabiliza.'}.
- Completadas por semana (fecha del lunes): {'2026-09-07': 3, '2026-09-14': 3, '2026-09-21': 3, '2026-09-28': 3, '2026-10-05': 3, '2026-10-12': 3, '2026-10-19': 3, '2026-10-26': 3, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 9, 'E009': 9, 'E010': 9, 'E017': 9, 'E032': 9, 'E035': 9, 'E041': 9, 'E047': 9, 'E049': 9, 'E058': 9, 'E061': 6, 'E083': 9, 'E084': 9}.

### U009

- Perfil: {'Mariana López · U009': None, 'Campo': 'Valor', 'ID_USUARIO': 'U009', 'Nombre': 'Mariana', 'Apellido': 'López', 'Correo demo': 'mariana.lópez@fittrack-demo.test', 'Género de perfil': 'FEMENINO', 'Fecha nacimiento': 37227, 'Estatura cm': 162, 'Peso inicial kg': 59, 'Nivel': 'PRINCIPIANTE', 'Objetivos': 'HIPERTROFIA', 'Disponibilidad': 5, 'Semanas historial': 9, 'Frecuencia objetivo': 4, 'Patrón sintético': 'PROGRESO_INICIAL_RAPIDO', 'Descripción': 'Mejora rápida inicial de principiante; después el progreso se modera.'}.
- Completadas por semana (fecha del lunes): {'2026-09-07': 4, '2026-09-14': 4, '2026-09-21': 4, '2026-09-28': 4, '2026-10-05': 4, '2026-10-12': 4, '2026-10-19': 3, '2026-10-26': 4, '2026-11-02': 4}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 9, 'E009': 9, 'E016': 9, 'E019': 9, 'E025': 9, 'E034': 9, 'E035': 9, 'E037': 9, 'E044': 8, 'E048': 8, 'E058': 8, 'E061': 4, 'E064': 9, 'E068': 9, 'E075': 8, 'E083': 9, 'E087': 9, 'E091': 9, 'E095': 9}.

### U010

- Perfil: {'Gabriel Torres · U010': None, 'Campo': 'Valor', 'ID_USUARIO': 'U010', 'Nombre': 'Gabriel', 'Apellido': 'Torres', 'Correo demo': 'gabriel.torres@fittrack-demo.test', 'Género de perfil': 'MASCULINO', 'Fecha nacimiento': 37467, 'Estatura cm': 174, 'Peso inicial kg': 72, 'Nivel': 'PRINCIPIANTE', 'Objetivos': 'FUERZA|RESISTENCIA_MUSCULAR', 'Disponibilidad': 4, 'Semanas historial': 9, 'Frecuencia objetivo': 3, 'Patrón sintético': 'PROGRESO_TEMPRANO', 'Descripción': 'Dos meses de historial con señales iniciales y algunos ejercicios con pocos puntos.'}.
- Completadas por semana (fecha del lunes): {'2026-09-07': 3, '2026-09-14': 3, '2026-09-21': 3, '2026-09-28': 3, '2026-10-05': 3, '2026-10-12': 3, '2026-10-19': 3, '2026-10-26': 3, '2026-11-02': 3}.
- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {'E005': 9, 'E009': 9, 'E010': 9, 'E017': 9, 'E032': 9, 'E035': 9, 'E041': 9, 'E047': 9, 'E049': 9, 'E058': 9, 'E061': 3, 'E083': 9, 'E084': 9}.

## Consistencia con Dataset 1

- Catálogo: 100 ejercicios; IDs: E001, E002, E003, E004, E005, E006, E007, E008, E009, E010, E011, E012, E013, E014, E015, E016, E017, E018, E019, E020, E021, E022, E023, E024, E025, E026, E027, E028, E029, E030, E031, E032, E033, E034, E035, E036, E037, E038, E039, E040, E041, E042, E043, E044, E045, E046, E047, E048, E049, E050, E051, E052, E053, E054, E055, E056, E057, E058, E059, E060, E061, E062, E063, E064, E065, E066, E067, E068, E069, E070, E071, E072, E073, E074, E075, E076, E077, E078, E079, E080, E081, E082, E083, E084, E085, E086, E087, E088, E089, E090, E091, E092, E093, E094, E095, E096, E097, E098, E099, E100.
- Ejercicios desconocidos: 0 (ninguno).
- Diferencias únicas de nombre/grupo: 0.

| ID | Nombre Dataset 1 | Grupo principal |
|---|---|---|
| E001 | Remo inclinado con barra | ESPALDA |
| E002 | Remo Pendlay | ESPALDA |
| E003 | Remo con mancuerna a una mano | ESPALDA |
| E004 | Remo con mancuernas con pecho apoyado | ESPALDA |
| E005 | Remo sentado en polea | ESPALDA |
| E006 | Remo unilateral en polea | ESPALDA |
| E007 | Remo en máquina con pecho apoyado | ESPALDA |
| E008 | Remo T en máquina | ESPALDA |
| E009 | Jalón al pecho con agarre pronado | ESPALDA |
| E010 | Jalón al pecho con agarre neutro | ESPALDA |
| E011 | Jalón unilateral en polea | ESPALDA |
| E012 | Dominadas con agarre pronado | ESPALDA |
| E013 | Dominadas con agarre supino | ESPALDA |
| E014 | Pullover en polea con brazos extendidos | ESPALDA |
| E015 | Remo invertido | ESPALDA |
| E016 | Hip thrust con barra | GLUTEOS |
| E017 | Hip thrust en máquina | GLUTEOS |
| E018 | Puente de glúteos con peso corporal | GLUTEOS |
| E019 | Sentadilla búlgara con mancuernas | GLUTEOS |
| E020 | Step-up con mancuernas | GLUTEOS |
| E021 | Zancada inversa con mancuernas | GLUTEOS |
| E022 | Hip thrust unilateral | GLUTEOS |
| E023 | Patada de glúteo en polea | GLUTEOS |
| E024 | Patada de glúteo en máquina | GLUTEOS |
| E025 | Abducción de cadera en máquina | GLUTEOS |
| E026 | Abducción de cadera en polea | GLUTEOS |
| E027 | Abducción de cadera con banda elástica | GLUTEOS |
| E028 | Sentadilla sumo con mancuerna | GLUTEOS |
| E029 | Puente de glúteos con barra | GLUTEOS |
| E030 | Sentadilla trasera con barra | CUADRICEPS |
| E031 | Sentadilla frontal con barra | CUADRICEPS |
| E032 | Sentadilla goblet con mancuerna | CUADRICEPS |
| E033 | Sentadilla con talones elevados y mancuerna | CUADRICEPS |
| E034 | Sentadilla hack en máquina | CUADRICEPS |
| E035 | Prensa inclinada de piernas | CUADRICEPS |
| E036 | Prensa horizontal de piernas | CUADRICEPS |
| E037 | Extensión de piernas en máquina | CUADRICEPS |
| E038 | Extensión unilateral de piernas en máquina | CUADRICEPS |
| E039 | Sissy squat asistida | CUADRICEPS |
| E040 | Reverse Nordic curl | CUADRICEPS |
| E041 | Zancada hacia adelante con mancuernas | CUADRICEPS |
| E042 | Sentadilla española con banda elástica | CUADRICEPS |
| E043 | Step-down desde plataforma | CUADRICEPS |
| E044 | Press de banca con barra | PECHO |
| E045 | Press inclinado con barra | PECHO |
| E046 | Press declinado con barra | PECHO |
| E047 | Press de banca con mancuernas | PECHO |
| E048 | Press inclinado con mancuernas | PECHO |
| E049 | Press de pecho en máquina | PECHO |
| E050 | Press inclinado de pecho en máquina | PECHO |
| E051 | Aperturas en máquina pec deck | PECHO |
| E052 | Aperturas en polea de pie | PECHO |
| E053 | Aperturas en polea de abajo hacia arriba | PECHO |
| E054 | Flexiones de brazos | PECHO |
| E055 | Flexiones con pies elevados | PECHO |
| E056 | Fondos en paralelas con énfasis en pecho | PECHO |
| E057 | Press militar con barra | HOMBROS |
| E058 | Press de hombros con mancuernas | HOMBROS |
| E059 | Press de hombros en máquina | HOMBROS |
| E060 | Press Arnold con mancuernas | HOMBROS |
| E061 | Elevaciones laterales con mancuernas | HOMBROS |
| E062 | Elevación lateral unilateral en polea | HOMBROS |
| E063 | Elevaciones laterales en máquina | HOMBROS |
| E064 | Aperturas inversas en máquina | HOMBROS |
| E065 | Elevaciones posteriores con mancuernas inclinado | HOMBROS |
| E066 | Apertura posterior unilateral en polea | HOMBROS |
| E067 | Curl de bíceps con barra | BICEPS |
| E068 | Curl de bíceps con mancuernas | BICEPS |
| E069 | Curl martillo con mancuernas | BICEPS |
| E070 | Curl alterno con mancuernas | BICEPS |
| E071 | Curl predicador con barra EZ | BICEPS |
| E072 | Curl predicador en máquina | BICEPS |
| E073 | Curl de bíceps en polea baja | BICEPS |
| E074 | Curl unilateral en polea | BICEPS |
| E075 | Extensión de tríceps en polea con cuerda | TRICEPS |
| E076 | Extensión de tríceps en polea con barra | TRICEPS |
| E077 | Extensión unilateral de tríceps en polea | TRICEPS |
| E078 | Extensión de tríceps por encima de la cabeza con cuerda | TRICEPS |
| E079 | Extensión de tríceps por encima de la cabeza con mancuerna | TRICEPS |
| E080 | Press francés con barra EZ | TRICEPS |
| E081 | Fondos en banco | TRICEPS |
| E082 | Fondos en paralelas con énfasis en tríceps | TRICEPS |
| E083 | Peso muerto rumano con barra | ISQUIOTIBIALES |
| E084 | Peso muerto rumano con mancuernas | ISQUIOTIBIALES |
| E085 | Peso muerto rumano unilateral con mancuerna | ISQUIOTIBIALES |
| E086 | Curl femoral sentado en máquina | ISQUIOTIBIALES |
| E087 | Curl femoral acostado en máquina | ISQUIOTIBIALES |
| E088 | Curl femoral unilateral en máquina | ISQUIOTIBIALES |
| E089 | Nordic curl | ISQUIOTIBIALES |
| E090 | Buenos días con barra | ISQUIOTIBIALES |
| E091 | Elevación de talones de pie en máquina | PANTORRILLAS |
| E092 | Elevación de talones sentado en máquina | PANTORRILLAS |
| E093 | Elevación de talones de pie con mancuernas | PANTORRILLAS |
| E094 | Elevación unilateral de talón con peso corporal | PANTORRILLAS |
| E095 | Elevación de talones en prensa | PANTORRILLAS |
| E096 | Crunch abdominal | ABDOMINALES |
| E097 | Crunch en máquina | ABDOMINALES |
| E098 | Elevación de piernas en banco | ABDOMINALES |
| E099 | Plancha frontal | ABDOMINALES |
| E100 | Plancha lateral | ABDOMINALES |

## Investigación y normalización semántica de E061

E061: Elevaciones laterales con mancuernas. Adicionales demostrados: 49; distribución por usuario: {'U001': 8, 'U002': 10, 'U003': 2, 'U004': 6, 'U005': 5, 'U006': 5, 'U008': 6, 'U009': 4, 'U010': 3}.
Causa de las advertencias originales: el validador avisaba ante cualquier ejercicio ausente de la rutina con SUSTITUCION=NO, sin comprobar si era un ejercicio añadido que conservaba todo el plan. Las 49 filas originales contienen E061 al final, después de todos los ejercicios base, sin retirar ni desplazar ninguno.
Por esa estructura, E061 se interpreta como accesorio adicional de esas sesiones. No pertenece al plan base; añadirlo a la rutina cambiaría indebidamente la planificación de otras sesiones. No existe reemplazo que justifique SUSTITUCION=SI.
No se encontró el generador del paquete en el repositorio. La estructura demuestra la adición; no permite afirmar el motivo ni la intención original del autor al generarlo.
Corrección aplicada: reconocer adicionales mediante una regla general, sin excepción por ID E061, y conservar las advertencias si falta un ejercicio base o cambia su posición. Ningún Excel fue modificado.
Semántica existente, revisada solo en código: en `fittrack-backend/src/main/resources/db/migration/V3__entrenamientos_e_historial.sql`, `chk_sesion_ejercicios_sustitucion` admite los tres casos siguientes:
- Planificado: id_ejercicio_planificado = id_ejercicio_realizado; es_sustitucion=false; vínculo a rutina de origen.
- Sustituido: id_ejercicio_planificado no nulo y distinto del realizado; es_sustitucion=true.
- Adicional: id_ejercicio_planificado=NULL; id_ejercicio_realizado=ejercicio ejecutado; es_sustitucion=false; sin vínculo a un ejercicio de rutina de origen ni nombre planificado inventado.
El Excel ya representa este último caso mediante una ejecución fuera del plan y SUSTITUCION=NO. El futuro importador deberá conservar esa semántica. No se ha creado ni ejecutado un importador.
`EntrenamientoRepository.start` copia el plan en la sesión; `substitute` cambia el realizado. El método `extra` añade SERIES a un ejercicio existente; no es un alta de ejercicio adicional. La representación de adicionales está admitida por el esquema, sin afirmar que exista un flujo API para añadirlos.

### Sesiones y rutinas base de los adicionales E061

| Usuario | Sesión | Fecha | Rutina | Ejecución | Orden E061 | Base conservada (orden: ID) |
|---|---|---|---|---|---|---|
| U001 | S00002 | 2026-06-16 | Upper A | SE000010 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U001 | S00005 | 2026-06-22 | Lower A | SE000025 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U001 | S00008 | 2026-06-27 | Upper B | SE000039 | 5 | 1: E047, 2: E010, 3: E059, 4: E073 |
| U001 | S00049 | 2026-09-07 | Lower A | SE000225 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U001 | S00054 | 2026-09-15 | Upper A | SE000248 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U001 | S00060 | 2026-09-26 | Upper B | SE000276 | 5 | 1: E047, 2: E010, 3: E059, 4: E073 |
| U001 | S00068 | 2026-10-10 | Upper B | SE000313 | 5 | 1: E047, 2: E010, 3: E059, 4: E073 |
| U001 | S00078 | 2026-10-27 | Upper A | SE000359 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U002 | S00094 | 2026-07-06 | Upper A | SE000430 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U002 | S00106 | 2026-08-03 | Upper A | SE000483 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U002 | S00107 | 2026-08-05 | Lower A | SE000489 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U002 | S00110 | 2026-08-12 | Lower A | SE000503 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U002 | S00114 | 2026-08-21 | Upper B | SE000521 | 5 | 1: E047, 2: E010, 3: E059, 4: E073 |
| U002 | S00132 | 2026-10-02 | Upper B | SE000600 | 5 | 1: E047, 2: E010, 3: E059, 4: E073 |
| U002 | S00136 | 2026-10-12 | Upper A | SE000618 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U002 | S00139 | 2026-10-19 | Upper A | SE000632 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U002 | S00140 | 2026-10-21 | Lower A | SE000638 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U002 | S00143 | 2026-10-28 | Lower A | SE000652 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U003 | S00149 | 2026-07-15 | Lower A | SE000675 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U003 | S00190 | 2026-10-19 | Upper A | SE000853 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U004 | S00204 | 2026-07-20 | Pull | SE000914 | 5 | 1: E009, 2: E005, 3: E064, 4: E068 |
| U004 | S00214 | 2026-08-06 | Legs | SE000958 | 6 | 1: E035, 2: E016, 3: E083, 4: E037, 5: E091 |
| U004 | S00224 | 2026-08-24 | Legs | SE001002 | 6 | 1: E035, 2: E016, 3: E083, 4: E037, 5: E091 |
| U004 | S00237 | 2026-09-14 | Upper A | SE001058 | 5 | 1: E044, 2: E009, 3: E058, 4: E005 |
| U004 | S00252 | 2026-10-16 | Push | SE001123 | 5 | 1: E044, 2: E048, 3: E058, 4: E075 |
| U004 | S00253 | 2026-10-17 | Pull | SE001128 | 5 | 1: E009, 2: E005, 3: E064, 4: E068 |
| U005 | S00278 | 2026-09-11 | Full C | SE001232 | 5 | 1: E083, 2: E058, 3: E010, 4: E041 |
| U005 | S00282 | 2026-09-21 | Full A | SE001249 | 5 | 1: E032, 2: E049, 3: E009, 4: E084 |
| U005 | S00289 | 2026-10-07 | Full B | SE001278 | 5 | 1: E035, 2: E005, 3: E047, 4: E017 |
| U005 | S00290 | 2026-10-09 | Full C | SE001283 | 5 | 1: E083, 2: E058, 3: E010, 4: E041 |
| U005 | S00296 | 2026-10-23 | Full C | SE001308 | 5 | 1: E083, 2: E058, 3: E010, 4: E041 |
| U006 | S00317 | 2026-09-03 | Upper B | SE001400 | 5 | 1: E047, 2: E010, 3: E059, 4: E073 |
| U006 | S00328 | 2026-09-22 | Legs | SE001451 | 6 | 1: E035, 2: E016, 3: E083, 4: E037, 5: E091 |
| U006 | S00331 | 2026-09-28 | Pull | SE001465 | 5 | 1: E009, 2: E005, 3: E064, 4: E068 |
| U006 | S00334 | 2026-10-03 | Lower A | SE001480 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U006 | S00338 | 2026-10-10 | Lower A | SE001499 | 6 | 1: E030, 2: E016, 3: E086, 4: E037, 5: E091 |
| U008 | S00396 | 2026-09-11 | Full C | SE001748 | 5 | 1: E083, 2: E058, 3: E010, 4: E041 |
| U008 | S00397 | 2026-09-14 | Full A | SE001753 | 5 | 1: E032, 2: E049, 3: E009, 4: E084 |
| U008 | S00399 | 2026-09-18 | Full C | SE001762 | 5 | 1: E083, 2: E058, 3: E010, 4: E041 |
| U008 | S00401 | 2026-09-23 | Full B | SE001771 | 5 | 1: E035, 2: E005, 3: E047, 4: E017 |
| U008 | S00410 | 2026-10-14 | Full B | SE001808 | 5 | 1: E035, 2: E005, 3: E047, 4: E017 |
| U008 | S00417 | 2026-10-30 | Full C | SE001837 | 5 | 1: E083, 2: E058, 3: E010, 4: E041 |
| U009 | S00429 | 2026-09-21 | Push | SE001890 | 5 | 1: E044, 2: E048, 3: E058, 4: E075 |
| U009 | S00432 | 2026-09-26 | Lower B | SE001905 | 6 | 1: E034, 2: E019, 3: E087, 4: E025, 5: E095 |
| U009 | S00450 | 2026-10-27 | Pull | SE001982 | 5 | 1: E009, 2: E005, 3: E064, 4: E068 |
| U009 | S00453 | 2026-11-02 | Push | SE001997 | 5 | 1: E044, 2: E048, 3: E058, 4: E075 |
| U010 | S00463 | 2026-09-21 | Full A | SE002040 | 5 | 1: E032, 2: E049, 3: E009, 4: E084 |
| U010 | S00464 | 2026-09-23 | Full B | SE002045 | 5 | 1: E035, 2: E005, 3: E047, 4: E017 |
| U010 | S00475 | 2026-10-19 | Full A | SE002090 | 5 | 1: E032, 2: E049, 3: E009, 4: E084 |

### Mateo: semana del 2026-10-26

Se conserva la irregularidad realista indicada por el usuario: S00142 (26/10) y S00143 (28/10) completadas; S00144 (30/10) cancelada, duración 0 y sin ejecuciones. Por eso hay dos completadas, sin sesión faltante que inventar. La mayoría de semanas conserva el patrón 3–5; el caso queda como ADVERTENCIA INFORMATIVA para futuros análisis de adherencia. No se alteran fechas, estados, series ni PATRONES_ESPERADOS.

## Archivos y estructura

- `dataset_fittrack_v1_final.xlsx` / **CATALOGOS**: 25 filas no vacías tras encabezado; columnas: OBJETIVO, NIVEL_EXPERIENCIA, TIEMPO_MIN, GRUPO_MUSCULAR, TIPO_EJERCICIO, DIFICULTAD, EQUIPAMIENTO, ROL_MUSCULAR, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD.
- `dataset_fittrack_v1_final.xlsx` / **EJERCICIOS**: 100 filas no vacías tras encabezado; columnas: ID_EJERCICIO, NOMBRE_EJERCICIO, TIPO_EJERCICIO, DIFICULTAD, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD, OBSERVACIONES.
- `dataset_fittrack_v1_final.xlsx` / **EJERCICIO_MUSCULOS**: 176 filas no vacías tras encabezado; columnas: ID_EJERCICIO, GRUPO_MUSCULAR, ROL.
- `dataset_fittrack_v1_final.xlsx` / **EJERCICIO_EQUIPAMIENTO**: 123 filas no vacías tras encabezado; columnas: ID_EJERCICIO, EQUIPAMIENTO.
- `dataset_fittrack_v1_final.xlsx` / **DATASET_ML**: 50 filas no vacías tras encabezado; columnas: ID_REGISTRO, OBJETIVO, NIVEL_EXPERIENCIA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_MUSCULAR, TIPO_EJERCICIO, DIFICULTAD_EJERCICIO, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD, PUNTAJE_ETIQUETADO, PRIORIDAD_SUGERIDA, PRIORIDAD_FINAL, RECOMENDADO, CRITERIO_ETIQUETADO, FUENTE_CRITERIO.
- `dataset_fittrack_v1_final.xlsx` / **REGLAS_ETIQUETADO**: 45 filas no vacías tras encabezado; columnas: ID_REGLA, TIPO_REGLA, CRITERIO, CONDICION, ACCION, JUSTIFICACION, FUENTE.
- `dataset_fittrack_v1_final.xlsx` / **DATASET_ML_COMPLETO**: 900 filas no vacías tras encabezado; columnas: ID_REGISTRO, OBJETIVO, NIVEL_EXPERIENCIA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_MUSCULAR, TIPO_EJERCICIO, DIFICULTAD_EJERCICIO, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD, PUNTAJE_ETIQUETADO, PRIORIDAD_SUGERIDA, PRIORIDAD_FINAL, RECOMENDADO, REQUIERE_REVISION, CRITERIO_ETIQUETADO, FUENTE_CRITERIO, OBSERVACION_REVISION, CLAVE_REVISION, CLASE_FINAL, CANTIDAD, PORCENTAJE.
- `dataset_fittrack_v1_final.xlsx` / **REVISION_CASOS**: 81 filas no vacías tras encabezado; columnas: 	CLAVE_REVISION, CANTIDAD_CASOS, DECISION_FINAL_GRUPO, JUSTIFICACION_REVISION, PRIORIDAD_SUGERIDA_GRUPO, TOTAL_PATRONES, CAMBIO, TOTAL_CASOS_CAMBIADOS, ERRORES_DECISION_FINAL, ERRORES_PRIORIDAD_SUGERIDA.
- `dataset_fittrack_v1_final.xlsx` / **DATASET_ENTRENAMIENTO**: 900 filas no vacías tras encabezado; columnas: OBJETIVO, NIVEL_EXPERIENCIA, GRUPO_MUSCULAR, TIPO_EJERCICIO, DIFICULTAD_EJERCICIO, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD, PRIORIDAD_FINAL.
- `00_RESUMEN_DATASET.xlsx` / **RESUMEN**: 17 filas no vacías tras encabezado; columnas: FITTRACK · Dataset 2 — paquete de historial sintético.
- `00_RESUMEN_DATASET.xlsx` / **PATRONES_ESPERADOS**: 12 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `00_RESUMEN_DATASET.xlsx` / **CATALOGO_REFERENCIA**: 100 filas no vacías tras encabezado; columnas: ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, TIPO_EJERCICIO, DIFICULTAD, PATRON_MOVIMIENTO, MODALIDAD, LATERALIDAD, DEMANDA_ESTABILIDAD.
- `00_RESUMEN_DATASET.xlsx` / **CONVENCIONES**: 10 filas no vacías tras encabezado; columnas: Convenciones.
- `U001_camila_vargas.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U001_camila_vargas.xlsx` / **MEDICIONES**: 7 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U001_camila_vargas.xlsx` / **RUTINAS**: 4 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U001_camila_vargas.xlsx` / **RUTINA_EJERCICIOS**: 18 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U001_camila_vargas.xlsx` / **SESIONES**: 84 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U001_camila_vargas.xlsx` / **EJECUCIONES**: 386 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U001_camila_vargas.xlsx` / **PATRONES_ESPERADOS**: 2 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U002_mateo_salazar.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U002_mateo_salazar.xlsx` / **MEDICIONES**: 7 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U002_mateo_salazar.xlsx` / **RUTINAS**: 3 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U002_mateo_salazar.xlsx` / **RUTINA_EJERCICIOS**: 13 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U002_mateo_salazar.xlsx` / **SESIONES**: 63 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U002_mateo_salazar.xlsx` / **EJECUCIONES**: 279 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U002_mateo_salazar.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U003_valentina_rojas.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U003_valentina_rojas.xlsx` / **MEDICIONES**: 6 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U003_valentina_rojas.xlsx` / **RUTINAS**: 3 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U003_valentina_rojas.xlsx` / **RUTINA_EJERCICIOS**: 13 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U003_valentina_rojas.xlsx` / **SESIONES**: 51 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U003_valentina_rojas.xlsx` / **EJECUCIONES**: 223 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U003_valentina_rojas.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U004_diego_mendoza.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U004_diego_mendoza.xlsx` / **MEDICIONES**: 6 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U004_diego_mendoza.xlsx` / **RUTINAS**: 4 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U004_diego_mendoza.xlsx` / **RUTINA_EJERCICIOS**: 17 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U004_diego_mendoza.xlsx` / **SESIONES**: 65 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U004_diego_mendoza.xlsx` / **EJECUCIONES**: 283 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U004_diego_mendoza.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U005_sofía_fernández.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U005_sofía_fernández.xlsx` / **MEDICIONES**: 5 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U005_sofía_fernández.xlsx` / **RUTINAS**: 3 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U005_sofía_fernández.xlsx` / **RUTINA_EJERCICIOS**: 12 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U005_sofía_fernández.xlsx` / **SESIONES**: 39 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U005_sofía_fernández.xlsx` / **EJECUCIONES**: 161 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U005_sofía_fernández.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U006_nicolás_romero.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U006_nicolás_romero.xlsx` / **MEDICIONES**: 5 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U006_nicolás_romero.xlsx` / **RUTINAS**: 4 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U006_nicolás_romero.xlsx` / **RUTINA_EJERCICIOS**: 18 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U006_nicolás_romero.xlsx` / **SESIONES**: 52 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U006_nicolás_romero.xlsx` / **EJECUCIONES**: 234 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U006_nicolás_romero.xlsx` / **PATRONES_ESPERADOS**: 2 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U007_lucía_herrera.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U007_lucía_herrera.xlsx` / **MEDICIONES**: 5 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U007_lucía_herrera.xlsx` / **RUTINAS**: 3 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U007_lucía_herrera.xlsx` / **RUTINA_EJERCICIOS**: 13 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U007_lucía_herrera.xlsx` / **SESIONES**: 39 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U007_lucía_herrera.xlsx` / **EJECUCIONES**: 169 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U007_lucía_herrera.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U008_andrés_castillo.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U008_andrés_castillo.xlsx` / **MEDICIONES**: 4 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U008_andrés_castillo.xlsx` / **RUTINAS**: 3 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U008_andrés_castillo.xlsx` / **RUTINA_EJERCICIOS**: 12 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U008_andrés_castillo.xlsx` / **SESIONES**: 27 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U008_andrés_castillo.xlsx` / **EJECUCIONES**: 114 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U008_andrés_castillo.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U009_mariana_lópez.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U009_mariana_lópez.xlsx` / **MEDICIONES**: 4 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U009_mariana_lópez.xlsx` / **RUTINAS**: 4 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U009_mariana_lópez.xlsx` / **RUTINA_EJERCICIOS**: 18 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U009_mariana_lópez.xlsx` / **SESIONES**: 36 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U009_mariana_lópez.xlsx` / **EJECUCIONES**: 162 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U009_mariana_lópez.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.
- `U010_gabriel_torres.xlsx` / **PERFIL**: 16 filas no vacías tras encabezado; columnas: Campo, Valor.
- `U010_gabriel_torres.xlsx` / **MEDICIONES**: 4 filas no vacías tras encabezado; columnas: ID_MEDICION, ID_USUARIO, FECHA, PESO_KG.
- `U010_gabriel_torres.xlsx` / **RUTINAS**: 3 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_USUARIO, NOMBRE_RUTINA, ORDEN_EN_CICLO, ESTADO.
- `U010_gabriel_torres.xlsx` / **RUTINA_EJERCICIOS**: 12 filas no vacías tras encabezado; columnas: ID_RUTINA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SERIES_PLAN, REPS_MIN, REPS_MAX, DESCANSO_SEG.
- `U010_gabriel_torres.xlsx` / **SESIONES**: 27 filas no vacías tras encabezado; columnas: ID_SESION, ID_USUARIO, FECHA, RUTINA, ESTADO, DURACION_MIN, NOTA.
- `U010_gabriel_torres.xlsx` / **EJECUCIONES**: 111 filas no vacías tras encabezado; columnas: ID_SESION_EJERCICIO, ID_SESION, ID_USUARIO, FECHA, ID_EJERCICIO, NOMBRE_EJERCICIO, GRUPO_PRINCIPAL, ORDEN, SUSTITUCION, S1_CARGA_KG, S1_REPS, S2_CARGA_KG, S2_REPS, S3_CARGA_KG, S3_REPS, S4_CARGA_KG, S4_REPS, DROPSET, VOLUMEN_TOTAL_EJERCICIO_KG.
- `U010_gabriel_torres.xlsx` / **PATRONES_ESPERADOS**: 1 filas no vacías tras encabezado; columnas: ID_USUARIO, AMBITO, METRICA, RESULTADO_ESPERADO, JUSTIFICACION.

## Errores

- Ninguno.

## Advertencias

- ADVERTENCIA INFORMATIVA: U002: semanas fuera de 3–5 completadas: {'2026-10-26': 2}; se conservan para analizar adherencia, sin inventar sesiones

## Integridad de originales

SHA-256 antes y después: idénticos para cada archivo listado.

- `dataset_fittrack_v1_final.xlsx`: `06ec4ed8858f399387db2395f5106f852524cb07e6c6ae3f2f8575a15e7297fd`
- `00_RESUMEN_DATASET.xlsx`: `7f0a00e26dceff01930e4d0b7e09d7828c969f1619bb30d238b2a6b04f48461b`
- `U001_camila_vargas.xlsx`: `7bef24b3fa1ad148e65a994f033b73c8871abe6f0ff65daed2d9eea33d2520fa`
- `U002_mateo_salazar.xlsx`: `d33b05779886a0473953621bb4fd3f4d7fc1375d1d1e378b9c33caccabe62aac`
- `U003_valentina_rojas.xlsx`: `0bc496e6f13d80cb8367ccae66f7c178bc5e54c814c47e4086fd8d5c8046053f`
- `U004_diego_mendoza.xlsx`: `51d9b4e309174417c3a234ca7854d37f9af5e4758ce3974dfb4e58a2b5467bfd`
- `U005_sofía_fernández.xlsx`: `2f0d434c17bfe16f6ee321eccd6fe8c0a9e1853f626bc53c55a25461eb4b3f25`
- `U006_nicolás_romero.xlsx`: `7add2ff8a7167964e5786f6aeb37a01ddece1f76813d27df54b350e594189e80`
- `U007_lucía_herrera.xlsx`: `b0797602b93debdcc406e95b13dc9d2a9f97df7ca31c6a972103aaca0c3afa6a`
- `U008_andrés_castillo.xlsx`: `d34e1887e94664f402f5354f6355d70fd0b6e04d833b2e2c7ec3ac81c06dd382`
- `U009_mariana_lópez.xlsx`: `8729d79574c9ad43b316ebbe0944dd89df90a2b64cc80756c66a804da816224f`
- `U010_gabriel_torres.xlsx`: `6109fc4199ccf70e5e0544c0f20f420c5555ed3416a850fbd6880215ea9a27ad`

## Conclusión

VALIDACIÓN DATASET 2: APROBADA.
Las advertencias no alteran el código de salida. Los errores impiden aprobar. No se importaron datos ni se entrenaron modelos.

Repetir desde fittrack-ml: `python 21_validar_dataset_historial.py`. Dependencia existente: openpyxl==3.1.5; resto: biblioteca estándar.
