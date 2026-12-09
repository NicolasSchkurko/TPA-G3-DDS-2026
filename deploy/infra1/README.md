# infra 1 — backend y observabilidad (144.33.2.80)

VM Oracle del VCN `vcn-tpa` con IP privada `10.0.0.83`. Concentra los servicios
que necesitan acceso directo a su base y el stack de observabilidad.

## Qué corre acá

| Componente | Contenedor | Puerto |
|---|---|---|
| `donaciones-service` | `tpa-donaciones` | 8084 HTTP; gRPC 9091 publicado como 19091 |
| `logisticas-service` | `tpa-logisticas` | 8086 HTTP; gRPC 9090 publicado como 19090 |
| MySQL de donaciones | `tpa-mysql-infra1` | 3306, bind a `10.0.0.83` |
| Caddy | `tpa-caddy` | 80/443 para las APIs internas de donaciones/logísticas |
| Prometheus | `obs-prometheus` | 9090, bind a `10.0.0.83` |
| Alertmanager | `obs-alertmanager` | 9093, bind a `10.0.0.83` |
| Loki | `obs-loki` | 3100, bind a `10.0.0.83` |
| Tempo | `obs-tempo` | 3200 API y 9411 Zipkin, bind a `10.0.0.83` |
| Alloy | `obs-alloy` | Recolección de logs de Docker |
| node-exporter | `tpa-node-exporter` | 9100, bind a `10.0.0.83` |
| RabbitMQ exporter | `obs-rabbitmq-exporter` | 9419, solo red interna |

Grafana **no** corre acá: vive en vm1 y consulta Prometheus, Loki, Tempo y las
bases por la VCN (`deploy/vm1/grafana.yml`).

## Deploy

El código se sincroniza en `/home/ubuntu/tpa-app` y las apps se levantan con:

```bash
cd ~/tpa-app
sudo docker compose -f deploy/infra1/docker-compose.yml up -d --build
```

El Caddy interno corre desde `/opt/tpa-infra` (su `Caddyfile` se versiona en
`deploy/infra1/Caddyfile`). El stack de observabilidad se versiona en
`deploy/infra2-obs/` y en la VM se ejecuta desde `~/tpa-obs` (monta las configs
de `deploy/observability/`):

```bash
cd ~/tpa-obs
sudo docker compose up -d --build
```

Prometheus tiene **7 targets**: donaciones, logísticas, front (por la IP
privada de vm1), incentivos y notificaciones (por Caddy de Azure), node-exporter
y RabbitMQ exporter. Las reglas de alerta se copian desde
`deploy/observability/prometheus/alerts.yml`.

## Bases y mensajería

- Donaciones usa su MySQL local: `jdbc:mysql://mysql-infra1:3306/donaciones_db`.
  El MySQL de Azure queda solo con incentivos y notificaciones.
- RabbitMQ está en **CloudAMQP** (AMQPS 5671); el host, vhost y TLS salen del
  `.env` de cada servicio.
- El exporter de Rabbit consulta la management API de CloudAMQP con
  `rabbitmq-exporter.env` (ver `deploy/infra2-obs/rabbitmq-exporter.env.example`).

## Notas

- La root password del MySQL local vive en `deploy/infra1/.env` (ver
  `env.example`).
- Backup: `mysqldump ... donaciones_db | gzip > backup-donaciones-infra1-<fecha>.sql.gz`.
- Los servicios se reinician automáticamente si falla su liveness (`autoheal`).
