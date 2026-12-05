# vm1-infra — Deploy P0 (stack completo)

> RabbitMQ ya no corre en infra-2: está en CloudAMQP (AMQPS 5671). Las
> referencias a `10.0.0.83:5672` en este documento son históricas; el host,
> vhost y TLS salen del `.env` de cada servicio.

Stack completo (front + 5 servicios + grpc-proxy + caddy) en una sola VM del
VCN `vcn-tpa`, apuntando a la infraestructura existente de `infra-2`.

## Datos del host (P0)

| Dato | Valor |
|---|---|
| Instancia | `vm1-infra` (Oracle A1.Flex 2 OCPU / 12 GB, Ubuntu 24.04) |
| IP pública | `134.65.30.226` (ephemeral: persistente mientras no se detenga; reservar antes de P2/P3) |
| IP privada VCN | `10.0.0.4` |
| infra-2 privada | `10.0.0.83` (MySQL `:3306`, RabbitMQ `:5672`, Caddy `:443` para `auth`/`n8n`) |
| Dominio del front | `https://tpa.134.65.30.226.nip.io` (Caddy + Let's Encrypt) |
| Ruta en la VM | `~/tpa-app` (rsync del repo) |

## Lección clave: no hay hairpin a la IP pública propia

Desde una VM del VCN **no se puede** llegar a la IP pública de otra VM del
mismo VCN (`144.33.2.80`): MySQL/RabbitMQ por IP pública dan timeout y las
llamadas internas a `auth.*.nip.io`/`n8n.*.nip.io` fallan. Solución aplicada:

1. `DB_URL` y `RABBITMQ_HOST` de los `.env` → IP **privada** de infra-2 (`10.0.0.83`).
2. `docker-compose.override.yml` con `extra_hosts` para resolver los dominios
   `auth.144.33.2.80.nip.io` / `n8n.144.33.2.80.nip.io` a `10.0.0.83`
   (el TLS sigue válido: SNI/certificados no cambian).

## Keycloak

- El cliente `front-service` del realm `ddsi` tiene agregadas explícitamente
  `https://tpa.134.65.30.226.nip.io/*` y `.../login/oauth2/code/keycloak`.
- Ojo: el wildcard `https://*.nip.io/*` **no** matchea (Keycloak solo acepta
  comodín al final del path) — por eso hubo que agregar la URI explícita.

## Comandos

**Usar siempre el script** (idempotente; el rsync **no pisa** los `.env`/override de la VM):

```bash
./deploy/vm1/deploy.sh        # rsync de código + patches de red idempotentes + compose up -d
```

Manual (solo referencia):

```bash
ssh ubuntu@134.65.30.226 'cd ~/tpa-app && sudo docker compose ps'
for s in front:8080 incentivos:8082 notificaciones:8083 donaciones:8084 logisticas:8086; do
  n=${s%%:*}; p=${s##*:}; docker exec tpa-app-$n-service-1 curl -s http://localhost:$p/actuator/health/readiness; echo " $n"
done
```

> ⚠️ No hacer `rsync --delete` sin excluir `.env`: pisa las IPs privadas del VCN
> y el sitio vuelve a fallar por hairpin.
