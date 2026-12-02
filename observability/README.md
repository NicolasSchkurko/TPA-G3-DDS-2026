# Observabilidad

Stack self-hosted para el TPA: métricas, dashboards, alertas y (fase 3) logs
correlacionados. Corre en el mismo compose de los servicios, bajo el perfil
`observability`, así comparte la red Docker y no hay que publicar puertos.

## Qué incluye

| Componente | Rol | Puerto (solo loopback) | Memoria |
|---|---|---|---|
| Prometheus | Scrape y reglas de alerta | 9090 | 256 MB |
| Alertmanager | Agrupa y rutea alertas | 9093 | 64 MB |
| Grafana | Dashboards | 3000 | 192 MB |
| node-exporter | CPU/RAM/disco del host | 9100 | 64 MB |

Retención: 15 días o 2 GB, lo que ocurra primero. Los cinco servicios exponen
`/actuator/prometheus` (Micrometer) y `/actuator/health/{liveness,readiness}`.

## Levantarlo

```bash
# Servicios + observabilidad
docker compose --profile observability up -d --build

# Solo observabilidad (con los servicios ya corriendo)
docker compose --profile observability up -d
```

Verificación rápida:

```bash
curl -fsS http://localhost:9090/-/ready
curl -fsS http://localhost:3000/api/health
# targets UP (5 servicios + node)
curl -fsS 'http://localhost:9090/api/v1/targets?state=active' | jq -r '.data.activeTargets[] | "\(.labels.job) \(.labels.instance) \(.health)"'
```

Grafana: `http://localhost:3000` (por defecto `admin` / `admin`; cambiar
`GRAFANA_ADMIN_PASSWORD`). El dashboard **TPA - Vista general** se provisiona solo.

### SSO con Keycloak

Grafana acepta login con Keycloak (cliente OIDC `grafana` del realm `ddsi`).
No crea usuarios de antemano: los aprovisiona la primera vez que cada persona
entra con **Sign in with Keycloak**. El rol `ADMIN` de Keycloak se mapea a
`Admin` de Grafana; los demás roles son rechazados (`role_attribute_strict`).
El `admin` local sigue disponible como fallback.

Si ya tenés una instancia de Keycloak con el realm importado (por ejemplo la VM),
editar `docker/keycloak/realm-ddsi.json` no alcanza: el import solo corre con la
base vacía. Hay que crear el cliente `grafana` a mano (redirect URI
`http://localhost:3000/login/generic_oauth`, mapper de realm roles al userinfo)
o recrear el volumen de Keycloak. En la VM, además, definir en el `.env` de la
raíz las URLs públicas de `GRAFANA_OIDC_AUTH_URL` y el backchannel interno de
`GRAFANA_OIDC_TOKEN_URL`/`GRAFANA_OIDC_API_URL`.

## Acceso remoto

Grafana escucha en loopback. Para verlo desde afuera, agregar al Caddyfile de la VM:

```
grafana.144.33.2.80.nip.io {
    reverse_proxy 127.0.0.1:3000
}
```

Y bloquear los endpoints de management en el vhost público del front:

```
@actuator path /actuator/*
respond @actuator 404
```

Prometheus y Alertmanager no se publican: se consultan por SSH o desde Grafana.

## Alertas

`prometheus/alerts.yml` define las reglas; `alertmanager/alertmanager.yml` rutea:

- `equipo="app"` → webhook `POST /api/notificaciones/alerta` del servicio de
  notificaciones. Ese endpoint arma una notificación por admin, la persiste y la
  publica en Rabbit; el envío real lo hace n8n. Queda en el historial y usa los
  reintentos/DLQ existentes.
- `equipo="infra"` → hoy también va al webhook; para el mail directo, descomentar
  `infra-email` y definir `SMTP_*` en el entorno de Alertmanager.

> **Regla de bootstrapping:** las alertas de infraestructura no deberían depender
> del servicio de notificaciones. Mientras el receiver SMTP esté comentado, cubrir
> la VM con una alarma externa de OCI Monitoring (CPU/RAM/disco) que mande mail.

### Destinatarios

En `notificaciones-service/.env`:

```properties
ALERTAS_EMAILS=admin1@dominio.com,admin2@dominio.com
```

Sin esa variable el webhook responde 202 pero no encola nada (queda un warning).

### Deduplicación

La clave de la notificación es `alerta:<fingerprint>:<status>:<startsAt>`. Un mismo
episodio genera un solo mail por admin aunque Alertmanager repita el webhook; si la
alerta se resuelve y vuelve a dispararse, `startsAt` cambia y se notifica de nuevo.

## Sumar Rabbit, MySQL y n8n (fase 2)

Están comentados en `prometheus/prometheus.yml` porque dependen del compose de
infraestructura, que hoy vive en la VM (`~/tpa`) y no está versionado. Al moverlo
al repo:

- Rabbit: `rabbitmq-plugins enable rabbitmq_prometheus` (puerto 15692) y agregar el job.
- MySQL: `mysqld-exporter` con un usuario `exporter` (`PROCESS`, `REPLICATION CLIENT`, `SELECT`).
- n8n: `N8N_METRICS=true` y scrape de `/metrics` (5678).

## Logs (fase 3)

Pendiente: Alloy → Loki, con `logging.pattern.correlation` ya emitiendo
`[servicio] [requestId]` en cada línea. El `requestId` viaja por HTTP
(`RequestIdInterceptor`) y por Rabbit (advice en los listeners) cuando se complete
esa fase.

## Troubleshooting

- Target DOWN: verificar que el servicio esté `healthy` y que su hostname esté en
  `SERVICIOS_INTERNOS` (el ACL de los backends protege `/actuator/prometheus`).
- Grafana sin datos: revisar que Prometheus tenga el datasource `prometheus` (uid).
- Alertmanager no notifica: `docker compose logs alertmanager` y probar el webhook a mano:

```bash
curl -X POST http://localhost:8083/api/notificaciones/alerta \
  -H 'Content-Type: application/json' \
  -d '{"status":"firing","alerts":[{"status":"firing","fingerprint":"test","startsAt":"2026-11-29T10:00:00Z","labels":{"alertname":"Prueba","application":"demo","severity":"info"},"annotations":{"summary":"prueba","description":"prueba"}}]}'
```
