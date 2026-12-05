# infra 1 — Back + observabilidad (144.33.2.80)

- **donaciones-service** (:8084, gRPC :9091 plain) con su **MySQL local**
  (`donaciones_db`, `mysql-infra1`, bind `10.0.0.83:3306` para Grafana por VCN).
- **logisticas-service** (:8086, gRPC :9090 plain).
- **obs-core**: Prometheus (+ `rabbitmq-exporter` :9419 contra CloudAMQP),
  Loki, Tempo, Alloy, Alertmanager, node-exporter.

## Notas

- El `DB_URL` de donaciones apunta a `jdbc:mysql://mysql-infra1:3306/donaciones_db`.
  El MySQL de Azure queda solo con `incentivos_db` y `notificaciones`.
- La root password del MySQL local vive en `deploy/infra1/.env` (ver `env.example`).
- Backup: `mysqldump ... donaciones_db | gzip > backup-donaciones-infra1-<fecha>.sql.gz`.
- El exporter de Rabbit usa `rabbitmq-exporter.env` (management API de CloudAMQP).
