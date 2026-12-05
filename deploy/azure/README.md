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
