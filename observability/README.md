# Observabilidad

Stack self-hosted: Prometheus, Alertmanager, Grafana, node-exporter, Loki + Alloy (logs) y
Zipkin (trazas).

## Levantarlo

```bash
docker compose --profile observability up -d --build
```

| Servicio | URL local |
|---|---|
| Grafana | http://localhost:3000 (admin/admin; SSO "DonaTrack") |
| Prometheus | http://localhost:9090 |
| Alertmanager | http://localhost:9093 |
| Zipkin | http://localhost:9411 |
| Loki | http://localhost:3100 |

## Dashboards

- **TPA - Vista general**: servicios, requests, 5xx, latencia, logs y alertas.
- **TPA - Métricas de negocio**: contadores de dominio de los servicios.
- **TPA - Trazas**: p95 por hop (métricas cliente), p95 servidor con exemplars y traza por ID
  (Zipkin). Los exemplars de las métricas abren la traza; el traceId sale de los logs.

## Alertas

`prometheus/alerts.yml` define las reglas; `alertmanager/alertmanager.yml` rutea:

- `equipo=app` → webhook a `notificaciones-service` (cola → n8n → mail).
- `equipo=infra` → mail directo (SMTP en el `.env` raíz).

`ServicioCaido` usa `for: 10m` para no alertar por rebuilds. Grafana muestra las reglas de
Prometheus y el Alertmanager externo.

## Logs

Alloy lee los logs de Docker, agrega `job=docker`, `servicio` y `nivel`, y los manda a Loki.
Los servicios loguean `[servicio] [requestId] [traceId/spanId]`.

## Trazas

Micrometer Tracing (Brave) + Zipkin, propagación B3, sampling 100%. HTTP, Rabbit y gRPC
instrumentados. Búsqueda por servicio en `http://localhost:9411`.

## Troubleshooting

- Target DOWN: servicio `healthy` y hostname en `SERVICIOS_INTERNOS`.
- Sin trazas: `ZIPKIN_URL` (default `http://zipkin:9411/api/v2/spans`).
- Sin logs: `docker compose logs alloy loki`.
