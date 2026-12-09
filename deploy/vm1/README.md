# vm1 — capa de presentación (front, Caddy, Keycloak, uploader y Grafana)

Host del VCN `vcn-tpa`. Acá viven la entrada pública y la identidad; los
servicios de dominio corren en infra 1 (donaciones y logísticas) y en Azure
(incentivos y notificaciones).

## Datos del host

| Dato | Valor |
|---|---|
| Instancia | `vm1-infra` (Oracle A1.Flex 2 OCPU / 12 GB, Ubuntu 24.04) |
| IP pública | `134.65.30.226` (ephemeral: si la instancia se recrea, cambia) |
| IP privada VCN | `10.0.0.4` |
| Dominio del front | `https://tpa.donatrk.duckdns.org` |
| Ruta en la VM | `~/tpa-app` (rsync del repo) |

## Qué corre acá

| Componente | Contenedor | Función |
|---|---|---|
| `front-service` | `tpa-app-front-service-1` | Interfaz web y OAuth2 contra Keycloak |
| Caddy | `tpa-app-caddy-1` | TLS, rate limit y gateway de todos los subdominios |
| Envoy | `tpa-app-grpc-proxy-1` | Proxy gRPC front → infra 1 (mTLS/SPIFFE en el front) |
| Keycloak | `tpa-keycloak-vm1` | Realm `ddsi`, temas y registro de usuarios |
| Uploader | `tpa-uploads` | Imágenes de donaciones (compatible con catbox) |
| Grafana | `tpa-grafana` | Dashboards; compose aparte (`deploy/vm1/grafana.yml`) |
| Alloy | `alloy` | Recolector de logs hacia Loki en infra 1 |
| Autoheal | `tpa-autoheal` | Reinicia contenedores con `autoheal=true` si falla el liveness |

## Dominio unificado (DuckDNS)

Todos los hostnames públicos cuelgan de `donatrk.duckdns.org` y DuckDNS los
resuelve a la IP de vm1. Caddy reparte el tráfico:

| Hostname | Destino |
|---|---|
| `tpa.donatrk.duckdns.org` | front-service local |
| `auth.donatrk.duckdns.org` | Keycloak local |
| `img.donatrk.duckdns.org` | uploader local |
| `grafana.donatrk.duckdns.org` | Grafana local |
| `donaciones.donatrk.duckdns.org` | infra 1 (`10.0.0.83:443`, TLS+SNI) |
| `logisticas.donatrk.duckdns.org` | infra 1 |
| `tempo.donatrk.duckdns.org` / `loki.donatrk.duckdns.org` | infra 1 |
| `incentivos.donatrk.duckdns.org` | Azure (TLS+SNI al vhost nip.io) |
| `notificaciones.donatrk.duckdns.org` | Azure |
| `n8n.donatrk.duckdns.org` | Azure |

El Caddyfile conserva además los vhosts `*.134.65.30.226.nip.io` como
fallback. Keycloak usa `KC_HOSTNAME=https://auth.donatrk.duckdns.org`.

## Red: no hay hairpin a la IP pública propia

Desde una VM del VCN **no se puede** llegar a la IP pública de otra VM del
mismo VCN. Las llamadas internas van por IP privada:

1. El front resuelve los vhosts de infra 1 a `10.0.0.83` con `extra_hosts`
   (`docker-compose.override.yml`, generado por el script de deploy).
2. Envoy habla gRPC contra `10.0.0.83:19091` (donaciones) y `10.0.0.83:19090`
   (logísticas) en `plain` dentro de la VCN.
3. Keycloak se consume internamente como `keycloak:8080` y el navegador por
   `auth.donatrk.duckdns.org`.

El script de deploy **no pisa** `.env` ni `docker-compose.override.yml`: son
config del host, no del repo.

## Comandos

Usar siempre el script (idempotente):

```bash
./deploy/vm1/deploy.sh
```

El script hace rsync del código, ajusta la config del host (dominio, Keycloak,
uploader, Grafana, IP privada del front), genera el override, elimina los
servicios async duplicados y recrea Caddy/front/Envoy/Keycloak/uploads.

Verificación:

```bash
ssh ubuntu@134.65.30.226 'cd ~/tpa-app && sudo docker compose ps'
ssh ubuntu@134.65.30.226 \
  'sudo docker exec tpa-app-front-service-1 curl -fsS http://localhost:8080/actuator/health/readiness'
```

> No hacer `rsync --delete` sin excluir `.env` y el override: se pierden las
> IPs privadas del VCN y el sitio vuelve a fallar por hairpin.

## Keycloak

- El cliente `front-service` del realm `ddsi` acepta los redirect URIs de
  `tpa.donatrk.duckdns.org` y de `localhost` (desarrollo).
- El cliente `grafana` acepta `grafana.donatrk.duckdns.org`.
- `deploy.sh` actualiza ambos clientes de forma idempotente con `kcadm.sh`.
