-- ============================================================================
-- DonaTrack - Servicio de Incentivos
-- Datos de prueba: categorias, misiones, insignias, perfiles, impacto y ranking.
--
-- Ejecutar DESPUES de incentivos-estructura.sql.
--
--   mysql -uroot -p < docs/sql/incentivos-datos-prueba.sql
--
-- Los id_usuario coinciden con los donantes de donaciones_db:
--   Ana Perez            d0000000-0000-4000-8000-000000000001
--   Arcos Plateados S.A. d0000000-0000-4000-8000-000000000002
-- ============================================================================

USE incentivos_db;
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- IDs de referencia
-- ----------------------------------------------------------------------------
SET @admin_id = UUID_TO_BIN('ad000000-0000-4000-8000-000000000001');

SET @ins_primera   = UUID_TO_BIN('1a000000-0000-4000-8000-000000000001');
SET @ins_racha     = UUID_TO_BIN('1a000000-0000-4000-8000-000000000002');
SET @ins_multirrubro = UUID_TO_BIN('1a000000-0000-4000-8000-000000000003');
SET @ins_gran_donante = UUID_TO_BIN('1a000000-0000-4000-8000-000000000004');

SET @op_primera    = UUID_TO_BIN('2a000000-0000-4000-8000-000000000001');
SET @op_racha      = UUID_TO_BIN('2a000000-0000-4000-8000-000000000002');
SET @op_multirrubro = UUID_TO_BIN('2a000000-0000-4000-8000-000000000003');
SET @op_gran_donante = UUID_TO_BIN('2a000000-0000-4000-8000-000000000004');

SET @const_racha = UUID_TO_BIN('3a000000-0000-4000-8000-000000000001');

SET @reg_primera    = UUID_TO_BIN('4a000000-0000-4000-8000-000000000001');
SET @reg_racha      = UUID_TO_BIN('4a000000-0000-4000-8000-000000000002');
SET @reg_multirrubro = UUID_TO_BIN('4a000000-0000-4000-8000-000000000003');
SET @reg_gran_donante = UUID_TO_BIN('4a000000-0000-4000-8000-000000000004');

SET @mis_primera    = UUID_TO_BIN('5a000000-0000-4000-8000-000000000001');
SET @mis_racha      = UUID_TO_BIN('5a000000-0000-4000-8000-000000000002');
SET @mis_multirrubro = UUID_TO_BIN('5a000000-0000-4000-8000-000000000003');
SET @mis_gran_donante = UUID_TO_BIN('5a000000-0000-4000-8000-000000000004');

SET @cat_colaborador  = UUID_TO_BIN('6a000000-0000-4000-8000-000000000001');
SET @cat_sostenedor   = UUID_TO_BIN('6a000000-0000-4000-8000-000000000002');
SET @cat_transformador = UUID_TO_BIN('6a000000-0000-4000-8000-000000000003');

SET @prog_ana   = UUID_TO_BIN('8a000000-0000-4000-8000-000000000003');
SET @prog_arcos = UUID_TO_BIN('8a000000-0000-4000-8000-000000000002');

SET @perfil_ana   = UUID_TO_BIN('d0000000-0000-4000-8000-000000000001');
SET @perfil_arcos = UUID_TO_BIN('d0000000-0000-4000-8000-000000000002');

SET @ranking_mes = UUID_TO_BIN('aa000000-0000-4000-8000-000000000001');

-- ----------------------------------------------------------------------------
-- Insignias
-- ----------------------------------------------------------------------------
INSERT INTO insignia (id_insignia, nombre, descripcion, url_imagen) VALUES
    (@ins_primera,     'Primer Paso',   'Registraste tu primera donación',                 NULL),
    (@ins_racha,       'Racha de 3 meses', 'Donaste durante 3 meses consecutivos',         NULL),
    (@ins_multirrubro, 'Multirrubro',   'Donaste en 3 categorías distintas',                 NULL),
    (@ins_gran_donante, 'Gran Donante', 'Superaste los 10 bienes en una misma donación',     NULL);

-- ----------------------------------------------------------------------------
-- Operaciones (Strategy con SINGLE_TABLE)
-- ----------------------------------------------------------------------------
INSERT INTO operacion
    (id_operacion, progreso_objetivo, dtype, valor_esperado, cantidad_esperada,
     cant_valores_distintos)
VALUES
    (@op_primera,     1, 'CantidadCoincidencias', '"ENTREGADO"', NULL, NULL),
    (@op_racha,       3, 'CantidadCoincidencias', '"ENTREGADO"', NULL, NULL),
    (@op_multirrubro, 3, 'ValoresDistintos',      NULL,          NULL, 3),
    (@op_gran_donante, 1, 'SuperaCantidad',       NULL,          10,   NULL);

-- ----------------------------------------------------------------------------
-- Reglas y constancias
-- ----------------------------------------------------------------------------
INSERT INTO regla_constancia (id, cantidad, unidad_tiempo) VALUES
    (@const_racha, 1, 'MONTHS');

INSERT INTO regla (id_regla, constancia_id, atributo, operacion_id) VALUES
    (@reg_primera,     NULL,         'ESTADO',          @op_primera),
    (@reg_racha,       @const_racha, 'FECHA',           @op_racha),
    (@reg_multirrubro, NULL,         'CATEGORIA',       @op_multirrubro),
    (@reg_gran_donante, NULL,        'CANTIDAD_BIENES', @op_gran_donante);

-- ----------------------------------------------------------------------------
-- Misiones
-- ----------------------------------------------------------------------------
INSERT INTO mision
    (id_mision, id_admin, nombre_mision, descripcion, insignia_objetivo_id, regla_id)
VALUES
    (@mis_primera,     @admin_id, 'Primera donación', 'Realizá tu primera donación entregada',
     @ins_primera,     @reg_primera),
    (@mis_racha,       @admin_id, 'Racha de 3 meses', 'Doná durante 3 meses consecutivos',
     @ins_racha,       @reg_racha),
    (@mis_multirrubro, @admin_id, 'Completitud',      'Doná en 3 categorías distintas',
     @ins_multirrubro, @reg_multirrubro),
    (@mis_gran_donante, @admin_id, 'Hábil Donador',    'Superá los 10 bienes en una donación',
     @ins_gran_donante, @reg_gran_donante);

-- ----------------------------------------------------------------------------
-- Categorias y secuencia de misiones
-- ----------------------------------------------------------------------------
INSERT INTO categoria (id_categoria, id_admin, nombre, posicion_secuencia, version) VALUES
    (@cat_colaborador,  @admin_id, 'Colaborador',  1, 0),
    (@cat_sostenedor,   @admin_id, 'Sostenedor',   2, 0),
    (@cat_transformador, @admin_id, 'Transformador', 3, 0);

INSERT INTO categoria_mision (id, categoria_id, mision_id, posicion) VALUES
    (UUID_TO_BIN('7a000000-0000-4000-8000-000000000001'), @cat_colaborador,  @mis_primera,    1),
    (UUID_TO_BIN('7a000000-0000-4000-8000-000000000002'), @cat_colaborador,  @mis_racha,      2),
    (UUID_TO_BIN('7a000000-0000-4000-8000-000000000003'), @cat_sostenedor,   @mis_multirrubro, 1),
    (UUID_TO_BIN('7a000000-0000-4000-8000-000000000004'), @cat_transformador, @mis_gran_donante, 1);

-- ----------------------------------------------------------------------------
-- Progreso de cada donante
-- ----------------------------------------------------------------------------
INSERT INTO progreso_mision (id, mision_id_mision, progreso) VALUES
    (UUID_TO_BIN('8a000000-0000-4000-8000-000000000001'), @mis_primera,    1),
    (@prog_arcos,                                        @mis_multirrubro, 1),
    (@prog_ana,                                          @mis_racha,       1);

INSERT INTO valor_observado (progreso_mision_id, valor) VALUES
    (@prog_arcos, 'Mobiliario'),
    (@prog_arcos, 'Alimentos');

-- ----------------------------------------------------------------------------
-- Perfiles
-- ----------------------------------------------------------------------------
INSERT INTO perfil
    (id_usuario, version, nombre_usuario, activo, categoria_id, progreso_mision_actual_id)
VALUES
    (@perfil_ana,   0, 'Ana Pérez',            1, @cat_colaborador, @prog_ana),
    (@perfil_arcos, 0, 'Arcos Plateados S.A.', 1, @cat_sostenedor,  @prog_arcos);

INSERT INTO insignia_obtenida (id, perfil_id, insignia_id, fecha_obtencion) VALUES
    (UUID_TO_BIN('9a000000-0000-4000-8000-000000000001'), @perfil_ana,   @ins_primera, '2026-11-20 12:05:00'),
    (UUID_TO_BIN('9a000000-0000-4000-8000-000000000002'), @perfil_arcos, @ins_primera, '2026-11-15 10:35:00');

-- ----------------------------------------------------------------------------
-- Impacto de donaciones entregadas (idempotente por id_donacion)
-- ----------------------------------------------------------------------------
INSERT INTO impacto_donacion
    (id_donacion, id_usuario, fecha_entrega, cantidad_bienes, sub_categoria, categoria,
     entidad_beneficiaria, estado, hizo_progresar_mision, id_mision, complet_mision)
VALUES
    (UUID_TO_BIN('d2000000-0000-4000-8000-000000000001'), @perfil_arcos, '2026-11-15 10:30:00',
     30, 'Sillas', 'Mobiliario', 'Escuela Rural N°10', 'ENTREGADO', 1, @mis_primera, 1),
    (UUID_TO_BIN('d2000000-0000-4000-8000-000000000007'), @perfil_ana, '2026-11-20 12:00:00',
     10, 'Arroz', 'Alimentos', 'Comedor Escobar Sonrisas', 'ENTREGADO', 1, @mis_primera, 1);

-- ----------------------------------------------------------------------------
-- Ranking mensual de noviembre 2026
-- periodo = YearMonth.of(2026, 11) serializado por Hibernate (VARBINARY)
-- ----------------------------------------------------------------------------
INSERT INTO ranking_mensual (id_ranking, periodo) VALUES
    (@ranking_mes,
     0xaced00057372000d6a6176612e74696d652e536572955d84ba1b2248b20c0000787077060c000007ea0b78);

INSERT INTO ranking
    (id, ranking_mensual_id, id_usuario, nombre_usuario, puesto, misiones_cumplidas)
VALUES
    (UUID_TO_BIN('ab000000-0000-4000-8000-000000000001'), @ranking_mes, @perfil_ana,
     'Ana Pérez', 1, 2),
    (UUID_TO_BIN('ab000000-0000-4000-8000-000000000002'), @ranking_mes, @perfil_arcos,
     'Arcos Plateados S.A.', 2, 1);

-- ----------------------------------------------------------------------------
-- Outboxes de ejemplo
-- ----------------------------------------------------------------------------
INSERT INTO notificacion_pendiente
    (id, id_solicitud, medio_de_contacto, direccion_de_contacto, cuerpo_mensaje,
     asunto_mensaje, fecha_creacion, proximo_intento, lease_hasta, intentos,
     ultimo_error, descartada)
VALUES
    (UUID_TO_BIN('ac000000-0000-4000-8000-000000000001'), 'sol-100', 'EMAIL',
     'ana.perez@mail.com', 'Obtuviste la insignia Primer Paso.', '¡Nueva insignia!',
     '2026-11-20 12:05:30', '2026-11-20 12:05:30', NULL, 0, NULL, 0);

INSERT INTO publicacion_pendiente_n8n
    (id, prompt, mensaje, red_social, nombre_usuario, id_usuario, id_insignia,
     fecha_creacion, proximo_intento, lease_hasta, intentos, ultimo_error, descartada)
VALUES
    (UUID_TO_BIN('ad000000-0000-4000-8000-000000000001'),
     'Generá una imagen festiva para la insignia Primer Paso de Ana Pérez.',
     'Ana Pérez obtuvo la insignia Primer Paso en DonaTrack.',
     'instagram', 'Ana Pérez', @perfil_ana, @ins_primera,
     '2026-11-20 12:05:30', '2026-11-20 12:05:30', NULL, 0, NULL, 0);

-- ----------------------------------------------------------------------------
-- Verificacion rapida
-- ----------------------------------------------------------------------------
SELECT 'perfiles' AS entidad, COUNT(*) AS filas FROM perfil
UNION ALL SELECT 'misiones', COUNT(*) FROM mision
UNION ALL SELECT 'insignias', COUNT(*) FROM insignia
UNION ALL SELECT 'impactos', COUNT(*) FROM impacto_donacion
UNION ALL SELECT 'rankings', COUNT(*) FROM ranking;
