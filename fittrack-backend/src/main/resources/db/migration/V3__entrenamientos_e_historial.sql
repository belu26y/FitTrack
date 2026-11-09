-- =========================================================
-- BLOQUE 4: ENTRENAMIENTOS REALES E HISTORIAL
-- =========================================================


-- =========================================================
-- 18. SESIONES DE ENTRENAMIENTO
--
-- Representa cada entrenamiento realmente realizado.
--
-- Puede originarse:
-- 1. Desde una rutina guardada.
-- 2. Desde un día del plan semanal.
-- 3. Como entrenamiento libre sin rutina previa.
--
-- La sesión histórica es independiente de la plantilla:
-- cualquier cambio realizado durante el entrenamiento
-- NO modifica la rutina original.
-- =========================================================

CREATE TABLE sesiones_entrenamiento (
    id_sesion BIGSERIAL PRIMARY KEY,

    id_usuario BIGINT NOT NULL,

    id_rutina_origen BIGINT,
    id_plan_dia_origen BIGINT,

    fecha_entrenamiento DATE NOT NULL DEFAULT CURRENT_DATE,

    hora_inicio TIMESTAMPTZ,
    hora_fin TIMESTAMPTZ,
    duracion_segundos INTEGER,

    estado VARCHAR(30) NOT NULL DEFAULT 'EN_PROGRESO',

    nombre_rutina_snapshot VARCHAR(150),
    dia_plan_snapshot VARCHAR(15),

    notas TEXT,

    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_sesiones_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT fk_sesiones_rutina
        FOREIGN KEY (id_rutina_origen)
        REFERENCES rutinas(id_rutina)
        ON DELETE SET NULL,

    CONSTRAINT fk_sesiones_plan_dia
        FOREIGN KEY (id_plan_dia_origen)
        REFERENCES plan_dias(id_plan_dia)
        ON DELETE SET NULL,

    CONSTRAINT chk_sesiones_estado
        CHECK (
            estado IN (
                'EN_PROGRESO',
                'PENDIENTE_COMPLETAR',
                'COMPLETADO',
                'CANCELADO'
            )
        ),

    CONSTRAINT chk_sesiones_duracion
        CHECK (
            duracion_segundos IS NULL
            OR duracion_segundos >= 0
        ),

    CONSTRAINT chk_sesiones_horas
        CHECK (
            hora_inicio IS NULL
            OR hora_fin IS NULL
            OR hora_fin >= hora_inicio
        )
);


-- =========================================================
-- 19. EJERCICIOS REALIZADOS EN LA SESIÓN
--
-- Permite almacenar el ejercicio planificado y el ejercicio
-- realmente realizado.
--
-- Ejemplo:
--
-- Rutina guardada:
-- Jalón al pecho con agarre abierto
--
-- Ese día:
-- Remo en polea
--
-- La sustitución queda registrada solamente en el historial.
-- =========================================================

CREATE TABLE sesion_ejercicios (
    id_sesion_ejercicio BIGSERIAL PRIMARY KEY,

    id_sesion BIGINT NOT NULL,

    id_rutina_ejercicio_origen BIGINT,

    id_ejercicio_planificado BIGINT,
    id_ejercicio_realizado BIGINT NOT NULL,

    orden_ejercicio SMALLINT NOT NULL,

    es_sustitucion BOOLEAN NOT NULL DEFAULT FALSE,

    nombre_planificado_snapshot VARCHAR(150),
    nombre_realizado_snapshot VARCHAR(150),

    notas TEXT,

    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_sesion_ejercicios_sesion
        FOREIGN KEY (id_sesion)
        REFERENCES sesiones_entrenamiento(id_sesion)
        ON DELETE CASCADE,

    CONSTRAINT fk_sesion_ejercicios_rutina_ejercicio
        FOREIGN KEY (id_rutina_ejercicio_origen)
        REFERENCES rutina_ejercicios(id_rutina_ejercicio)
        ON DELETE SET NULL,

    CONSTRAINT fk_sesion_ejercicios_planificado
        FOREIGN KEY (id_ejercicio_planificado)
        REFERENCES ejercicios(id_ejercicio)
        ON DELETE RESTRICT,

    CONSTRAINT fk_sesion_ejercicios_realizado
        FOREIGN KEY (id_ejercicio_realizado)
        REFERENCES ejercicios(id_ejercicio)
        ON DELETE RESTRICT,

    CONSTRAINT uq_sesion_ejercicios_orden
        UNIQUE (
            id_sesion,
            orden_ejercicio
        ),

    CONSTRAINT chk_sesion_ejercicios_orden
        CHECK (
            orden_ejercicio > 0
        ),

    CONSTRAINT chk_sesion_ejercicios_sustitucion
        CHECK (
            (
                id_ejercicio_planificado IS NULL
                AND es_sustitucion = FALSE
            )
            OR
            (
                id_ejercicio_planificado IS NOT NULL
                AND es_sustitucion = FALSE
                AND id_ejercicio_planificado = id_ejercicio_realizado
            )
            OR
            (
                id_ejercicio_planificado IS NOT NULL
                AND es_sustitucion = TRUE
                AND id_ejercicio_planificado <> id_ejercicio_realizado
            )
        )
);


-- =========================================================
-- 20. SERIES DE ENTRENAMIENTO
--
-- Registra cada serie realmente ejecutada.
--
-- Ejemplo:
--
-- Serie 1 -> 15 reps -> 60 KG
-- Serie 2 -> 12 reps -> 55 KG
-- Serie 3 -> 10 reps -> 50 KG
--
-- La carga puede ser NULL para ejercicios donde no exista
-- una carga externa registrada.
--
-- Ejemplos:
-- abdominales
-- flexiones
-- dominadas con peso corporal
-- determinados ejercicios isométricos
-- =========================================================

CREATE TABLE series_entrenamiento (
    id_serie BIGSERIAL PRIMARY KEY,

    id_sesion_ejercicio BIGINT NOT NULL,

    numero_serie SMALLINT NOT NULL,

    repeticiones SMALLINT,

    carga NUMERIC(8,2),

    unidad_carga VARCHAR(2),

    carga_kg_normalizada NUMERIC(8,2),

    duracion_segundos INTEGER,

    notas VARCHAR(300),

    fecha_registro TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_series_sesion_ejercicio
        FOREIGN KEY (id_sesion_ejercicio)
        REFERENCES sesion_ejercicios(id_sesion_ejercicio)
        ON DELETE CASCADE,

    CONSTRAINT uq_series_numero
        UNIQUE (
            id_sesion_ejercicio,
            numero_serie
        ),

    CONSTRAINT chk_series_numero
        CHECK (
            numero_serie > 0
        ),

    CONSTRAINT chk_series_repeticiones
        CHECK (
            repeticiones IS NULL
            OR repeticiones > 0
        ),

    CONSTRAINT chk_series_carga
        CHECK (
            carga IS NULL
            OR carga >= 0
        ),

    CONSTRAINT chk_series_unidad
        CHECK (
            unidad_carga IS NULL
            OR unidad_carga IN (
                'KG',
                'LB'
            )
        ),

    CONSTRAINT chk_series_carga_unidad
        CHECK (
            (
                carga IS NULL
                AND unidad_carga IS NULL
            )
            OR
            (
                carga IS NOT NULL
                AND unidad_carga IS NOT NULL
            )
        ),

    CONSTRAINT chk_series_carga_normalizada
        CHECK (
            carga_kg_normalizada IS NULL
            OR carga_kg_normalizada >= 0
        ),

    CONSTRAINT chk_series_duracion
        CHECK (
            duracion_segundos IS NULL
            OR duracion_segundos > 0
        ),

    CONSTRAINT chk_series_contenido
        CHECK (
            repeticiones IS NOT NULL
            OR carga IS NOT NULL
            OR duracion_segundos IS NOT NULL
        )
);


-- =========================================================
-- ÍNDICES PARA HISTORIAL Y CONSULTAS
-- =========================================================

CREATE INDEX idx_sesiones_usuario_fecha
    ON sesiones_entrenamiento (
        id_usuario,
        fecha_entrenamiento DESC
    );


CREATE INDEX idx_sesiones_rutina
    ON sesiones_entrenamiento (
        id_rutina_origen
    );


CREATE INDEX idx_sesion_ejercicios_realizado
    ON sesion_ejercicios (
        id_ejercicio_realizado
    );


-- Permite recuperar sustituciones utilizadas anteriormente.
CREATE INDEX idx_sesion_ejercicios_sustituciones
    ON sesion_ejercicios (
        id_ejercicio_planificado,
        id_ejercicio_realizado
    )
    WHERE es_sustitucion = TRUE;


CREATE INDEX idx_series_sesion_ejercicio
    ON series_entrenamiento (
        id_sesion_ejercicio,
        numero_serie
    );
