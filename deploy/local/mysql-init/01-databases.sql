CREATE DATABASE IF NOT EXISTS donaciones_db
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS incentivos_db
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS notificaciones
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
GRANT ALL PRIVILEGES ON donaciones_db.* TO 'tpa'@'%';
GRANT ALL PRIVILEGES ON incentivos_db.* TO 'tpa'@'%';
GRANT ALL PRIVILEGES ON notificaciones.* TO 'tpa'@'%';
FLUSH PRIVILEGES;
