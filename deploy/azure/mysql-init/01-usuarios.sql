-- Usuario dedicado para las aplicaciones (mismas bases/credenciales que el resto).
-- NOTA: reemplazar DB_PASSWORD por la real al desplegar (no versionar secretos).
CREATE DATABASE IF NOT EXISTS donaciones_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS incentivos_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS notificaciones CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'ddsi_app'@'%' IDENTIFIED BY 'DB_PASSWORD';
GRANT ALL PRIVILEGES ON donaciones_db.* TO 'ddsi_app'@'%';
GRANT ALL PRIVILEGES ON incentivos_db.* TO 'ddsi_app'@'%';
GRANT ALL PRIVILEGES ON notificaciones.* TO 'ddsi_app'@'%';
FLUSH PRIVILEGES;
