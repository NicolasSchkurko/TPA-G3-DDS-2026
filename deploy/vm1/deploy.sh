#!/usr/bin/env bash
# Deploy idempotente de vm1-infra.
#
# Regla de oro: el repo provee CÓDIGO; la VM guarda su CONFIG (.env, override).
# Por eso el rsync excluye .env y docker-compose.override.yml: si no, un deploy
# pisa las IPs privadas del VCN y el sitio se cae (hairpin de IP pública).
set -euo pipefail

HOST="${HOST:-ubuntu@134.65.51.41}"
KEY="${KEY:-$HOME/.ssh/oracle_tpa_new}"
DIR="/home/ubuntu/tpa-app"

# 1) Código (excluyendo config de despliegue y artefactos)
rsync -az --delete \
  --exclude '.git' --exclude 'target' --exclude 'node_modules' --exclude '.idea' \
  --exclude '.env' --exclude 'docker-compose.override.yml' \
  -e "ssh -o BatchMode=yes -o IdentitiesOnly=yes -i $KEY" ./ "$HOST:$DIR/"

# 2) Config idempotente del host (VCN sin hairpin a IP pública propia)
ssh -o BatchMode=yes -o IdentitiesOnly=yes -i "$KEY" "$HOST" 'bash -s' <<'REMOTE'
set -euo pipefail
cd /home/ubuntu/tpa-app

grep -q '^FRONT_DOMAIN=' .env || \
  printf 'FRONT_DOMAIN=tpa.134.65.51.41.nip.io\nFRONT_PUBLIC_URL=https://tpa.134.65.51.41.nip.io\n' >> .env

sed -i 's|jdbc:mysql://[0-9.]*:3306|jdbc:mysql://191.232.55.109:3306|' \
  donaciones-service/.env incentivos-service/.env notificaciones-service/.env
grep -q '^MYSQL_HOST=' .env && sed -i 's|^MYSQL_HOST=.*|MYSQL_HOST=191.232.55.109|' .env
# MySQL vive en Azure (P2); RabbitMQ sigue en infra-2 (10.0.0.83).
sed -i 's|^RABBITMQ_HOST=.*|RABBITMQ_HOST=191.232.55.109|' \
  front-service/.env donaciones-service/.env incentivos-service/.env \
  notificaciones-service/.env logisticas-service/.env
sed -i 's|^CLIENTES_HTTP_READ_TIMEOUT_MS=.*|CLIENTES_HTTP_READ_TIMEOUT_MS=180000|' \
  incentivos-service/.env
# Invariante del outbox n8n: read-timeout (180 s) < lease (300 s). El workflow de
# n8n procesa imágenes con IA en un servidor externo y puede tardar minutos; el
# lease evita reclamar la publicación mientras el POST sigue en vuelo.

cat > docker-compose.override.yml <<'EOF'
x-vm1-hosts: &vm1hosts
  extra_hosts:
    - "auth.144.33.2.80.nip.io:10.0.0.83"
    - "n8n.144.33.2.80.nip.io:10.0.0.83"

services:
  front-service:
    <<: *vm1hosts
    environment:
      INCENTIVOS_URL: http://191.232.55.109:8082
      NOTIFICACIONES_URL: http://191.232.55.109:8083/api
      SEGURIDAD_OBSERVABILIDAD_IPS: 127.0.0.1,0:0:0:0:0:0:0:1,172.16.0.0/12,10.0.0.0/16
  donaciones-service:
    <<: *vm1hosts
    environment:
      INCENTIVOS_URL: http://191.232.55.109:8082
      NOTIFICACIONES_URL: http://191.232.55.109:8083/api
      SERVICIOS_INTERNOS: incentivos-service,front-service,prometheus,caddy
      SEGURIDAD_OBSERVABILIDAD_IPS: 127.0.0.1,0:0:0:0:0:0:0:1,172.16.0.0/12,10.0.0.0/16
  logisticas-service:
    <<: *vm1hosts
    environment:
      SERVICIOS_INTERNOS: front-service,prometheus,caddy
      SEGURIDAD_OBSERVABILIDAD_IPS: 127.0.0.1,0:0:0:0:0:0:0:1,172.16.0.0/12,10.0.0.0/16
  incentivos-service: *vm1hosts
  notificaciones-service: *vm1hosts
EOF

# Los servicios async viven en Azure (P3): en vm1 no deben existir duplicados
# consumiendo colas/webhooks.
sudo docker compose rm -sf incentivos-service notificaciones-service >/dev/null 2>&1 || true
# --force-recreate caddy: el Caddyfile llega por bind de archivo y rsync lo
# reemplaza por inodo nuevo; sin recrear, el contenedor sigue viendo el viejo.
sudo docker compose up -d --force-recreate caddy front-service donaciones-service logisticas-service grpc-proxy
sudo docker compose ps --format '{{.Name}} {{.Status}}'
REMOTE
