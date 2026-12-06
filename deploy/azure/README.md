# tpa-data — capa de datos + async en Azure (Brazilsouth)

> RabbitMQ vive en CloudAMQP (AMQPS 5671) y se configura en el `.env` de cada
> servicio. El broker self-hosted se retiró; el volumen `rabbit-data` se
> conserva unos días para rollback.

VM `Standard_D2as_v4` (2 vCPU / 8 GB, IP estática `191.232.55.109`).
Corre MySQL, n8n, incentivos y notificaciones. MySQL es consumido por los
servicios de vm1/infra-2 a través de la IP pública con NSG restringido; n8n e
incentivos/notificaciones se hablan por red interna.

## Deploy desde cero

```bash
# 1) código (sin pisar .env: son config del host)
rsync -az --exclude '.git' --exclude 'target' --exclude 'node_modules' \
  --exclude '.idea' --exclude '.env' -e "ssh -i ~/.ssh/oracle_tpa_new" \
  ./ ubuntu@191.232.55.109:/home/ubuntu/tpa-app/

# 2) compose + secretos (plantillas del repo)
scp deploy/azure/docker-compose.yml deploy/azure/mysql-init ubuntu@191.232.55.109:/tmp/  # ajustar
ssh ubuntu@191.232.55.109
mkdir -p ~/tpa-data/mysql-init && mv /tmp/docker-compose.yml ~/tpa-data/ \
  && mv /tmp/mysql-init/* ~/tpa-data/mysql-init/
cp /tmp/env.example ~/tpa-data/.env && nano ~/tpa-data/.env   # completar secretos
# crear los .env por servicio (DB_URL a mysql:3306, RABBITMQ_HOST al host de
# CloudAMQP con puerto 5671/vhost/SSL, N8N_URL=http://n8n:5678/webhook/...)
cd ~/tpa-data && sudo docker compose up -d --build
```

## NSG (tpa-data-nsg) — reglas mínimas

| Puerto | Origen permitido | Para |
|---|---|---|
| 22 | * | SSH |
| 80, 443 | * | Caddy: ACME (LE) + APIs con TLS |
| 3306 | `144.33.2.80`, `134.65.30.226` | MySQL desde Oracle |

Los puertos `8082/8083` ya **no** se exponen: incentivos y notificaciones se
consumen por `https://incentivos.191.232.55.109.nip.io` y
`https://notificaciones.191.232.55.109.nip.io` (Caddy con ACL por IP:
solo vm1, infra-2 y rangos internos, + rate limit de borde).

## Notas

- **Egress de la suscripción student: solo 80/443.** RabbitMQ ya no vive acá:
  está en CloudAMQP y se consume por AMQPS 5671 (egress verificado desde esta
  VM). Los puertos 5672/15692 del NSG ya no son necesarios.
- n8n: la UI se accede por túnel `ssh -L 5678:127.0.0.1:5678 ubuntu@191.232.55.109`;
  los webhooks son internos (nunca públicos).
- El volumen `tpa-n8n-data` se migró desde infra-2 con workflows y credenciales
  (tar del volumen). n8n viejo quedó detenido como standby.

## Publicación de insignias asíncrona (P6)

El workflow "aihorde con loop..." genera la imagen con AI Horde, la sube a R2 y
avisa el resultado a incentivos. Para no bloquear el outbox durante minutos:

1. `Webhook2` responde con `responseMode: onReceived` (200 inmediato) y sigue
   procesando en segundo plano.
2. Al terminar, el nodo `Callback incentivos` hace
   `POST http://incentivos-service:8082/api/publicaciones/{outboxId}/resultado`
   con `{"exito": true, "urlImagen": "..."}`. Si AI Horde falla, incentivos
   reintenta por lease (no se pierde la publicación).

Aplicar el patch (con n8n detenido, ver cabecera del script):

```bash
python3 deploy/azure/n8n/patch-workflow-async.py /tmp/n8n.sqlite
```

El callback entra por la red interna de Docker: `incentivos-service` debe tener
`n8n` en `SERVICIOS_INTERNOS` (ya incluido en `docker-compose.yml`). Sin eso el
ACL del servicio responde 403.

## Token de webhooks n8n (defensa en profundidad)

Ambos webhooks (`/webhook/incentivos`, `/webhook/notificaciones`) exigen el
header `X-Webhook-Token` (credencial n8n `Header Auth`, tipo `httpHeaderAuth`).
Los clientes lo envían desde `N8N_WEBHOOK_TOKEN` (`.env` de incentivos y de
notificaciones). Sin header, n8n responde 403; con un valor válido, ejecuta.

Para regenerar el token: actualizar `N8N_WEBHOOK_TOKEN` en ambos `.env`, y
reimportar la credencial con n8n detenido:

```bash
sudo docker stop tpa-n8n
sudo docker run --rm -v tpa-n8n-data:/home/node/.n8n \
  -v /tmp/webhook-header-auth.json:/tmp/cred.json:ro \
  n8nio/n8n:latest import:credentials --input=/tmp/cred.json
# asegurar shared_credentials (project del workflow) si el import no lo crea
sudo docker start tpa-n8n
```

**Ojo**: no copiar/restaurar `database.sqlite` sin su `-wal` cuando n8n estuvo
escribiendo; el share de la credencial vive ahí y sin él n8n borra la
credencial huérfana y los webhooks devuelven 500 "No authentication data". El webhook de n8n ya no espera la imagen, así
que incentivos extiende el lease 2 h (`esperarCallback`) hasta que llegue el
callback.

## UI de n8n publica

`https://n8n.191.232.55.109.nip.io` (TLS via Caddy, login propio de n8n).
Owner: `schkurkonicolas@gmail.com`. Workflows y credenciales viven en el
volumen `tpa-n8n-data`. Los webhooks siguen siendo internos
(`http://n8n:5678/webhook/...`) y exigen `X-Webhook-Token`.

Si se pierde la password del owner:

```bash
sudo docker exec tpa-n8n n8n user-management:reset
```

Vuelve a mostrar el setup del owner; workflows/credenciales se conservan.
Recomendado: password fuerte + 2FA. Para una capa extra se puede agregar
Basic Auth o una allowlist de IPs en el vhost de Caddy.
