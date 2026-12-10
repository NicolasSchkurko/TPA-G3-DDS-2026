-- ============================================================================
-- DonaTrack - Servicio de Donaciones
-- Estructura de la base relacional (MySQL 8)
--
-- Este script reproduce el esquema que Hibernate genera con ddl-auto=update a
-- partir de las entidades JPA del servicio. Es material de documentacion y
-- entregable: en runtime el dueno del esquema sigue siendo Hibernate.
--
-- Ejecucion:
--   mysql -uroot -p < docs/sql/donaciones-estructura.sql
--   docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mysql \
--       mysql -uroot -proot < docs/sql/donaciones-estructura.sql
--
-- Convenciones:
--   * UUID  -> BINARY(16). Los seeds usan UUID_TO_BIN('...') (byte order
--              big-endian, el mismo que escribe Hibernate 6).
--   * enums -> ENUM nativo de MySQL (Hibernate 6 usa el tipo ENUM del dialecto
--              para @Enumerated(STRING)). La excepcion es donacion.estado, que
--              tiene columnDefinition="varchar(32)" y queda como VARCHAR.
--   * fechas -> DATE / DATETIME(6).
--   * booleanos -> BIT(1).
-- ============================================================================

CREATE DATABASE IF NOT EXISTS donaciones_db
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE donaciones_db;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS resultado_matchmaking_propuestas;
DROP TABLE IF EXISTS resultado_matchmaking;
DROP TABLE IF EXISTS donacion_historial_estados;
DROP TABLE IF EXISTS donacion_imagen;
DROP TABLE IF EXISTS bien_con_estado;
DROP TABLE IF EXISTS bien_perecedero;
DROP TABLE IF EXISTS bien;
DROP TABLE IF EXISTS donacion;
DROP TABLE IF EXISTS formulario;
DROP TABLE IF EXISTS necesidad_recurrente;
DROP TABLE IF EXISTS necesidad_extraordinaria;
DROP TABLE IF EXISTS necesidad;
DROP TABLE IF EXISTS entidad_beneficiaria;
DROP TABLE IF EXISTS donante;
DROP TABLE IF EXISTS representante;
DROP TABLE IF EXISTS juridica;
DROP TABLE IF EXISTS humana;
DROP TABLE IF EXISTS persona;
DROP TABLE IF EXISTS mail;
DROP TABLE IF EXISTS telefono;
DROP TABLE IF EXISTS whatsapp;
DROP TABLE IF EXISTS medio_de_contacto;
DROP TABLE IF EXISTS medios_de_contacto;
DROP TABLE IF EXISTS subcategoria_bien;
DROP TABLE IF EXISTS categoria_bien;
DROP TABLE IF EXISTS direccion;
DROP TABLE IF EXISTS ciudad;
DROP TABLE IF EXISTS provincia;
DROP TABLE IF EXISTS pais;
DROP TABLE IF EXISTS administrador;
DROP TABLE IF EXISTS publicacion_pendiente;
DROP TABLE IF EXISTS notificacion_incentivos_pendiente;
DROP TABLE IF EXISTS eventos_logistica_procesados;
DROP TABLE IF EXISTS configuracion;

-- ----------------------------------------------------------------------------
-- Ubicaciones
-- ----------------------------------------------------------------------------
CREATE TABLE pais (
    id     BINARY(16) NOT NULL,
    nombre VARCHAR(255),
    PRIMARY KEY (id)
);

CREATE TABLE provincia (
    id      BINARY(16) NOT NULL,
    nombre  VARCHAR(255),
    pais_id BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_provincia_pais FOREIGN KEY (pais_id) REFERENCES pais (id)
);

CREATE TABLE ciudad (
    id           BINARY(16) NOT NULL,
    nombre       VARCHAR(255),
    provincia_id BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_ciudad_provincia FOREIGN KEY (provincia_id) REFERENCES provincia (id)
);

CREATE TABLE direccion (
    id                     BINARY(16) NOT NULL,
    calle_uno              VARCHAR(255),
    calle_dos              VARCHAR(255),
    altura                 INT,
    piso                   INT NOT NULL,
    departamento           VARCHAR(255),
    ciudad_id              BINARY(16),
    latitud                DOUBLE,
    longitud               DOUBLE,
    ultimo_intento_geocoding DATETIME(6),
    intentos_geocoding     INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_direccion_ciudad FOREIGN KEY (ciudad_id) REFERENCES ciudad (id)
);

-- ----------------------------------------------------------------------------
-- Catalogo de bienes
-- ----------------------------------------------------------------------------
CREATE TABLE categoria_bien (
    id     BINARY(16) NOT NULL,
    nombre VARCHAR(255),
    PRIMARY KEY (id)
);

CREATE TABLE subcategoria_bien (
    id           BINARY(16) NOT NULL,
    nombre       VARCHAR(255),
    categoria_id BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_subcategoria_categoria FOREIGN KEY (categoria_id) REFERENCES categoria_bien (id)
);

-- ----------------------------------------------------------------------------
-- Medios de contacto (herencia JOINED: base + mail/telefono/whatsapp)
-- ----------------------------------------------------------------------------
CREATE TABLE medios_de_contacto (
    id                      BINARY(16) NOT NULL,
    medio_predeterminado_id BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_medios_predeterminado FOREIGN KEY (medio_predeterminado_id)
        REFERENCES medio_de_contacto (id)
);

CREATE TABLE medio_de_contacto (
    id                    BINARY(16) NOT NULL,
    medios_de_contacto_id BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_medio_contacto_coleccion FOREIGN KEY (medios_de_contacto_id)
        REFERENCES medios_de_contacto (id)
);

CREATE TABLE mail (
    id              BINARY(16) NOT NULL,
    direccion_mail  VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_mail_medio FOREIGN KEY (id) REFERENCES medio_de_contacto (id)
);

CREATE TABLE telefono (
    id                 BINARY(16) NOT NULL,
    numero_de_telefono VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_telefono_medio FOREIGN KEY (id) REFERENCES medio_de_contacto (id)
);

CREATE TABLE whatsapp (
    id                 BINARY(16) NOT NULL,
    numero_de_telefono VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_whatsapp_medio FOREIGN KEY (id) REFERENCES medio_de_contacto (id)
);

-- ----------------------------------------------------------------------------
-- Personas (herencia JOINED: persona + humana/juridica)
-- ----------------------------------------------------------------------------
CREATE TABLE persona (
    id                     BINARY(16) NOT NULL,
    medios_de_contacto_id  BINARY(16),
    PRIMARY KEY (id),
    UNIQUE KEY uk_persona_medios (medios_de_contacto_id),
    CONSTRAINT fk_persona_medios FOREIGN KEY (medios_de_contacto_id)
        REFERENCES medios_de_contacto (id)
);

CREATE TABLE humana (
    id                   BINARY(16) NOT NULL,
    nombre               VARCHAR(250),
    apellido             VARCHAR(250),
    edad                 INT NOT NULL,
    numero_de_documento  INT NOT NULL,
    genero               ENUM('HOMBRE','MUJER','OTRO'),
    PRIMARY KEY (id),
    CONSTRAINT fk_humana_persona FOREIGN KEY (id) REFERENCES persona (id)
);

CREATE TABLE juridica (
    id           BINARY(16) NOT NULL,
    razon_social VARCHAR(500),
    rubro        VARCHAR(255),
    tipo_juridico ENUM('ONG','GUBERNAMENTAL','EMPRESA','INSTITUCION'),
    cuit         VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_juridica_persona FOREIGN KEY (id) REFERENCES persona (id)
);

CREATE TABLE representante (
    id         BINARY(16) NOT NULL,
    humana_id  BINARY(16),
    activo     BIT(1) NOT NULL,
    juridica_id BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_representante_humana FOREIGN KEY (humana_id) REFERENCES humana (id),
    CONSTRAINT fk_representante_juridica FOREIGN KEY (juridica_id) REFERENCES juridica (id)
);

-- ----------------------------------------------------------------------------
-- Donantes y entidades beneficiarias
-- ----------------------------------------------------------------------------
CREATE TABLE donante (
    id                           BINARY(16) NOT NULL,
    keycloak_sub                 VARCHAR(36),
    activo                       BIT(1) NOT NULL,
    fecha_baja                   DATETIME(6),
    ultima_notificacion_inactividad DATE,
    direccion_id                 BINARY(16),
    persona_id                   BINARY(16),
    PRIMARY KEY (id),
    UNIQUE KEY uk_donante_keycloak_sub (keycloak_sub),
    CONSTRAINT fk_donante_direccion FOREIGN KEY (direccion_id) REFERENCES direccion (id),
    CONSTRAINT fk_donante_persona FOREIGN KEY (persona_id) REFERENCES persona (id)
);

CREATE TABLE entidad_beneficiaria (
    id          BINARY(16) NOT NULL,
    keycloak_sub VARCHAR(36),
    activa      BIT(1) NOT NULL,
    fecha_baja  DATETIME(6),
    direccion_id BINARY(16),
    juridica_id BINARY(16),
    PRIMARY KEY (id),
    UNIQUE KEY uk_entidad_keycloak_sub (keycloak_sub),
    CONSTRAINT fk_entidad_direccion FOREIGN KEY (direccion_id) REFERENCES direccion (id),
    CONSTRAINT fk_entidad_juridica FOREIGN KEY (juridica_id) REFERENCES juridica (id)
);

-- ----------------------------------------------------------------------------
-- Necesidades (herencia JOINED: necesidad + recurrente/extraordinaria)
-- ----------------------------------------------------------------------------
CREATE TABLE necesidad (
    id                       BINARY(16) NOT NULL,
    activa                   BIT(1) NOT NULL,
    subcategoria_id          BINARY(16),
    descripcion              VARCHAR(255),
    cantidad_objetivo        INT,
    unidad_de_medida         VARCHAR(255),
    entidad_beneficiaria_id  BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_necesidad_subcategoria FOREIGN KEY (subcategoria_id)
        REFERENCES subcategoria_bien (id),
    CONSTRAINT fk_necesidad_entidad FOREIGN KEY (entidad_beneficiaria_id)
        REFERENCES entidad_beneficiaria (id)
);

CREATE TABLE necesidad_recurrente (
    id           BINARY(16) NOT NULL,
    plazo_en_dias INT,
    PRIMARY KEY (id),
    CONSTRAINT fk_necesidad_recurrente FOREIGN KEY (id) REFERENCES necesidad (id)
);

CREATE TABLE necesidad_extraordinaria (
    id BINARY(16) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_necesidad_extraordinaria FOREIGN KEY (id) REFERENCES necesidad (id)
);

-- ----------------------------------------------------------------------------
-- Formularios, bienes y donaciones segmentadas
-- ----------------------------------------------------------------------------
CREATE TABLE formulario (
    id                BINARY(16) NOT NULL,
    donante_id        BINARY(16),
    fecha_realizacion DATE,
    PRIMARY KEY (id),
    CONSTRAINT fk_formulario_donante FOREIGN KEY (donante_id) REFERENCES donante (id)
);

CREATE TABLE donacion (
    id             BINARY(16) NOT NULL,
    donante_id     BINARY(16),
    entidad_id     BINARY(16),
    necesidad_id   BINARY(16),
    descripcion    VARCHAR(255),
    estado         VARCHAR(32),
    subcategoria_id BINARY(16),
    fecha_entrega  DATE,
    PRIMARY KEY (id),
    CONSTRAINT fk_donacion_donante FOREIGN KEY (donante_id) REFERENCES donante (id),
    CONSTRAINT fk_donacion_entidad FOREIGN KEY (entidad_id) REFERENCES entidad_beneficiaria (id),
    CONSTRAINT fk_donacion_necesidad FOREIGN KEY (necesidad_id) REFERENCES necesidad (id),
    CONSTRAINT fk_donacion_subcategoria FOREIGN KEY (subcategoria_id) REFERENCES subcategoria_bien (id)
);

CREATE TABLE bien (
    id             BINARY(16) NOT NULL,
    descripcion    VARCHAR(255),
    subcategoria_id BINARY(16),
    url_foto       VARCHAR(255),
    peso           INT,
    unidad_utilizada ENUM('UNIDADES','KILOGRAMOS','LITROS'),
    donacion_id    BINARY(16),
    formulario_id  BINARY(16),
    PRIMARY KEY (id),
    CONSTRAINT fk_bien_subcategoria FOREIGN KEY (subcategoria_id) REFERENCES subcategoria_bien (id),
    CONSTRAINT fk_bien_donacion FOREIGN KEY (donacion_id) REFERENCES donacion (id),
    CONSTRAINT fk_bien_formulario FOREIGN KEY (formulario_id) REFERENCES formulario (id)
);

CREATE TABLE bien_con_estado (
    id    BINARY(16) NOT NULL,
    usado BIT(1) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_bien_con_estado FOREIGN KEY (id) REFERENCES bien (id)
);

CREATE TABLE bien_perecedero (
    id                BINARY(16) NOT NULL,
    fecha_vencimiento DATE,
    PRIMARY KEY (id),
    CONSTRAINT fk_bien_perecedero FOREIGN KEY (id) REFERENCES bien (id)
);

CREATE TABLE donacion_imagen (
    id          BINARY(16) NOT NULL,
    donacion_id BINARY(16) NOT NULL,
    url_foto    VARCHAR(500) NOT NULL,
    orden       INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_imagen_donacion FOREIGN KEY (donacion_id) REFERENCES donacion (id)
);

CREATE TABLE donacion_historial_estados (
    donacion_id BINARY(16) NOT NULL,
    registro    VARCHAR(1000),
    KEY idx_historial_donacion (donacion_id),
    CONSTRAINT fk_historial_donacion FOREIGN KEY (donacion_id) REFERENCES donacion (id)
);

-- ----------------------------------------------------------------------------
-- Matchmaking (resultado transitorio por donacion)
-- ----------------------------------------------------------------------------
CREATE TABLE resultado_matchmaking (
    id                     BINARY(16) NOT NULL,
    donacion_id            BINARY(16),
    hubo_coincidencia_total BIT(1) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_resultado_donacion FOREIGN KEY (donacion_id) REFERENCES donacion (id)
);

CREATE TABLE resultado_matchmaking_propuestas (
    resultado_id BINARY(16) NOT NULL,
    orden        INT NOT NULL,
    entidad_id   BINARY(16),
    necesidad_id BINARY(16),
    algoritmo    VARCHAR(255),
    posicion     INT NOT NULL,
    score        DOUBLE NOT NULL,
    PRIMARY KEY (resultado_id, orden),
    CONSTRAINT fk_propuesta_resultado FOREIGN KEY (resultado_id) REFERENCES resultado_matchmaking (id),
    CONSTRAINT fk_propuesta_entidad FOREIGN KEY (entidad_id) REFERENCES entidad_beneficiaria (id),
    CONSTRAINT fk_propuesta_necesidad FOREIGN KEY (necesidad_id) REFERENCES necesidad (id)
);

-- ----------------------------------------------------------------------------
-- Administracion
-- ----------------------------------------------------------------------------
CREATE TABLE administrador (
    id                  BINARY(16) NOT NULL,
    keycloak_sub        VARCHAR(36),
    humano_id           BINARY(16),
    medio_de_contacto_id BINARY(16),
    nombreamostrar      VARCHAR(255),
    PRIMARY KEY (id),
    UNIQUE KEY uk_admin_keycloak_sub (keycloak_sub),
    UNIQUE KEY uk_admin_medio (medio_de_contacto_id),
    CONSTRAINT fk_admin_humana FOREIGN KEY (humano_id) REFERENCES humana (id),
    CONSTRAINT fk_admin_medio FOREIGN KEY (medio_de_contacto_id) REFERENCES medio_de_contacto (id)
);

-- ----------------------------------------------------------------------------
-- Outbox / idempotencia / configuracion
-- ----------------------------------------------------------------------------
CREATE TABLE publicacion_pendiente (
    id             BINARY(16) NOT NULL,
    tipo           ENUM('LOGISTICA_ENTREGA','NOTIFICACION') NOT NULL,
    id_agregado    BINARY(16),
    payload_json   TEXT NOT NULL,
    fecha_creacion DATETIME(6) NOT NULL,
    proximo_intento DATETIME(6) NOT NULL,
    lease_hasta    DATETIME(6),
    intentos       INT NOT NULL,
    ultimo_error   VARCHAR(2000),
    PRIMARY KEY (id),
    KEY idx_publicacion_pendiente_reintento (proximo_intento, lease_hasta)
);

CREATE TABLE notificacion_incentivos_pendiente (
    id             BINARY(16) NOT NULL,
    tipo           ENUM('IMPACTO_DONACION','ACTUALIZACION_PERFIL','ELIMINAR_PERFIL') NOT NULL,
    id_usuario     BINARY(16) NOT NULL,
    payload_json   TEXT NOT NULL,
    fecha_creacion DATETIME(6) NOT NULL,
    proximo_intento DATETIME(6) NOT NULL,
    lease_hasta    DATETIME(6),
    intentos       INT NOT NULL,
    ultimo_error   VARCHAR(2000),
    PRIMARY KEY (id),
    KEY idx_notificacion_incentivos_reintento (proximo_intento, lease_hasta)
);

CREATE TABLE eventos_logistica_procesados (
    id_evento            BIGINT NOT NULL,
    fecha_procesamiento  DATETIME(6),
    PRIMARY KEY (id_evento)
);

CREATE TABLE configuracion (
    clave          VARCHAR(255) NOT NULL,
    valor          VARCHAR(255),
    actualizado_en DATETIME(6),
    PRIMARY KEY (clave)
);

SET FOREIGN_KEY_CHECKS = 1;
