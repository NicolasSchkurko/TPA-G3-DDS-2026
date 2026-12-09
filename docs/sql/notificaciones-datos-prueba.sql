-- ============================================================================
-- DonaTrack - Servicio de Notificaciones
-- Datos de prueba: mensajes, notificaciones en distintos estados y lecturas.
--
-- Ejecutar DESPUES de notificaciones-estructura.sql.
--
--   mysql -uroot -p < docs/sql/notificaciones-datos-prueba.sql
-- ============================================================================

USE notificaciones;
SET NAMES utf8mb4;

SET @msg_asignada  = UUID_TO_BIN('ba000000-0000-4000-8000-000000000001');
SET @msg_entregada = UUID_TO_BIN('ba000000-0000-4000-8000-000000000002');
SET @msg_insignia  = UUID_TO_BIN('ba000000-0000-4000-8000-000000000003');
SET @msg_asignada2 = UUID_TO_BIN('ba000000-0000-4000-8000-000000000004');

-- ----------------------------------------------------------------------------
-- Mensajes
-- ----------------------------------------------------------------------------
INSERT INTO mensajes (id_mensaje, asunto, cuerpo, url_mapa) VALUES
    (@msg_asignada, 'Donación asignada',
     'Tu donación fue asignada a la Escuela Rural N°10.', NULL),
    (@msg_entregada, 'Entrega confirmada',
     'La entidad confirmó la recepción de tu donación.', 'https://donatrack.local/seguimiento/abc123'),
    (@msg_insignia, '¡Nueva insignia!',
     'Obtuviste la insignia Primer Paso.', NULL),
    (@msg_asignada2, 'Donación asignada',
     'Tu donación fue asignada al Comedor Escobar Sonrisas.', NULL);

-- ----------------------------------------------------------------------------
-- Notificaciones (un estado por fila, como las organiza el repositorio)
-- ----------------------------------------------------------------------------
INSERT INTO notificaciones
    (id, id_solicitud, id_mensaje, direccion_contacto, fecha_creacion, fecha_envio,
     fecha_intento, claim_id, intentos, estado, tipo_medio_contacto)
VALUES
    (UUID_TO_BIN('bb000000-0000-4000-8000-000000000001'), 'sol-0001', @msg_asignada,
     'ana.perez@mail.com', '2026-12-09 09:00:00', NULL, NULL, NULL, 0, 'PENDIENTE', 'EMAIL'),
    (UUID_TO_BIN('bb000000-0000-4000-8000-000000000002'), 'sol-0002', @msg_entregada,
     'contacto@arcosplateados.com', '2026-12-09 10:00:00', '2026-12-09 10:00:05', NULL, NULL, 1,
     'ENVIADA', 'EMAIL'),
    (UUID_TO_BIN('bb000000-0000-4000-8000-000000000003'), 'sol-0003', @msg_insignia,
     '+54 11 5555-5555', '2026-12-09 11:00:00', NULL, NULL, NULL, 3, 'FALLIDA', 'WHATSAPP'),
    (UUID_TO_BIN('bb000000-0000-4000-8000-000000000004'), 'sol-0004', @msg_asignada2,
     '+54 11 4444-4444', '2026-12-09 11:30:00', NULL, '2026-12-09 11:30:01',
     UUID_TO_BIN('bc000000-0000-4000-8000-000000000001'), 1, 'ENVIANDO', 'WHATSAPP');

-- ----------------------------------------------------------------------------
-- Lecturas (el usuario ya vio la notificacion)
-- ----------------------------------------------------------------------------
INSERT INTO notificacion_lecturas (id, usuario_id, notificacion_id) VALUES
    (UUID_TO_BIN('bd000000-0000-4000-8000-000000000001'),
     'd0000000-0000-4000-8000-000000000002',
     UUID_TO_BIN('bb000000-0000-4000-8000-000000000002'));

-- ----------------------------------------------------------------------------
-- Verificacion rapida
-- ----------------------------------------------------------------------------
SELECT estado, COUNT(*) AS filas
FROM notificaciones
GROUP BY estado
ORDER BY estado;
