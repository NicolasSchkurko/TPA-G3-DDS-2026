-- ============================================================================
-- DonaTrack - Servicio de Donaciones
-- Datos de prueba consistentes con los ejemplos del enunciado.
--
-- Ejecutar DESPUES de donaciones-estructura.sql.
--
--   mysql -uroot -p < docs/sql/donaciones-datos-prueba.sql
--
-- Los UUID se fijan para que los seeds de incentivos, notificaciones y logistica
-- puedan referenciar las mismas donaciones y donantes.
-- ============================================================================

USE donaciones_db;
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- IDs de referencia
-- ----------------------------------------------------------------------------
SET @pais_ar        = UUID_TO_BIN('f0000000-0000-4000-8000-000000000001');
SET @prov_ba        = UUID_TO_BIN('f0000000-0000-4000-8000-000000000002');
SET @ciudad_caba    = UUID_TO_BIN('f0000000-0000-4000-8000-000000000003');
SET @ciudad_pilar   = UUID_TO_BIN('f0000000-0000-4000-8000-000000000004');
SET @ciudad_escobar = UUID_TO_BIN('f0000000-0000-4000-8000-000000000005');

SET @dir_arcos    = UUID_TO_BIN('d1000000-0000-4000-8000-000000000001');
SET @dir_escuela  = UUID_TO_BIN('d1000000-0000-4000-8000-000000000002');
SET @dir_comedor  = UUID_TO_BIN('d1000000-0000-4000-8000-000000000003');
SET @dir_deposito = UUID_TO_BIN('d1000000-0000-4000-8000-000000000004');

SET @cat_alimentos  = UUID_TO_BIN('c0000000-0000-4000-8000-000000000001');
SET @cat_mobiliario = UUID_TO_BIN('c0000000-0000-4000-8000-000000000002');
SET @cat_vestimenta = UUID_TO_BIN('c0000000-0000-4000-8000-000000000003');

SET @sub_fideos    = UUID_TO_BIN('c1000000-0000-4000-8000-000000000001');
SET @sub_arroz     = UUID_TO_BIN('c1000000-0000-4000-8000-000000000002');
SET @sub_tomate    = UUID_TO_BIN('c1000000-0000-4000-8000-000000000003');
SET @sub_sillas    = UUID_TO_BIN('c1000000-0000-4000-8000-000000000011');
SET @sub_mesas     = UUID_TO_BIN('c1000000-0000-4000-8000-000000000012');
SET @sub_bancos    = UUID_TO_BIN('c1000000-0000-4000-8000-000000000013');
SET @sub_camperas  = UUID_TO_BIN('c1000000-0000-4000-8000-000000000021');

SET @medios_ana     = UUID_TO_BIN('b0000000-0000-4000-8000-000000000001');
SET @medios_arcos   = UUID_TO_BIN('b0000000-0000-4000-8000-000000000002');
SET @medios_carlos  = UUID_TO_BIN('b0000000-0000-4000-8000-000000000003');
SET @medios_admin   = UUID_TO_BIN('b0000000-0000-4000-8000-000000000004');
SET @medios_escuela = UUID_TO_BIN('b0000000-0000-4000-8000-000000000005');
SET @medios_comedor = UUID_TO_BIN('b0000000-0000-4000-8000-000000000006');

SET @mail_ana     = UUID_TO_BIN('b1000000-0000-4000-8000-000000000001');
SET @tel_ana      = UUID_TO_BIN('b1000000-0000-4000-8000-000000000002');
SET @mail_arcos   = UUID_TO_BIN('b1000000-0000-4000-8000-000000000003');
SET @wa_arcos     = UUID_TO_BIN('b1000000-0000-4000-8000-000000000004');
SET @mail_carlos  = UUID_TO_BIN('b1000000-0000-4000-8000-000000000005');
SET @mail_admin   = UUID_TO_BIN('b1000000-0000-4000-8000-000000000006');
SET @mail_escuela = UUID_TO_BIN('b1000000-0000-4000-8000-000000000007');
SET @mail_comedor = UUID_TO_BIN('b1000000-0000-4000-8000-000000000008');

SET @persona_ana     = UUID_TO_BIN('a0000000-0000-4000-8000-000000000001');
SET @persona_arcos   = UUID_TO_BIN('a0000000-0000-4000-8000-000000000002');
SET @persona_carlos  = UUID_TO_BIN('a0000000-0000-4000-8000-000000000003');
SET @persona_admin   = UUID_TO_BIN('a0000000-0000-4000-8000-000000000004');
SET @persona_escuela = UUID_TO_BIN('a0000000-0000-4000-8000-000000000005');
SET @persona_comedor = UUID_TO_BIN('a0000000-0000-4000-8000-000000000006');

SET @donante_ana   = UUID_TO_BIN('d0000000-0000-4000-8000-000000000001');
SET @donante_arcos = UUID_TO_BIN('d0000000-0000-4000-8000-000000000002');

SET @entidad_escuela = UUID_TO_BIN('e0000000-0000-4000-8000-000000000001');
SET @entidad_comedor = UUID_TO_BIN('e0000000-0000-4000-8000-000000000002');

SET @nec_sillas = UUID_TO_BIN('f1000000-0000-4000-8000-000000000001');
SET @nec_bancos = UUID_TO_BIN('f1000000-0000-4000-8000-000000000002');
SET @nec_fideos = UUID_TO_BIN('f1000000-0000-4000-8000-000000000003');
SET @nec_arroz  = UUID_TO_BIN('f1000000-0000-4000-8000-000000000004');

SET @form_arcos = UUID_TO_BIN('f2000000-0000-4000-8000-000000000001');
SET @form_ana   = UUID_TO_BIN('f2000000-0000-4000-8000-000000000002');

SET @don_1 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000001');
SET @don_2 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000002');
SET @don_3 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000003');
SET @don_4 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000004');
SET @don_5 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000005');
SET @don_6 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000006');
SET @don_7 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000007');
SET @don_8 = UUID_TO_BIN('d2000000-0000-4000-8000-000000000008');

SET @bien_1 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000001');
SET @bien_2 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000002');
SET @bien_3 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000003');
SET @bien_4 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000004');
SET @bien_5 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000005');
SET @bien_6 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000006');
SET @bien_7 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000007');
SET @bien_8 = UUID_TO_BIN('b2000000-0000-4000-8000-000000000008');

-- ----------------------------------------------------------------------------
-- Ubicaciones
-- ----------------------------------------------------------------------------
INSERT INTO pais (id, nombre) VALUES
    (@pais_ar, 'Argentina');

INSERT INTO provincia (id, nombre, pais_id) VALUES
    (@prov_ba, 'Buenos Aires', @pais_ar);

INSERT INTO ciudad (id, nombre, provincia_id) VALUES
    (@ciudad_caba,    'Ciudad Autónoma de Buenos Aires', @prov_ba),
    (@ciudad_pilar,   'Pilar',                          @prov_ba),
    (@ciudad_escobar, 'Escobar',                        @prov_ba);

INSERT INTO direccion
    (id, calle_uno, calle_dos, altura, piso, departamento, ciudad_id, latitud, longitud,
     ultimo_intento_geocoding, intentos_geocoding)
VALUES
    (@dir_arcos,    'Av. Corrientes', 'Esmeralda',  1234, 0, NULL, @ciudad_caba,
     -34.603700, -58.381600, NULL, 0),
    (@dir_escuela,  'Ruta 8',         'Km 45',      NULL, 0, NULL, @ciudad_pilar,
     -34.458000, -58.914000, NULL, 0),
    (@dir_comedor,  'Av. Escobar',    'Belgrano',    500, 0, NULL, @ciudad_escobar,
     -34.348000, -58.793000, NULL, 0),
    (@dir_deposito, 'Av. Medrano',    'Billinghurst', 951, 0, NULL, @ciudad_caba,
     -34.598000, -58.420000, NULL, 0);

-- ----------------------------------------------------------------------------
-- Catalogo de bienes
-- ----------------------------------------------------------------------------
INSERT INTO categoria_bien (id, nombre) VALUES
    (@cat_alimentos,  'Alimentos'),
    (@cat_mobiliario, 'Mobiliario'),
    (@cat_vestimenta, 'Vestimenta');

INSERT INTO subcategoria_bien (id, nombre, categoria_id) VALUES
    (@sub_fideos,   'Fideos secos',       @cat_alimentos),
    (@sub_arroz,    'Arroz',              @cat_alimentos),
    (@sub_tomate,   'Tomate en tetra',    @cat_alimentos),
    (@sub_sillas,   'Sillas',             @cat_mobiliario),
    (@sub_mesas,    'Mesas',              @cat_mobiliario),
    (@sub_bancos,   'Bancos',             @cat_mobiliario),
    (@sub_camperas, 'Camperas de abrigo', @cat_vestimenta);

-- ----------------------------------------------------------------------------
-- Medios de contacto
-- ----------------------------------------------------------------------------
INSERT INTO medios_de_contacto (id, medio_predeterminado_id) VALUES
    (@medios_ana,     NULL),
    (@medios_arcos,   NULL),
    (@medios_carlos,  NULL),
    (@medios_admin,   NULL),
    (@medios_escuela, NULL),
    (@medios_comedor, NULL);

INSERT INTO medio_de_contacto (id, medios_de_contacto_id) VALUES
    (@mail_ana,     @medios_ana),
    (@tel_ana,      @medios_ana),
    (@mail_arcos,   @medios_arcos),
    (@wa_arcos,     @medios_arcos),
    (@mail_carlos,  @medios_carlos),
    (@mail_admin,   @medios_admin),
    (@mail_escuela, @medios_escuela),
    (@mail_comedor, @medios_comedor);

INSERT INTO mail (id, direccion_mail) VALUES
    (@mail_ana,     'ana.perez@mail.com'),
    (@mail_arcos,   'contacto@arcosplateados.com'),
    (@mail_carlos,  'carlos.gomez@arcosplateados.com'),
    (@mail_admin,   'admin@donatrack.org'),
    (@mail_escuela, 'escuela10@mail.com'),
    (@mail_comedor, 'escobarsonrisas@mail.com');

INSERT INTO telefono (id, numero_de_telefono) VALUES
    (@tel_ana, '+54 11 5555-5555');

INSERT INTO whatsapp (id, numero_de_telefono) VALUES
    (@wa_arcos, '+54 11 4444-4444');

UPDATE medios_de_contacto SET medio_predeterminado_id = @mail_ana     WHERE id = @medios_ana;
UPDATE medios_de_contacto SET medio_predeterminado_id = @mail_arcos   WHERE id = @medios_arcos;
UPDATE medios_de_contacto SET medio_predeterminado_id = @mail_carlos  WHERE id = @medios_carlos;
UPDATE medios_de_contacto SET medio_predeterminado_id = @mail_admin   WHERE id = @medios_admin;
UPDATE medios_de_contacto SET medio_predeterminado_id = @mail_escuela WHERE id = @medios_escuela;
UPDATE medios_de_contacto SET medio_predeterminado_id = @mail_comedor WHERE id = @medios_comedor;

-- ----------------------------------------------------------------------------
-- Personas
-- ----------------------------------------------------------------------------
INSERT INTO persona (id, medios_de_contacto_id) VALUES
    (@persona_ana,     @medios_ana),
    (@persona_arcos,   @medios_arcos),
    (@persona_carlos,  @medios_carlos),
    (@persona_admin,   @medios_admin),
    (@persona_escuela, @medios_escuela),
    (@persona_comedor, @medios_comedor);

INSERT INTO humana (id, nombre, apellido, edad, numero_de_documento, genero) VALUES
    (@persona_ana,    'Ana',    'Pérez', 34, 30123456, 'MUJER'),
    (@persona_carlos, 'Carlos', 'Gómez', 41, 28765432, 'HOMBRE'),
    (@persona_admin,  'María',  'Admin', 30, 33111222, 'MUJER');

INSERT INTO juridica (id, razon_social, rubro, tipo_juridico, cuit) VALUES
    (@persona_arcos,   'Arcos Plateados S.A.',   'Alimentos', 'EMPRESA',     '30-71234567-8'),
    (@persona_escuela, 'Escuela Rural N°10',      'Educación', 'INSTITUCION', '30-70000001-2'),
    (@persona_comedor, 'Comedor Escobar Sonrisas', 'Comunidad', 'ONG',         '30-70000002-3');

INSERT INTO representante (id, humana_id, activo, juridica_id) VALUES
    (UUID_TO_BIN('a1000000-0000-4000-8000-000000000001'), @persona_carlos, 1, @persona_arcos);

-- ----------------------------------------------------------------------------
-- Donantes
-- ----------------------------------------------------------------------------
INSERT INTO donante
    (id, keycloak_sub, activo, fecha_baja, ultima_notificacion_inactividad,
     direccion_id, persona_id)
VALUES
    (@donante_ana,   'ana-perez-sub',   1, NULL, '2026-11-25', @dir_arcos,   @persona_ana),
    (@donante_arcos, 'arcos-plateados-sub', 1, NULL, NULL,     @dir_arcos,   @persona_arcos);

-- ----------------------------------------------------------------------------
-- Entidades beneficiarias
-- ----------------------------------------------------------------------------
INSERT INTO entidad_beneficiaria
    (id, keycloak_sub, activa, fecha_baja, direccion_id, juridica_id)
VALUES
    (@entidad_escuela, 'escuela-10-sub',        1, NULL, @dir_escuela, @persona_escuela),
    (@entidad_comedor, 'comedor-escobar-sub',   1, NULL, @dir_comedor, @persona_comedor);

-- ----------------------------------------------------------------------------
-- Necesidades
-- ----------------------------------------------------------------------------
INSERT INTO necesidad
    (id, activa, subcategoria_id, descripcion, cantidad_objetivo, unidad_de_medida,
     entidad_beneficiaria_id)
VALUES
    (@nec_sillas, 1, @sub_sillas, 'Reposición de 30 sillas tras la inundación de un aula', 30, 'UNIDADES',   @entidad_escuela),
    (@nec_bancos, 1, @sub_bancos, 'Reposición de 30 bancos tras la inundación de un aula', 30, 'UNIDADES',   @entidad_escuela),
    (@nec_fideos, 1, @sub_fideos, '100 paquetes de fideos por semana para el comedor',    100, 'UNIDADES',   @entidad_comedor),
    (@nec_arroz,  1, @sub_arroz,  '20 kg de arroz por semana para el comedor',             20, 'KILOGRAMOS', @entidad_comedor);

INSERT INTO necesidad_extraordinaria (id) VALUES
    (@nec_sillas),
    (@nec_bancos);

INSERT INTO necesidad_recurrente (id, plazo_en_dias) VALUES
    (@nec_fideos, 7),
    (@nec_arroz,  7);

-- ----------------------------------------------------------------------------
-- Formularios (una carga fisica puede originar varias donaciones segmentadas)
-- ----------------------------------------------------------------------------
INSERT INTO formulario (id, donante_id, fecha_realizacion) VALUES
    (@form_arcos, @donante_arcos, '2026-11-10'),
    (@form_ana,   @donante_ana,   '2026-11-18');

-- ----------------------------------------------------------------------------
-- Donaciones segmentadas (una por subcategoria / vencimiento / estado de uso)
-- ----------------------------------------------------------------------------
INSERT INTO donacion
    (id, donante_id, entidad_id, necesidad_id, descripcion, estado, subcategoria_id, fecha_entrega)
VALUES
    (@don_1, @donante_arcos, @entidad_escuela, @nec_sillas, '30 sillas usadas para reposición',        'ENTREGADO',          @sub_sillas, '2026-11-15'),
    (@don_2, @donante_arcos, @entidad_escuela, @nec_bancos, '30 bancos para el aula afectada',          'LISTA_PARA_ENTREGAR', @sub_bancos, NULL),
    (@don_3, @donante_arcos, @entidad_comedor, @nec_fideos, '100 paquetes de fideos secos',             'EN_TRASLADO',         @sub_fideos, NULL),
    (@don_4, @donante_arcos, NULL,             NULL,        '50 tetra-packs de tomate',                   'EN_DEPOSITO',         @sub_tomate, NULL),
    (@don_5, @donante_arcos, NULL,             NULL,        '6 sillas usadas de la mudanza',              'EN_DEPOSITO',         @sub_sillas, NULL),
    (@don_6, @donante_arcos, @entidad_comedor, NULL,        '2 camperas de abrigo usadas',                'ENTREGA_FALLIDA',     @sub_camperas, NULL),
    (@don_7, @donante_ana,   @entidad_comedor, @nec_arroz,  '10 kg de arroz',                             'ENTREGADO',           @sub_arroz, '2026-11-20'),
    (@don_8, @donante_ana,   NULL,             NULL,        '5 kg de arroz vencido',                      'VENCIDO',             @sub_arroz, NULL);

-- ----------------------------------------------------------------------------
-- Bienes (cada donacion segmentada tiene su propio bien)
-- ----------------------------------------------------------------------------
INSERT INTO bien
    (id, descripcion, subcategoria_id, url_foto, peso, unidad_utilizada, donacion_id, formulario_id)
VALUES
    (@bien_1, 'Sillas de plástico',        @sub_sillas,   NULL, 30, 'UNIDADES', @don_1, @form_arcos),
    (@bien_2, 'Bancos de madera',          @sub_bancos,   NULL, 30, 'UNIDADES', @don_2, @form_arcos),
    (@bien_3, 'Fideos secos de 500 g',     @sub_fideos,   NULL, 100, 'UNIDADES', @don_3, @form_arcos),
    (@bien_4, 'Tomate en tetra de 1 L',    @sub_tomate,   NULL, 50, 'UNIDADES', @don_4, @form_arcos),
    (@bien_5, 'Sillas de oficina usadas',  @sub_sillas,   NULL, 6, 'UNIDADES', @don_5, @form_arcos),
    (@bien_6, 'Camperas de abrigo usadas', @sub_camperas, NULL, 2, 'UNIDADES', @don_6, @form_arcos),
    (@bien_7, 'Arroz de 1 kg',             @sub_arroz,    NULL, 10, 'UNIDADES', @don_7, @form_ana),
    (@bien_8, 'Arroz de 1 kg vencido',     @sub_arroz,    NULL, 5, 'UNIDADES', @don_8, @form_ana);

INSERT INTO bien_con_estado (id, usado) VALUES
    (@bien_1, 1),
    (@bien_2, 0),
    (@bien_5, 1),
    (@bien_6, 1);

INSERT INTO bien_perecedero (id, fecha_vencimiento) VALUES
    (@bien_3, '2027-06-30'),
    (@bien_4, '2027-01-01'),
    (@bien_7, '2027-03-31'),
    (@bien_8, '2026-11-30');

-- ----------------------------------------------------------------------------
-- Imagenes y trazabilidad de estados
-- ----------------------------------------------------------------------------
INSERT INTO donacion_imagen (id, donacion_id, url_foto, orden) VALUES
    (UUID_TO_BIN('d3000000-0000-4000-8000-000000000001'), @don_1, 'https://donatrack.local/uploads/sillas-escuela.jpg', 1),
    (UUID_TO_BIN('d3000000-0000-4000-8000-000000000002'), @don_7, 'https://donatrack.local/uploads/arroz-comedor.jpg',  1);

INSERT INTO donacion_historial_estados (donacion_id, registro) VALUES
    (@don_1, '2026-11-10 09:00:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_1, '2026-11-11 02:00:00 | Estado: ASIGNADO | Justificación: Matchmaking de compatibilidad semántica'),
    (@don_1, '2026-11-15 10:30:00 | Estado: ENTREGADO | Justificación: Recepción confirmada por la escuela'),
    (@don_2, '2026-11-10 09:05:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_2, '2026-11-11 02:00:00 | Estado: ASIGNADO | Justificación: Matchmaking de compatibilidad semántica'),
    (@don_2, '2026-11-12 06:00:00 | Estado: LISTA_PARA_ENTREGAR | Justificación: Ruta del día siguiente planificada'),
    (@don_3, '2026-11-10 09:10:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_3, '2026-11-11 02:00:00 | Estado: ASIGNADO | Justificación: Matchmaking por sub-atendidos'),
    (@don_3, '2026-11-12 06:00:00 | Estado: LISTA_PARA_ENTREGAR | Justificación: Ruta del día siguiente planificada'),
    (@don_3, '2026-12-09 08:10:00 | Estado: EN_TRASLADO | Justificación: El chofer inició la ruta'),
    (@don_4, '2026-11-10 09:15:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_5, '2026-11-10 09:20:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_6, '2026-11-10 09:25:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_6, '2026-11-11 02:00:00 | Estado: ASIGNADO | Justificación: Matchmaking de compatibilidad semántica'),
    (@don_6, '2026-11-12 06:00:00 | Estado: LISTA_PARA_ENTREGAR | Justificación: Ruta del día siguiente planificada'),
    (@don_6, '2026-12-09 09:30:00 | Estado: ENTREGA_FALLIDA | Justificación: Tocamos timbre pero nadie respondió'),
    (@don_7, '2026-11-18 11:00:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_7, '2026-11-19 02:00:00 | Estado: ASIGNADO | Justificación: Matchmaking de compatibilidad semántica'),
    (@don_7, '2026-11-20 12:00:00 | Estado: ENTREGADO | Justificación: Recepción confirmada por el comedor'),
    (@don_8, '2026-11-18 11:05:00 | Estado: EN_DEPOSITO | Justificación: Creación inicial'),
    (@don_8, '2026-12-01 00:10:00 | Estado: VENCIDO | Justificación: Bien vencido antes de la entrega');

-- ----------------------------------------------------------------------------
-- Administracion
-- ----------------------------------------------------------------------------
INSERT INTO administrador
    (id, keycloak_sub, humano_id, medio_de_contacto_id, nombreamostrar)
VALUES
    (UUID_TO_BIN('ad000000-0000-4000-8000-000000000001'), 'admin-sub', @persona_admin, @mail_admin,
     'María Admin');

-- ----------------------------------------------------------------------------
-- Outbox / deduplicacion (filas de ejemplo para inspeccionar el mecanismo)
-- ----------------------------------------------------------------------------
INSERT INTO publicacion_pendiente
    (id, tipo, id_agregado, payload_json, fecha_creacion, proximo_intento, lease_hasta,
     intentos, ultimo_error)
VALUES
    (UUID_TO_BIN('ea000000-0000-4000-8000-000000000001'), 'NOTIFICACION', @don_6,
     '{"evento":"ENTREGA_FALLIDA","donacionId":"d2000000-0000-4000-8000-000000000006"}',
     '2026-12-09 09:31:00', '2026-12-09 09:31:00', NULL, 0, NULL);

INSERT INTO notificacion_incentivos_pendiente
    (id, tipo, id_usuario, payload_json, fecha_creacion, proximo_intento, lease_hasta,
     intentos, ultimo_error)
VALUES
    (UUID_TO_BIN('eb000000-0000-4000-8000-000000000001'), 'IMPACTO_DONACION', @donante_ana,
     '{"idDonacion":"d2000000-0000-4000-8000-000000000007","idUsuario":"d0000000-0000-4000-8000-000000000001"}',
     '2026-11-20 12:01:00', '2026-11-20 12:01:00', NULL, 0, NULL);

INSERT INTO eventos_logistica_procesados (id_evento, fecha_procesamiento) VALUES
    (1001, '2026-11-15 10:30:00'),
    (1002, '2026-11-20 12:00:00');

-- ----------------------------------------------------------------------------
-- Verificacion rapida
-- ----------------------------------------------------------------------------
SELECT 'donantes' AS entidad, COUNT(*) AS filas FROM donante
UNION ALL SELECT 'donaciones', COUNT(*) FROM donacion
UNION ALL SELECT 'bienes', COUNT(*) FROM bien
UNION ALL SELECT 'necesidades', COUNT(*) FROM necesidad
UNION ALL SELECT 'entidades_beneficiarias', COUNT(*) FROM entidad_beneficiaria;
