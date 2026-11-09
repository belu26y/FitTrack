-- =========================================================
-- BLOQUE 5: ANÁLISIS DE PROGRESO, RETROALIMENTACIÓN
-- Y NOTIFICACIONES
-- =========================================================


-- =========================================================
-- 20. ANÁLISIS DE PROGRESO
--
-- Guarda los resultados obtenidos a partir del historial
-- de entrenamiento del usuario.
--
-- El módulo de análisis de tendencias en Python puede
-- utilizar regresión lineal simple sobre métricas como:
--
-- - carga utilizada
-- - volumen de entrenamiento
-- - frecuencia
--
-- El análisis puede realizarse de forma global,
-- por grupo muscular o por ejercicio específico.
-- =========================================================

CREATE TABLE analisis_progreso (
    id_analisis BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,

    tipo_alcance VARCHAR(30) NOT NULL,

    id_grupo_muscular BIGINT,
    id_ejercicio BIGINT,

    metrica VARCHAR(30) NOT NULL,

    fecha_inicio_periodo DATE NOT NULL,
    fecha_fin_periodo DATE NOT NULL,

    cantidad_sesiones INTEGER NOT NULL DEFAULT 0,
    cantidad_datos INTEGER NOT NULL DEFAULT 0,

    valor_inicial NUMERIC(12,4),
    valor_final NUMERIC(12,4),

    pendiente_regresion NUMERIC(14,6),
    coeficiente_determinacion NUMERIC(10,6),

    clasificacion VARCHAR(30) NOT NULL,

    version_algoritmo VARCHAR(50),

    fecha_analisis TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_analisis_progreso_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT fk_analisis_progreso_grupo
        FOREIGN KEY (id_grupo_muscular)
        REFERENCES grupos_musculares(id_grupo_muscular)
        ON DELETE RESTRICT,

    CONSTRAINT fk_analisis_progreso_ejercicio
        FOREIGN KEY (id_ejercicio)
        REFERENCES ejercicios(id_ejercicio)
        ON DELETE RESTRICT,

    CONSTRAINT chk_analisis_progreso_alcance
        CHECK (
            tipo_alcance IN (
                'GLOBAL',
                'GRUPO_MUSCULAR',
                'EJERCICIO'
            )
        ),

    CONSTRAINT chk_analisis_progreso_metrica
        CHECK (
            metrica IN (
                'CARGA',
                'VOLUMEN',
                'FRECUENCIA'
            )
        ),

    CONSTRAINT chk_analisis_progreso_clasificacion
        CHECK (
            clasificacion IN (
                'PROGRESO',
                'ESTABILIDAD',
                'POSIBLE_ESTANCAMIENTO',
                'DATOS_INSUFICIENTES'
            )
        ),

    CONSTRAINT chk_analisis_progreso_fechas
        CHECK (
            fecha_fin_periodo >= fecha_inicio_periodo
        ),

    CONSTRAINT chk_analisis_progreso_cantidades
        CHECK (
            cantidad_sesiones >= 0
            AND cantidad_datos >= 0
        ),

    CONSTRAINT chk_analisis_progreso_r2
        CHECK (
            coeficiente_determinacion IS NULL
            OR (
                coeficiente_determinacion >= 0
                AND coeficiente_determinacion <= 1
            )
        ),

    CONSTRAINT chk_analisis_progreso_alcance_datos
        CHECK (
            (
                tipo_alcance = 'GLOBAL'
                AND id_grupo_muscular IS NULL
                AND id_ejercicio IS NULL
            )
            OR
            (
                tipo_alcance = 'GRUPO_MUSCULAR'
                AND id_grupo_muscular IS NOT NULL
                AND id_ejercicio IS NULL
            )
            OR
            (
                tipo_alcance = 'EJERCICIO'
                AND id_ejercicio IS NOT NULL
            )
        )
);


-- Índice para consultar rápidamente los análisis recientes
-- de cada usuario.
CREATE INDEX idx_analisis_progreso_usuario_fecha
    ON analisis_progreso (
        id_usuario,
        fecha_analisis DESC
    );


-- =========================================================
-- 21. RETROALIMENTACIONES
--
-- Almacena los mensajes generados para el usuario a partir
-- de sus datos históricos y resultados de análisis.
--
-- Ejemplos:
--
-- "Yara, durante este mes aumentaste progresivamente
--  la carga utilizada en hip thrust."
--
-- "No existen registros de entrenamiento de abdomen
--  durante las últimas dos semanas."
--
-- Una retroalimentación puede estar asociada directamente
-- a un análisis de progreso o generarse por otras reglas,
-- como frecuencia o adherencia.
-- =========================================================

CREATE TABLE retroalimentaciones (
    id_retroalimentacion BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,
    id_analisis BIGINT,

    tipo VARCHAR(30) NOT NULL,

    titulo VARCHAR(150) NOT NULL,
    mensaje TEXT NOT NULL,

    generado_por VARCHAR(20) NOT NULL,

    modelo_ia VARCHAR(100),

    datos_contexto JSONB,

    visible BOOLEAN NOT NULL DEFAULT TRUE,

    fecha_generacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_retroalimentaciones_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT fk_retroalimentaciones_analisis
        FOREIGN KEY (id_analisis)
        REFERENCES analisis_progreso(id_analisis)
        ON DELETE SET NULL,

    CONSTRAINT chk_retroalimentaciones_tipo
        CHECK (
            tipo IN (
                'PROGRESO',
                'ESTABILIDAD',
                'POSIBLE_ESTANCAMIENTO',
                'ADHERENCIA',
                'FRECUENCIA',
                'RECORDATORIO'
            )
        ),

    CONSTRAINT chk_retroalimentaciones_generado_por
        CHECK (
            generado_por IN (
                'REGLAS',
                'IA'
            )
        ),

    CONSTRAINT chk_retroalimentaciones_titulo
        CHECK (
            LENGTH(TRIM(titulo)) > 0
        ),

    CONSTRAINT chk_retroalimentaciones_mensaje
        CHECK (
            LENGTH(TRIM(mensaje)) > 0
        )
);


CREATE INDEX idx_retroalimentaciones_usuario_fecha
    ON retroalimentaciones (
        id_usuario,
        fecha_generacion DESC
    );


-- =========================================================
-- 22. NOTIFICACIONES
--
-- Gestiona la presentación de mensajes al usuario.
--
-- Una retroalimentación puede generar una notificación
-- para mostrarse en la aplicación móvil o plataforma web.
-- =========================================================

CREATE TABLE notificaciones (
    id_notificacion BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,
    id_retroalimentacion BIGINT,

    tipo VARCHAR(30) NOT NULL,

    titulo VARCHAR(150) NOT NULL,
    mensaje VARCHAR(500) NOT NULL,

    canal VARCHAR(20) NOT NULL DEFAULT 'APP',

    leida BOOLEAN NOT NULL DEFAULT FALSE,

    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_lectura TIMESTAMPTZ,

    CONSTRAINT fk_notificaciones_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT fk_notificaciones_retroalimentacion
        FOREIGN KEY (id_retroalimentacion)
        REFERENCES retroalimentaciones(id_retroalimentacion)
        ON DELETE SET NULL,

    CONSTRAINT chk_notificaciones_tipo
        CHECK (
            tipo IN (
                'RETROALIMENTACION',
                'RECORDATORIO',
                'SISTEMA'
            )
        ),

    CONSTRAINT chk_notificaciones_canal
        CHECK (
            canal IN (
                'APP',
                'WEB',
                'AMBOS'
            )
        ),

    CONSTRAINT chk_notificaciones_lectura
        CHECK (
            (
                leida = FALSE
                AND fecha_lectura IS NULL
            )
            OR
            (
                leida = TRUE
            )
        )
);


-- Índice para encontrar rápidamente las notificaciones
-- pendientes del usuario.
CREATE INDEX idx_notificaciones_usuario_no_leidas
    ON notificaciones (
        id_usuario,
        fecha_creacion DESC
    )
    WHERE leida = FALSE;
