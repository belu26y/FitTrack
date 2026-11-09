-- =========================================================
-- BLOQUE 3: RUTINAS Y PLANIFICACIÓN SEMANAL
-- =========================================================


-- =========================================================
-- 13. RUTINAS
--
-- Una rutina representa una plantilla reutilizable de
-- entrenamiento.
--
-- Ejemplos:
-- "Espalda y Bíceps 1"
-- "Cuádriceps y Pantorrillas"
-- "Glúteos A"
--
-- Puede ser creada manualmente por el usuario o generada
-- mediante inteligencia artificial y posteriormente guardada.
-- =========================================================

CREATE TABLE rutinas (
    id_rutina BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,

    nombre VARCHAR(150) NOT NULL,
    descripcion VARCHAR(300),

    tipo_rutina VARCHAR(20) NOT NULL DEFAULT 'MANUAL',

    objetivo_resumen VARCHAR(150),

    es_orientativa BOOLEAN NOT NULL DEFAULT FALSE,
    advertencia_orientativa TEXT,

    activa BOOLEAN NOT NULL DEFAULT TRUE,

    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_rutinas_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT chk_rutinas_tipo
        CHECK (
            tipo_rutina IN (
                'MANUAL',
                'IA'
            )
        ),

    CONSTRAINT chk_rutinas_nombre
        CHECK (
            LENGTH(TRIM(nombre)) > 0
        ),

    CONSTRAINT chk_rutinas_ia_orientativa
        CHECK (
            tipo_rutina <> 'IA'
            OR es_orientativa = TRUE
        )
);


CREATE UNIQUE INDEX uq_rutinas_usuario_nombre_activa
    ON rutinas (
        id_usuario,
        LOWER(nombre)
    )
    WHERE activa = TRUE;


-- =========================================================
-- 14. GRUPOS MUSCULARES DE LA RUTINA
--
-- Una rutina puede trabajar uno o varios grupos musculares.
--
-- Ejemplo:
-- Rutina "Espalda + Bíceps"
--
-- Espalda -> PRINCIPAL
-- Bíceps  -> SECUNDARIO
-- =========================================================

CREATE TABLE rutinas_grupos_musculares (
    id_rutina_grupo BIGSERIAL PRIMARY KEY,
    id_rutina BIGINT NOT NULL,
    id_grupo_muscular BIGINT NOT NULL,

    rol_grupo VARCHAR(20) NOT NULL DEFAULT 'PRINCIPAL',

    CONSTRAINT fk_rutinas_grupos_rutina
        FOREIGN KEY (id_rutina)
        REFERENCES rutinas(id_rutina)
        ON DELETE CASCADE,

    CONSTRAINT fk_rutinas_grupos_grupo
        FOREIGN KEY (id_grupo_muscular)
        REFERENCES grupos_musculares(id_grupo_muscular)
        ON DELETE RESTRICT,

    CONSTRAINT uq_rutinas_grupos
        UNIQUE (
            id_rutina,
            id_grupo_muscular
        ),

    CONSTRAINT chk_rutinas_grupos_rol
        CHECK (
            rol_grupo IN (
                'PRINCIPAL',
                'SECUNDARIO',
                'COMPLEMENTARIO'
            )
        )
);


-- =========================================================
-- 15. EJERCICIOS DE LA RUTINA
--
-- Contiene los ejercicios que forman parte de la plantilla.
--
-- Estos datos NO representan todavía lo que el usuario
-- realizó realmente en una sesión.
--
-- Ejemplo:
--
-- Rutina: Espalda + Bíceps
--
-- 1. Jalón abierto
-- 2. Jalón cerrado
-- 3. Remo
-- 4. Curl inclinado
-- =========================================================

CREATE TABLE rutina_ejercicios (
    id_rutina_ejercicio BIGSERIAL PRIMARY KEY,
    id_rutina BIGINT NOT NULL,
    id_ejercicio BIGINT NOT NULL,

    orden_ejercicio SMALLINT NOT NULL,

    series_programadas SMALLINT NOT NULL,

    repeticiones_min SMALLINT,
    repeticiones_max SMALLINT,

    unidad_carga_preferida VARCHAR(2),

    descanso_segundos SMALLINT,

    observaciones TEXT,

    CONSTRAINT fk_rutina_ejercicios_rutina
        FOREIGN KEY (id_rutina)
        REFERENCES rutinas(id_rutina)
        ON DELETE CASCADE,

    CONSTRAINT fk_rutina_ejercicios_ejercicio
        FOREIGN KEY (id_ejercicio)
        REFERENCES ejercicios(id_ejercicio)
        ON DELETE RESTRICT,

    CONSTRAINT uq_rutina_ejercicios_orden
        UNIQUE (
            id_rutina,
            orden_ejercicio
        ),

    CONSTRAINT chk_rutina_ejercicios_orden
        CHECK (
            orden_ejercicio > 0
        ),

    CONSTRAINT chk_rutina_ejercicios_series
        CHECK (
            series_programadas > 0
        ),

    CONSTRAINT chk_rutina_ejercicios_reps_min
        CHECK (
            repeticiones_min IS NULL
            OR repeticiones_min > 0
        ),

    CONSTRAINT chk_rutina_ejercicios_reps_max
        CHECK (
            repeticiones_max IS NULL
            OR repeticiones_max > 0
        ),

    CONSTRAINT chk_rutina_ejercicios_rango
        CHECK (
            repeticiones_min IS NULL
            OR repeticiones_max IS NULL
            OR repeticiones_min <= repeticiones_max
        ),

    CONSTRAINT chk_rutina_ejercicios_unidad
        CHECK (
            unidad_carga_preferida IS NULL
            OR unidad_carga_preferida IN (
                'KG',
                'LB'
            )
        ),

    CONSTRAINT chk_rutina_ejercicios_descanso
        CHECK (
            descanso_segundos IS NULL
            OR descanso_segundos >= 0
        )
);


-- =========================================================
-- 16. PLANES DE ENTRENAMIENTO
--
-- Organiza las rutinas que el usuario utiliza actualmente
-- durante la semana.
--
-- El usuario puede mantener planes antiguos y crear uno
-- nuevo cuando decida cambiar su distribución.
-- =========================================================

CREATE TABLE planes_entrenamiento (
    id_plan BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,

    nombre VARCHAR(150) NOT NULL,

    origen VARCHAR(20) NOT NULL DEFAULT 'MANUAL',

    estado VARCHAR(20) NOT NULL DEFAULT 'ACTIVO',

    fecha_inicio DATE NOT NULL DEFAULT CURRENT_DATE,
    fecha_fin DATE,

    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_planes_entrenamiento_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT chk_planes_entrenamiento_origen
        CHECK (
            origen IN (
                'MANUAL',
                'IA'
            )
        ),

    CONSTRAINT chk_planes_entrenamiento_estado
        CHECK (
            estado IN (
                'ACTIVO',
                'ARCHIVADO'
            )
        ),

    CONSTRAINT chk_planes_entrenamiento_fechas
        CHECK (
            fecha_fin IS NULL
            OR fecha_fin >= fecha_inicio
        )
);


-- =========================================================
-- 17. DÍAS DEL PLAN DE ENTRENAMIENTO
--
-- Relaciona cada día de la semana con una rutina guardada.
--
-- Ejemplo:
--
-- Lunes     -> Espalda + Bíceps 1
-- Martes    -> Cuádriceps
-- Miércoles -> Pecho + Hombros + Tríceps
-- Sábado    -> Descanso
-- =========================================================

CREATE TABLE plan_dias (
    id_plan_dia BIGSERIAL PRIMARY KEY,
    id_plan BIGINT NOT NULL,

    dia_semana VARCHAR(15) NOT NULL,

    id_rutina BIGINT,

    es_descanso BOOLEAN NOT NULL DEFAULT FALSE,

    observaciones VARCHAR(300),

    CONSTRAINT fk_plan_dias_plan
        FOREIGN KEY (id_plan)
        REFERENCES planes_entrenamiento(id_plan)
        ON DELETE CASCADE,

    CONSTRAINT fk_plan_dias_rutina
        FOREIGN KEY (id_rutina)
        REFERENCES rutinas(id_rutina)
        ON DELETE RESTRICT,

    CONSTRAINT uq_plan_dias_semana
        UNIQUE (
            id_plan,
            dia_semana
        ),

    CONSTRAINT chk_plan_dias_semana
        CHECK (
            dia_semana IN (
                'LUNES',
                'MARTES',
                'MIERCOLES',
                'JUEVES',
                'VIERNES',
                'SABADO',
                'DOMINGO'
            )
        ),

    CONSTRAINT chk_plan_dias_configuracion
        CHECK (
            (
                es_descanso = TRUE
                AND id_rutina IS NULL
            )
            OR
            (
                es_descanso = FALSE
                AND id_rutina IS NOT NULL
            )
        )
);
