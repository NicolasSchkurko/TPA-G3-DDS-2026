-- ============================================================================
-- DonaTrack - Servicio de Incentivos
-- Estructura de la base relacional (MySQL 8)
--
-- Reproduce el esquema que Hibernate genera desde las entidades JPA.
-- Ejecutar antes de incentivos-datos-prueba.sql.
--
--   mysql -uroot -p < docs/sql/incentivos-estructura.sql
--
-- Nota sobre RankingMensual.periodo: el equipo modelo el periodo como
-- java.time.YearMonth. Hibernate 6.4 no tiene un JavaType nativo para ese tipo,
-- asi que lo trata como Serializable y lo persiste como VARBINARY (bytes del
-- ObjectOutputStream). El seed inserta esos bytes para que el ejemplo sea
-- legible por la aplicacion.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS incentivos_db
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE incentivos_db;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS valor_observado;
DROP TABLE IF EXISTS progreso_mision;
DROP TABLE IF EXISTS insignia_obtenida;
DROP TABLE IF EXISTS perfil;
DROP TABLE IF EXISTS categoria_mision;
DROP TABLE IF EXISTS categoria;
DROP TABLE IF EXISTS mision;
DROP TABLE IF EXISTS regla;
DROP TABLE IF EXISTS regla_constancia;
DROP TABLE IF EXISTS operacion;
DROP TABLE IF EXISTS insignia;
DROP TABLE IF EXISTS impacto_donacion;
DROP TABLE IF EXISTS ranking;
DROP TABLE IF EXISTS ranking_mensual;
DROP TABLE IF EXISTS notificacion_pendiente;
DROP TABLE IF EXISTS publicacion_pendiente_n8n;
DROP TABLE IF EXISTS configuracion;

-- ----------------------------------------------------------------------------
-- Insignias
-- ----------------------------------------------------------------------------
CREATE TABLE insignia (
    id_insignia BINARY(16) NOT NULL,
    nombre      VARCHAR(255),
    descripcion VARCHAR(255),
    url_imagen  VARCHAR(255),
    PRIMARY KEY (id_insignia)
);

-- ----------------------------------------------------------------------------
-- Misiones: regla + operacion (Strategy con SINGLE_TABLE)
-- ----------------------------------------------------------------------------
CREATE TABLE operacion (
    id_operacion         BINARY(16) NOT NULL,
    progreso_objetivo    INT,
    dtype                VARCHAR(31) NOT NULL,
    valor_esperado       JSON,
    cantidad_esperada    INT,
    cant_valores_distintos INT,
    PRIMARY KEY (id_operacion)
);

CREATE TABLE regla_constancia (
    id             BINARY(16) NOT NULL,
    cantidad       INT,
    unidad_tiempo  ENUM('MINUTES','HOURS','DAYS','WEEKS','MONTHS','YEARS'),
    PRIMARY KEY (id)
);

CREATE TABLE regla (
    id_regla      BINARY(16) NOT NULL,
    constancia_id BINARY(16),
    atributo      ENUM('ESTADO','CATEGORIA','CANTIDAD_BIENES','SUBCATEGORIA','ENTIDAD','FECHA'),
    operacion_id  BINARY(16) NOT NULL,
    PRIMARY KEY (id_regla),
    UNIQUE KEY uk_regla_constancia (constancia_id),
    UNIQUE KEY uk_regla_operacion (operacion_id),
    CONSTRAINT fk_regla_constancia FOREIGN KEY (constancia_id) REFERENCES regla_constancia (id),
    CONSTRAINT fk_regla_operacion FOREIGN KEY (operacion_id) REFERENCES operacion (id_operacion)
);

CREATE TABLE mision (
    id_mision            BINARY(16) NOT NULL,
    id_admin             BINARY(16),
    nombre_mision        VARCHAR(255),
    descripcion          VARCHAR(255),
    insignia_objetivo_id BINARY(16) NOT NULL,
    regla_id             BINARY(16) NOT NULL,
    PRIMARY KEY (id_mision),
    UNIQUE KEY uk_mision_insignia (insignia_objetivo_id),
    UNIQUE KEY uk_mision_regla (regla_id),
    CONSTRAINT fk_mision_insignia FOREIGN KEY (insignia_objetivo_id) REFERENCES insignia (id_insignia),
    CONSTRAINT fk_mision_regla FOREIGN KEY (regla_id) REFERENCES regla (id_regla)
);

-- ----------------------------------------------------------------------------
-- Categorias y su secuencia de misiones
-- ----------------------------------------------------------------------------
CREATE TABLE categoria (
    id_categoria       BINARY(16) NOT NULL,
    id_admin           BINARY(16),
    nombre             VARCHAR(255),
    posicion_secuencia INT,
    version            BIGINT,
    PRIMARY KEY (id_categoria)
);

CREATE TABLE categoria_mision (
    id           BINARY(16) NOT NULL,
    categoria_id BINARY(16),
    mision_id    BINARY(16),
    posicion     INT,
    PRIMARY KEY (id),
    CONSTRAINT fk_categoria_mision_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id_categoria),
    CONSTRAINT fk_categoria_mision_mision FOREIGN KEY (mision_id) REFERENCES mision (id_mision)
);

-- ----------------------------------------------------------------------------
-- Progreso del donante
-- ----------------------------------------------------------------------------
CREATE TABLE progreso_mision (
    id               BINARY(16) NOT NULL,
    mision_id_mision BINARY(16),
    progreso         INT,
    PRIMARY KEY (id),
    CONSTRAINT fk_progreso_mision FOREIGN KEY (mision_id_mision) REFERENCES mision (id_mision)
);

CREATE TABLE valor_observado (
    progreso_mision_id BINARY(16) NOT NULL,
    valor              VARCHAR(512) NOT NULL,
    UNIQUE KEY uk_valor_observado_progreso_valor (progreso_mision_id, valor),
    CONSTRAINT fk_valor_observado_progreso FOREIGN KEY (progreso_mision_id)
        REFERENCES progreso_mision (id)
);

CREATE TABLE perfil (
    id_usuario               BINARY(16) NOT NULL,
    version                  BIGINT,
    nombre_usuario           VARCHAR(500),
    activo                   BIT(1) NOT NULL,
    categoria_id             BINARY(16),
    progreso_mision_actual_id BINARY(16),
    PRIMARY KEY (id_usuario),
    UNIQUE KEY uk_perfil_progreso (progreso_mision_actual_id),
    CONSTRAINT fk_perfil_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id_categoria),
    CONSTRAINT fk_perfil_progreso FOREIGN KEY (progreso_mision_actual_id) REFERENCES progreso_mision (id)
);

CREATE TABLE insignia_obtenida (
    id                BINARY(16) NOT NULL,
    perfil_id         BINARY(16),
    insignia_id       BINARY(16),
    fecha_obtencion   DATETIME(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_insignia_obtenida_perfil_insignia (perfil_id, insignia_id),
    KEY idx_insignia_obtenida_insignia (insignia_id),
    KEY idx_insignia_obtenida_perfil_fecha (perfil_id, fecha_obtencion),
    KEY idx_insignia_obtenida_fecha (fecha_obtencion),
    CONSTRAINT fk_insignia_obtenida_perfil FOREIGN KEY (perfil_id) REFERENCES perfil (id_usuario),
    CONSTRAINT fk_insignia_obtenida_insignia FOREIGN KEY (insignia_id) REFERENCES insignia (id_insignia)
);

-- ----------------------------------------------------------------------------
-- Analitica de donaciones
-- ----------------------------------------------------------------------------
CREATE TABLE impacto_donacion (
    id_donacion            BINARY(16) NOT NULL,
    id_usuario             BINARY(16),
    fecha_entrega          DATETIME(6),
    cantidad_bienes        INT,
    sub_categoria          VARCHAR(255),
    categoria              VARCHAR(255),
    entidad_beneficiaria   VARCHAR(255),
    estado                 VARCHAR(255),
    hizo_progresar_mision  BIT(1),
    id_mision              BINARY(16),
    complet_mision         BIT(1),
    PRIMARY KEY (id_donacion),
    KEY idx_impacto_usuario_fecha (id_usuario, fecha_entrega),
    KEY idx_impacto_usuario_mision_fecha (id_usuario, id_mision, fecha_entrega)
);

-- ----------------------------------------------------------------------------
-- Ranking mensual (snapshot inmutable)
-- ----------------------------------------------------------------------------
CREATE TABLE ranking_mensual (
    id_ranking BINARY(16) NOT NULL,
    periodo    VARBINARY(255) NOT NULL,
    PRIMARY KEY (id_ranking),
    UNIQUE KEY uk_ranking_mensual_periodo (periodo)
);

CREATE TABLE ranking (
    id                  BINARY(16) NOT NULL,
    ranking_mensual_id  BINARY(16),
    id_usuario          BINARY(16),
    nombre_usuario      VARCHAR(500),
    puesto              INT,
    misiones_cumplidas  BIGINT,
    PRIMARY KEY (id),
    CONSTRAINT fk_ranking_mensual FOREIGN KEY (ranking_mensual_id) REFERENCES ranking_mensual (id_ranking)
);

-- ----------------------------------------------------------------------------
-- Outboxes y configuracion
-- ----------------------------------------------------------------------------
CREATE TABLE notificacion_pendiente (
    id                    BINARY(16) NOT NULL,
    id_solicitud          VARCHAR(100) NOT NULL,
    medio_de_contacto     VARCHAR(100),
    direccion_de_contacto VARCHAR(500),
    cuerpo_mensaje        TEXT NOT NULL,
    asunto_mensaje        VARCHAR(500) NOT NULL,
    fecha_creacion        DATETIME(6) NOT NULL,
    proximo_intento       DATETIME(6) NOT NULL,
    lease_hasta           DATETIME(6),
    intentos              INT NOT NULL,
    ultimo_error          VARCHAR(2000),
    descartada            BIT(1) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_notificacion_pendiente_reintento (proximo_intento, lease_hasta)
);

CREATE TABLE publicacion_pendiente_n8n (
    id             BINARY(16) NOT NULL,
    prompt         TEXT NOT NULL,
    mensaje        TEXT NOT NULL,
    red_social     VARCHAR(100),
    nombre_usuario VARCHAR(500) NOT NULL,
    id_usuario     BINARY(16) NOT NULL,
    id_insignia    BINARY(16),
    fecha_creacion DATETIME(6) NOT NULL,
    proximo_intento DATETIME(6) NOT NULL,
    lease_hasta    DATETIME(6),
    intentos       INT NOT NULL,
    ultimo_error   VARCHAR(2000),
    descartada     BIT(1) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_publicacion_n8n_reintento (proximo_intento, lease_hasta)
);

CREATE TABLE configuracion (
    clave          VARCHAR(255) NOT NULL,
    valor          VARCHAR(255),
    actualizado_en DATETIME(6),
    PRIMARY KEY (clave)
);

SET FOREIGN_KEY_CHECKS = 1;
