-- ============================================================================
-- DonaTrack - Servicio de Notificaciones
-- Estructura de la base relacional (MySQL 8)
--
-- Reproduce el esquema que Hibernate genera desde las entidades JPA.
-- Ejecutar antes de notificaciones-datos-prueba.sql.
--
--   mysql -uroot -p < docs/sql/notificaciones-estructura.sql
-- ============================================================================

CREATE DATABASE IF NOT EXISTS notificaciones
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE notificaciones;

SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS notificacion_lecturas;
DROP TABLE IF EXISTS notificaciones;
DROP TABLE IF EXISTS mensajes;
DROP TABLE IF EXISTS configuracion;

-- ----------------------------------------------------------------------------
-- Mensajes (contenido ya armado por el servicio de origen)
-- ----------------------------------------------------------------------------
CREATE TABLE mensajes (
    id_mensaje BINARY(16) NOT NULL,
    asunto     VARCHAR(255) NOT NULL,
    cuerpo     TEXT NOT NULL,
    url_mapa   VARCHAR(1024),
    PRIMARY KEY (id_mensaje)
);

-- ----------------------------------------------------------------------------
-- Notificaciones y su estado de envio
-- ----------------------------------------------------------------------------
CREATE TABLE notificaciones (
    id                    BINARY(16) NOT NULL,
    id_solicitud          VARCHAR(255),
    id_mensaje            BINARY(16),
    direccion_contacto    VARCHAR(255) NOT NULL,
    fecha_creacion        DATETIME(6) NOT NULL,
    fecha_envio           DATETIME(6),
    fecha_intento         DATETIME(6),
    claim_id              BINARY(16),
    intentos              INT,
    estado                VARCHAR(16) NOT NULL,
    tipo_medio_contacto   VARCHAR(255) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notificacion_id_solicitud (id_solicitud),
    UNIQUE KEY uk_notificacion_mensaje (id_mensaje),
    KEY idx_notificaciones_reintento (estado, fecha_creacion, intentos),
    KEY idx_notificaciones_fecha (fecha_creacion),
    CONSTRAINT fk_notificacion_mensaje FOREIGN KEY (id_mensaje) REFERENCES mensajes (id_mensaje)
);

CREATE TABLE notificacion_lecturas (
    id              BINARY(16) NOT NULL,
    usuario_id      VARCHAR(255) NOT NULL,
    notificacion_id BINARY(16) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notificacion_lectura_usuario_notificacion (usuario_id, notificacion_id),
    CONSTRAINT fk_lectura_notificacion FOREIGN KEY (notificacion_id) REFERENCES notificaciones (id)
);

CREATE TABLE configuracion (
    clave          VARCHAR(255) NOT NULL,
    valor          VARCHAR(255),
    actualizado_en DATETIME(6),
    PRIMARY KEY (clave)
);

SET FOREIGN_KEY_CHECKS = 1;
