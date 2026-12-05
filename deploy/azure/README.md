# tpa-data — capa de datos + async en Azure (Brazilsouth)

VM `Standard_D2as_v4` (2 vCPU / 8 GB, IP estática `191.232.55.109`).
Corre MySQL, RabbitMQ, n8n, incentivos y notificaciones. MySQL y Rabbit son
consumidos por los servicios de vm1/infra-2 a través de la IP pública con NSG
restringido; n8n e incentivos/notificaciones se hablan por red interna.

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
# crear los .env por servicio (DB_URL a mysql:3306, RABBITMQ_HOST=rabbitmq o
# 191.232.55.109 según host, N8N_URL=http://n8n:5678/webhook/...)
cd ~/tpa-data && sudo docker compose up -d --build
```

## NSG (tpa-data-nsg) — reglas mínimas

| Puerto | Origen permitido | Para |
|---|---|---|
| 22 | * | SSH |
| 3306, 8082, 8083 | `144.33.2.80`, `134.65.51.41` | MySQL + APIs desde Oracle |
| 5672 | `144.33.2.80`, `134.65.51.41` | AMQP desde Oracle |
| 15692 | `144.33.2.80` | métricas Rabbit para Prometheus |

## Notas

- **Egress de la suscripción student: solo 80/443.** Por eso Rabbit vive acá:
  Azure no puede consumir AMQP en Oracle (ver commit P3).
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
ACL del servicio responde 403. El webhook de n8n ya no espera la imagen, así
que incentivos extiende el lease 2 h (`esperarCallback`) hasta que llegue el
callback.
