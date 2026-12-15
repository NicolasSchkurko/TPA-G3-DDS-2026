#!/usr/bin/env bash
# Deploy idempotente de vm1-infra.
#
# Regla de oro: el repo provee CÓDIGO; la VM guarda su CONFIG (.env, override).
# Por eso el rsync excluye .env y docker-compose.override.yml: si no, un deploy
# pisa las IPs privadas del VCN y el sitio se cae (hairpin de IP pública).
set -euo pipefail

HOST="${HOST:-ubuntu@134.65.30.226}"
KEY="${KEY:-$HOME/.ssh/oracle_tpa_new}"
DIR="/home/ubuntu/tpa-app"

# 1) Código (excluyendo config de despliegue y artefactos)
rsync -az --delete \
  --exclude '.git' --exclude 'target' --exclude 'node_modules' --exclude '.idea' \
  --exclude '.env' --exclude '.env.local' --exclude 'docker-compose.override.yml' \
  --exclude 'certs/grpc-dev' \
  -e "ssh -o BatchMode=yes -o IdentitiesOnly=yes -i $KEY" ./ "$HOST:$DIR/"

# 2) Config idempotente del host (VCN sin hairpin a IP pública propia)
ssh -o BatchMode=yes -o IdentitiesOnly=yes -i "$KEY" "$HOST" 'bash -s' <<'REMOTE'
set -euo pipefail
cd /home/ubuntu/tpa-app

# Los certs gRPC no se versionan y el rsync los excluye para no borrarlos.
if [ ! -f certs/grpc-dev/ca.crt ]; then
  echo "Faltan los certs gRPC en vm1 (certs/grpc-dev). Copialos o regenerálos antes de desplegar." >&2
  exit 1
fi

if grep -q '^FRONT_DOMAIN=' .env; then
  sed -i 's|^FRONT_DOMAIN=.*|FRONT_DOMAIN=tpa.donatrk.duckdns.org|' .env
else
  printf 'FRONT_DOMAIN=tpa.donatrk.duckdns.org\n' >> .env
fi
if grep -q '^FRONT_PUBLIC_URL=' .env; then
  sed -i 's|^FRONT_PUBLIC_URL=.*|FRONT_PUBLIC_URL=https://tpa.donatrk.duckdns.org|' .env
else
  printf 'FRONT_PUBLIC_URL=https://tpa.donatrk.duckdns.org\n' >> .env
fi
# P4: password del admin de la consola Keycloak (se genera una vez por host).
grep -q '^KC_ADMIN_PASSWORD=' .env || printf 'KC_ADMIN_PASSWORD=%s\n' "$(openssl rand -hex 16)" >> .env

FRONT_PUBLIC_URL="$(grep '^FRONT_PUBLIC_URL=' .env | cut -d= -f2- | tr -d '\r')"
FRONT_PUBLIC_URL="${FRONT_PUBLIC_URL:-https://tpa.donatrk.duckdns.org}"

# P4: Keycloak vive en vm1 (issuer/browser -> dominio publico nuevo;
# llamadas de backend -> keycloak:8080 por la red del compose, sin hairpin).
sed -i -E 's#https://auth\.(144\.33\.2\.80|134\.65\.30\.226)\.nip\.io#https://auth.donatrk.duckdns.org#g' front-service/.env
# "Back to DonaTrack" de la consola Keycloak: al perfil, no al mapa del donante.
grep -q '^KEYCLOAK_ACCOUNT_RETURN_URI=' front-service/.env || \
  printf 'KEYCLOAK_ACCOUNT_RETURN_URI=%s/perfil\n' "$FRONT_PUBLIC_URL" >> front-service/.env
sed -i "s|^KEYCLOAK_ACCOUNT_RETURN_URI=.*|KEYCLOAK_ACCOUNT_RETURN_URI=${FRONT_PUBLIC_URL}/perfil|" front-service/.env
sed -i \
  -e 's|^KEYCLOAK_ISSUER_URI=.*|KEYCLOAK_ISSUER_URI=https://auth.donatrk.duckdns.org/realms/ddsi|' \
  -e 's|^KEYCLOAK_AUTHORIZATION_URI=.*|KEYCLOAK_AUTHORIZATION_URI=https://auth.donatrk.duckdns.org/realms/ddsi/protocol/openid-connect/auth|' \
  -e 's|^KEYCLOAK_LOGOUT_URI=.*|KEYCLOAK_LOGOUT_URI=https://auth.donatrk.duckdns.org/realms/ddsi/protocol/openid-connect/logout|' \
  -e 's|^KEYCLOAK_TOKEN_URI=.*|KEYCLOAK_TOKEN_URI=http://keycloak:8080/realms/ddsi/protocol/openid-connect/token|' \
  -e 's|^KEYCLOAK_JWK_SET_URI=.*|KEYCLOAK_JWK_SET_URI=http://keycloak:8080/realms/ddsi/protocol/openid-connect/certs|' \
  -e 's|^KEYCLOAK_USER_INFO_URI=.*|KEYCLOAK_USER_INFO_URI=http://keycloak:8080/realms/ddsi/protocol/openid-connect/userinfo|' \
  -e 's|^KEYCLOAK_ADMIN_BASE_URI=.*|KEYCLOAK_ADMIN_BASE_URI=http://keycloak:8080/admin|' \
  front-service/.env

# P5: catbox.moe bloquea IPs de datacenter ("Invalid uploader" 412). El front
# sube a un uploader propio compatible con la misma API (deploy/uploads), pero
# por la red interna del compose: Caddy solo publica las lecturas de img.*.
grep -q '^IMAGENES_UPLOAD_URL=' front-service/.env || \
  printf 'IMAGENES_UPLOAD_URL=http://uploads:8000/upload\n' >> front-service/.env
sed -i 's|^IMAGENES_UPLOAD_URL=.*|IMAGENES_UPLOAD_URL=http://uploads:8000/upload|' front-service/.env

# Grafana (boton "Ver metricas" del panel admin). Sin esto usa localhost:3000.
grep -q '^APP_METRICAS_URL=' front-service/.env || \
  printf 'APP_METRICAS_URL=https://grafana.donatrk.duckdns.org\n' >> front-service/.env
sed -i 's|^APP_METRICAS_URL=.*|APP_METRICAS_URL=https://grafana.donatrk.duckdns.org|' front-service/.env

# Grafana usa la misma credencial ddsi_app que donaciones. La persistimos en
# .env (no versionado) para no hardcodearla en grafana.yml.
MYSQL_PW="$(grep '^DB_PASSWORD=' donaciones-service/.env | cut -d= -f2- | tr -d '\r')"
if [ -n "$MYSQL_PW" ]; then
  if grep -q '^MYSQL_PASSWORD=' .env; then
    sed -i "s|^MYSQL_PASSWORD=.*|MYSQL_PASSWORD=${MYSQL_PW}|" .env
  else
    printf 'MYSQL_PASSWORD=%s\n' "$MYSQL_PW" >> .env
  fi
fi

# Prometheus (infra 1) scrapea /actuator/prometheus por la IP privada de la VCN.
FRONT_BIND_ADDRESS="$(hostname -I | awk '{print $1}')"
grep -q '^FRONT_BIND_ADDRESS=' .env || \
  printf 'FRONT_BIND_ADDRESS=%s\n' "$FRONT_BIND_ADDRESS" >> .env
sed -i "s|^FRONT_BIND_ADDRESS=.*|FRONT_BIND_ADDRESS=${FRONT_BIND_ADDRESS}|" .env

# Logout: Keycloak debe volver a la landing publica, no a localhost.
grep -q '^KEYCLOAK_POST_LOGOUT_REDIRECT_URI=' front-service/.env || \
  printf 'KEYCLOAK_POST_LOGOUT_REDIRECT_URI=%s/\n' "$FRONT_PUBLIC_URL" >> front-service/.env
sed -i "s|^KEYCLOAK_POST_LOGOUT_REDIRECT_URI=.*|KEYCLOAK_POST_LOGOUT_REDIRECT_URI=${FRONT_PUBLIC_URL}/|" front-service/.env

# Geocoding: Georef no encuentra algunas direcciones (por ejemplo, en General San
# Martin); Nominatim queda como respaldo para que las rutas tengan coordenadas.
grep -q '^GEOCODING_NOMINATIM_ENABLED=' donaciones-service/.env || \
  printf 'GEOCODING_NOMINATIM_ENABLED=true\n' >> donaciones-service/.env
sed -i 's|^GEOCODING_NOMINATIM_ENABLED=.*|GEOCODING_NOMINATIM_ENABLED=true|' donaciones-service/.env

sed -i 's|jdbc:mysql://[0-9.]*:3306|jdbc:mysql://191.232.55.109:3306|' \
  donaciones-service/.env incentivos-service/.env notificaciones-service/.env
grep -q '^MYSQL_HOST=' .env && sed -i 's|^MYSQL_HOST=.*|MYSQL_HOST=191.232.55.109|' .env
# MySQL vive en Azure (P2). RabbitMQ está en CloudAMQP (AMQPS 5671): el host,
# vhost y SSL salen del .env de cada servicio; no pisar RABBITMQ_HOST acá.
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
    # Trazas Zipkin -> Tempo del stack de obs en infra 1 (VCN).
    - "tempo:10.0.0.83"
    # Vhosts de infra 1 resueltos por la VCN: el front pasa por su Caddy
    # (HTTP) sin salir a internet; el TLS sigue valido por SNI.
    - "donaciones.144.33.2.80.nip.io:10.0.0.83"
    - "logisticas.144.33.2.80.nip.io:10.0.0.83"

services:
  front-service:
    <<: *vm1hosts
    environment:
      # Azure queda detras de su Caddy con TLS (LE) + ACL por IP; los puertos
      # 8082/8083 ya no se exponen en el NSG.
      INCENTIVOS_URL: https://incentivos.191.232.55.109.nip.io
      NOTIFICACIONES_URL: https://notificaciones.191.232.55.109.nip.io/api
      # Regla: HTTP -> Caddy (infra 1) por VCN; gRPC -> Envoy -> 10.0.0.83.
      DONACIONES_URL: https://donaciones.144.33.2.80.nip.io
      LOGISTICAS_URL: https://logisticas.144.33.2.80.nip.io/api
      SEGURIDAD_OBSERVABILIDAD_IPS: 127.0.0.1,0:0:0:0:0:0:0:1,172.16.0.0/12,10.0.0.0/16
  donaciones-service:
    <<: *vm1hosts
    environment:
      INCENTIVOS_URL: https://incentivos.191.232.55.109.nip.io
      NOTIFICACIONES_URL: https://notificaciones.191.232.55.109.nip.io/api
      SERVICIOS_INTERNOS: incentivos-service,front-service,prometheus,caddy
      SEGURIDAD_OBSERVABILIDAD_IPS: 127.0.0.1,0:0:0:0:0:0:0:1,172.16.0.0/12,10.0.0.0/16
      # Azure corta flows TCP idle a los 4 min; reciclar el pool antes.
      SPRING_DATASOURCE_HIKARI_MAX_LIFETIME: 180000
      SPRING_DATASOURCE_HIKARI_KEEPALIVE_TIME: 60000
      SPRING_DATASOURCE_HIKARI_VALIDATION_TIMEOUT: 3000
  logisticas-service:
    <<: *vm1hosts
    environment:
      SERVICIOS_INTERNOS: front-service,prometheus,caddy
      SEGURIDAD_OBSERVABILIDAD_IPS: 127.0.0.1,0:0:0:0:0:0:0:1,172.16.0.0/12,10.0.0.0/16
  incentivos-service: *vm1hosts
  notificaciones-service: *vm1hosts
  keycloak:
    image: quay.io/keycloak/keycloak:26.8.2
    container_name: tpa-keycloak-vm1
    command: ["start-dev", "--import-realm"]
    environment:
      KC_BOOTSTRAP_ADMIN_USERNAME: admin
      KC_BOOTSTRAP_ADMIN_PASSWORD: ${KC_ADMIN_PASSWORD:?falta KC_ADMIN_PASSWORD en .env}
      KC_HOSTNAME: https://auth.donatrk.duckdns.org
      KC_PROXY_HEADERS: xforwarded
      KC_HTTP_ENABLED: "true"
      KC_SPI_THEME__LOGIN_THEME: donatrack
      KC_SPI_THEME__ACCOUNT_THEME: donatrack
      KC_SPI_THEME__ADMIN_THEME: donatrack
      KC_SPI_THEME__EMAIL_THEME: donatrack
      KC_SPI_THEME__CACHE_THEMES: "false"
      KC_SPI_THEME__CACHE_TEMPLATES: "false"
      KC_SPI_THEME__STATIC_MAX_AGE: "-1"
    volumes:
      - ./deploy/docker/keycloak/themes:/opt/keycloak/themes:ro
      - ./deploy/infra2-keycloak/realm-ddsi.json:/opt/keycloak/data/import/realm-ddsi.json:ro
      - keycloak-data:/opt/keycloak/data
    mem_limit: 1g
    restart: unless-stopped
  uploads:
    build: { context: ./deploy/uploads }
    container_name: tpa-uploads
    environment:
      PUBLIC_BASE: https://img.donatrk.duckdns.org
    volumes:
      - uploads-data:/data
    mem_limit: 64m
    restart: unless-stopped
volumes:
  keycloak-data: {}
  uploads-data: {}
EOF

# Los servicios async viven en Azure (P3): en vm1 no deben existir duplicados
# consumiendo colas/webhooks.
sudo docker compose rm -sf incentivos-service notificaciones-service >/dev/null 2>&1 || true
# --force-recreate caddy: el Caddyfile llega por bind de archivo y rsync lo
# reemplaza por inodo nuevo; sin recrear, el contenedor sigue viendo el viejo.
# Donaciones y logistica ya NO corren en vm1: viven en infra 1 (deploy/infra1).
# Los contenedores viejos quedan detenidos como rollback hasta post-demo.
# Construir el front antes de recrear: `up` sin `--build` reutiliza la imagen vieja
# y los cambios de UI/templates nunca llegan al contenedor.
sudo docker compose build front-service
sudo docker compose up -d --force-recreate caddy front-service grpc-proxy
sudo docker compose up -d keycloak uploads autoheal

# Keycloak: agregar los redirect URIs del dominio unificado (idempotente).
KC_PW="$(grep '^KC_ADMIN_PASSWORD=' .env | cut -d= -f2- | tr -d '\r')"
if [ -n "$KC_PW" ]; then
  KCADM="/opt/keycloak/bin/kcadm.sh"
  for _ in $(seq 1 30); do
    sudo docker exec tpa-keycloak-vm1 "$KCADM" config credentials \
      --server http://localhost:8080 --realm master --user admin --password "$KC_PW" >/dev/null 2>&1 && break
    sleep 2
  done
  # User profile con los atributos versionados de aceptación de términos:
  # sin esto el front no puede guardar terminosAceptados<Rol> en la cuenta.
  sudo docker cp deploy/infra2-keycloak/user-profile.json \
    tpa-keycloak-vm1:/tmp/ddsi-user-profile.json >/dev/null
  sudo docker exec tpa-keycloak-vm1 "$KCADM" update users/profile -r ddsi \
    -f /tmp/ddsi-user-profile.json >/dev/null
  sudo docker exec -u 0 tpa-keycloak-vm1 rm -f /tmp/ddsi-user-profile.json >/dev/null

  CLIENT_ID="$(sudo docker exec tpa-keycloak-vm1 "$KCADM" get clients -r ddsi \
    -q clientId=front-service --fields id --format csv --noquotes 2>/dev/null | tail -1 | tr -d '\r')"
  if [ -n "$CLIENT_ID" ]; then
    sudo docker exec tpa-keycloak-vm1 "$KCADM" update "clients/$CLIENT_ID" -r ddsi \
      -s 'redirectUris=["http://localhost:8080/login/oauth2/code/keycloak","http://localhost:8080/*","https://localhost/login/oauth2/code/keycloak","https://localhost/*","http://127.0.0.1:8080/login/oauth2/code/keycloak","http://127.0.0.1:8080/*","https://front.144.33.2.80.nip.io/login/oauth2/code/keycloak","https://front.144.33.2.80.nip.io/*","https://tpa.134.65.30.226.nip.io/login/oauth2/code/keycloak","https://tpa.134.65.30.226.nip.io/*","https://tpa.donatrk.duckdns.org/login/oauth2/code/keycloak","https://tpa.donatrk.duckdns.org/*"]' \
      -s 'webOrigins=["http://localhost:8080","https://localhost","http://127.0.0.1:8080","https://front.144.33.2.80.nip.io","https://tpa.134.65.30.226.nip.io","https://tpa.donatrk.duckdns.org"]' \
      -s 'attributes={"post.logout.redirect.uris":"https://localhost/##http://localhost:8080/##http://127.0.0.1:8080/##https://localhost/*##http://localhost:8080/*##http://127.0.0.1:8080/*##https://front.144.33.2.80.nip.io/##https://front.144.33.2.80.nip.io/*##https://tpa.134.65.30.226.nip.io/##https://tpa.134.65.30.226.nip.io/*##https://tpa.donatrk.duckdns.org/##https://tpa.donatrk.duckdns.org/*"}' >/dev/null
  fi
  GRAFANA_ID="$(sudo docker exec tpa-keycloak-vm1 "$KCADM" get clients -r ddsi \
    -q clientId=grafana --fields id --format csv --noquotes 2>/dev/null | tail -1 | tr -d '\r')"
  if [ -n "$GRAFANA_ID" ]; then
    sudo docker exec tpa-keycloak-vm1 "$KCADM" update "clients/$GRAFANA_ID" -r ddsi \
      -s 'redirectUris=["http://localhost:3000/login/generic_oauth","http://127.0.0.1:3000/login/generic_oauth","https://grafana.134.65.30.226.nip.io/login/generic_oauth","https://grafana.donatrk.duckdns.org/login/generic_oauth"]' \
      -s 'webOrigins=["http://localhost:3000","http://127.0.0.1:3000","https://grafana.134.65.30.226.nip.io","https://grafana.donatrk.duckdns.org"]' >/dev/null
  fi
fi

# Grafana corre como servicio suelto en la red del compose (deploy/vm1/grafana.yml).
sudo docker compose --env-file .env -f deploy/vm1/grafana.yml up -d
sudo docker compose ps --format '{{.Name}} {{.Status}}'
REMOTE
