-- =========================================================
-- FITTRACK
-- BLOQUE 1: USUARIOS, SEGURIDAD, PERFIL Y OBJETIVOS
-- PostgreSQL
-- =========================================================


-- =========================================================
-- 1. ROLES
-- Define los tipos de usuario del sistema.
-- Ejemplos: USUARIO, ADMINISTRADOR
-- =========================================================

CREATE TABLE roles (
    id_rol BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(30) NOT NULL UNIQUE,
    descripcion VARCHAR(150),
    activo BOOLEAN NOT NULL DEFAULT TRUE
);


-- =========================================================
-- 2. USUARIOS
-- Contiene la información necesaria para el acceso al sistema.
-- La contraseña nunca se almacena directamente, sino mediante hash.
-- =========================================================

CREATE TABLE usuarios (
    id_usuario BIGSERIAL PRIMARY KEY,
    id_rol BIGINT NOT NULL,
    correo VARCHAR(150) NOT NULL UNIQUE,
    contrasena_hash VARCHAR(255) NOT NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'ACTIVO',
    correo_verificado BOOLEAN NOT NULL DEFAULT FALSE,
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ultimo_acceso TIMESTAMPTZ,

    CONSTRAINT fk_usuarios_roles
        FOREIGN KEY (id_rol)
        REFERENCES roles(id_rol)
        ON DELETE RESTRICT,

    CONSTRAINT chk_usuarios_estado
        CHECK (estado IN ('ACTIVO', 'INACTIVO', 'BLOQUEADO'))
);


-- =========================================================
-- 3. SESIONES DE USUARIO
-- Permite manejar sesiones de acceso de forma segura.
-- Se almacena el hash del refresh token, no el token original.
-- =========================================================

CREATE TABLE sesiones_usuario (
    id_sesion BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,
    refresh_token_hash VARCHAR(255) NOT NULL UNIQUE,
    dispositivo VARCHAR(150),
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_expiracion TIMESTAMPTZ NOT NULL,
    fecha_revocacion TIMESTAMPTZ,

    CONSTRAINT fk_sesiones_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE
);


-- =========================================================
-- 4. PERFILES
-- Contiene la información personal y deportiva del usuario.
-- La edad NO se almacena; se calcula mediante fecha_nacimiento.
-- =========================================================

CREATE TABLE perfiles (
    id_perfil BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL UNIQUE,
    nombre VARCHAR(100) NOT NULL,
    fecha_nacimiento DATE NOT NULL,
    estatura_cm NUMERIC(5,2),
    nivel_experiencia VARCHAR(20),
    disponibilidad_semanal SMALLINT,
    fecha_inicio_entrenamiento DATE,
    perfil_completo BOOLEAN NOT NULL DEFAULT FALSE,
    fecha_actualizacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_perfiles_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT chk_perfiles_estatura
        CHECK (estatura_cm IS NULL OR estatura_cm > 0),

    CONSTRAINT chk_perfiles_experiencia
        CHECK (
            nivel_experiencia IS NULL
            OR nivel_experiencia IN (
                'PRINCIPIANTE',
                'INTERMEDIO',
                'AVANZADO'
            )
        ),

    CONSTRAINT chk_perfiles_disponibilidad
        CHECK (
            disponibilidad_semanal IS NULL
            OR disponibilidad_semanal BETWEEN 1 AND 7
        )
);


-- =========================================================
-- 5. MEDICIONES CORPORALES
-- Permite conservar el historial del peso del usuario.
-- No se sobrescribe el peso anterior.
-- =========================================================

CREATE TABLE mediciones_corporales (
    id_medicion BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,
    peso_kg NUMERIC(6,2) NOT NULL,
    fecha_medicion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_mediciones_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT chk_mediciones_peso
        CHECK (peso_kg > 0)
);


-- =========================================================
-- 6. OBJETIVOS
-- Catálogo general de objetivos disponibles.
-- Ejemplos:
-- Ganar masa muscular
-- Perder peso
-- Aumentar fuerza
-- Subir de peso
-- =========================================================

CREATE TABLE objetivos (
    id_objetivo BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL UNIQUE,
    descripcion VARCHAR(250),
    activo BOOLEAN NOT NULL DEFAULT TRUE
);


-- =========================================================
-- 7. OBJETIVOS DEL USUARIO
-- Permite que cada usuario tenga uno o varios objetivos.
-- También admite escribir un objetivo personalizado.
-- =========================================================

CREATE TABLE usuarios_objetivos (
    id_usuario_objetivo BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,
    id_objetivo BIGINT,
    objetivo_personalizado VARCHAR(150),
    prioridad SMALLINT NOT NULL DEFAULT 1,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    fecha_inicio DATE NOT NULL DEFAULT CURRENT_DATE,
    fecha_fin DATE,

    CONSTRAINT fk_usuarios_objetivos_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE CASCADE,

    CONSTRAINT fk_usuarios_objetivos_objetivo
        FOREIGN KEY (id_objetivo)
        REFERENCES objetivos(id_objetivo)
        ON DELETE RESTRICT,

    CONSTRAINT chk_usuarios_objetivos_prioridad
        CHECK (prioridad BETWEEN 1 AND 5),

    CONSTRAINT chk_usuarios_objetivos_contenido
        CHECK (
            id_objetivo IS NOT NULL
            OR (
                objetivo_personalizado IS NOT NULL
                AND LENGTH(TRIM(objetivo_personalizado)) > 0
            )
        ),

    CONSTRAINT chk_usuarios_objetivos_fechas
        CHECK (
            fecha_fin IS NULL
            OR fecha_fin >= fecha_inicio
        )
);

-- =========================================================
-- BLOQUE 2: GRUPOS MUSCULARES, EJERCICIOS Y CONCEPTOS
-- =========================================================


-- =========================================================
-- 8. GRUPOS MUSCULARES
-- Contiene los grupos musculares disponibles en el sistema.
-- Pueden existir grupos proporcionados por el sistema
-- o grupos personalizados creados por un usuario.
-- =========================================================

CREATE TABLE grupos_musculares (
    id_grupo_muscular BIGSERIAL PRIMARY KEY,
    codigo VARCHAR(50),
    nombre VARCHAR(100) NOT NULL,
    descripcion VARCHAR(250),
    imagen_referencia VARCHAR(500),
    id_creador_usuario BIGINT,
    es_catalogo_sistema BOOLEAN NOT NULL DEFAULT FALSE,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_grupos_musculares_creador
        FOREIGN KEY (id_creador_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE SET NULL
);


-- Evita duplicar nombres dentro del catálogo general.
CREATE UNIQUE INDEX uq_grupos_musculares_sistema_nombre
    ON grupos_musculares (LOWER(nombre))
    WHERE es_catalogo_sistema = TRUE;


-- Evita que un mismo usuario cree dos grupos musculares
-- personalizados con exactamente el mismo nombre.
CREATE UNIQUE INDEX uq_grupos_musculares_usuario_nombre
    ON grupos_musculares (id_creador_usuario, LOWER(nombre))
    WHERE id_creador_usuario IS NOT NULL;


-- =========================================================
-- 9. EJERCICIOS
-- Catálogo de ejercicios.
-- Puede contener ejercicios generales del sistema
-- y ejercicios personalizados creados por los usuarios.
-- =========================================================

CREATE TABLE ejercicios (
    id_ejercicio BIGSERIAL PRIMARY KEY,
    codigo VARCHAR(20),
    nombre VARCHAR(150) NOT NULL,
    descripcion TEXT,
    instrucciones TEXT,
    id_creador_usuario BIGINT,
    es_catalogo_sistema BOOLEAN NOT NULL DEFAULT FALSE,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_ejercicios_creador
        FOREIGN KEY (id_creador_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE SET NULL
);


-- Evita ejercicios repetidos en el catálogo general.
CREATE UNIQUE INDEX uq_ejercicios_sistema_nombre
    ON ejercicios (LOWER(nombre))
    WHERE es_catalogo_sistema = TRUE;


-- Evita ejercicios personalizados repetidos para el mismo usuario.
CREATE UNIQUE INDEX uq_ejercicios_usuario_nombre
    ON ejercicios (id_creador_usuario, LOWER(nombre))
    WHERE id_creador_usuario IS NOT NULL;


-- =========================================================
-- 10. EJERCICIOS Y GRUPOS MUSCULARES
-- Relación muchos a muchos.
--
-- Un ejercicio puede trabajar varios grupos musculares.
-- Ejemplo:
-- Jalón al pecho:
--     espalda = PRINCIPAL
--     bíceps  = SECUNDARIO
-- =========================================================

CREATE TABLE ejercicios_musculos (
    id_ejercicio_musculo BIGSERIAL PRIMARY KEY,
    id_ejercicio BIGINT NOT NULL,
    id_grupo_muscular BIGINT NOT NULL,
    tipo_participacion VARCHAR(20) NOT NULL DEFAULT 'PRINCIPAL',

    CONSTRAINT fk_ejercicios_musculos_ejercicio
        FOREIGN KEY (id_ejercicio)
        REFERENCES ejercicios(id_ejercicio)
        ON DELETE CASCADE,

    CONSTRAINT fk_ejercicios_musculos_grupo
        FOREIGN KEY (id_grupo_muscular)
        REFERENCES grupos_musculares(id_grupo_muscular)
        ON DELETE RESTRICT,

    CONSTRAINT uq_ejercicio_grupo
        UNIQUE (id_ejercicio, id_grupo_muscular),

    CONSTRAINT chk_tipo_participacion
        CHECK (
            tipo_participacion IN (
                'PRINCIPAL',
                'SECUNDARIO'
            )
        )
);


-- =========================================================
-- 11. MULTIMEDIA DE EJERCICIOS
-- Guarda las imágenes de referencia asociadas a un ejercicio.
-- No guarda la imagen directamente dentro de PostgreSQL:
-- almacena la ruta o URL donde se encuentra el recurso.
-- =========================================================

CREATE TABLE ejercicios_multimedia (
    id_multimedia BIGSERIAL PRIMARY KEY,
    id_ejercicio BIGINT NOT NULL,
    tipo VARCHAR(20) NOT NULL DEFAULT 'IMAGEN',
    recurso_url VARCHAR(500) NOT NULL,
    descripcion VARCHAR(250),
    orden SMALLINT NOT NULL DEFAULT 1,
    activo BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT fk_multimedia_ejercicio
        FOREIGN KEY (id_ejercicio)
        REFERENCES ejercicios(id_ejercicio)
        ON DELETE CASCADE,

    CONSTRAINT chk_multimedia_tipo
        CHECK (
            tipo IN (
                'IMAGEN',
                'GIF'
            )
        ),

    CONSTRAINT chk_multimedia_orden
        CHECK (orden > 0)
);


-- =========================================================
-- 12. CONCEPTOS DE ENTRENAMIENTO
-- Contiene explicaciones breves para usuarios principiantes.
--
-- Ejemplos:
-- Serie
-- Repetición
-- Carga
-- Descanso
--
-- Estos conceptos podrán mostrarse mediante botones
-- de información dentro de la aplicación.
-- =========================================================

CREATE TABLE conceptos_entrenamiento (
    id_concepto BIGSERIAL PRIMARY KEY,
    termino VARCHAR(100) NOT NULL UNIQUE,
    definicion_corta VARCHAR(300) NOT NULL,
    definicion_ampliada TEXT,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
-- Los códigos estables del servicio ML solo son únicos dentro del catálogo del sistema.
CREATE UNIQUE INDEX uq_grupos_musculares_sistema_codigo
    ON grupos_musculares (codigo)
    WHERE es_catalogo_sistema = TRUE AND codigo IS NOT NULL;

CREATE UNIQUE INDEX uq_ejercicios_sistema_codigo
    ON ejercicios (codigo)
    WHERE es_catalogo_sistema = TRUE AND codigo IS NOT NULL;
