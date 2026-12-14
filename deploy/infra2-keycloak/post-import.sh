#!/usr/bin/env bash
# Parches OBLIGATORIOS después de importar realm-ddsi.json en una instancia
# Keycloak nueva (el JSON versionado no incluye redirects de la VM, roles de
# cuenta ni temas explícitos; y los client secrets del JSON pueden estar viejos).
#
# Uso: correr DENTRO de la VM donde vive Keycloak, desde ~/tpa-app:
#   bash deploy/infra2-keycloak/post-import.sh
# Requiere: tpa-keycloak-vm1 corriendo + KC_ADMIN_PASSWORD y los secretos del
# front en ~/tpa-app/.env y front-service/.env.
set -euo pipefail
cd "$(dirname "$0")/../.."   # ~/tpa-app

PW=$(grep '^KC_ADMIN_PASSWORD=' .env | cut -d= -f2)
KC="sudo docker exec tpa-keycloak-vm1 /opt/keycloak/bin/kcadm.sh"
$KC config credentials --server http://localhost:8080 --realm master --user admin --password "$PW" >/dev/null

FE=$(grep '^KEYCLOAK_CLIENT_SECRET=' front-service/.env | cut -d= -f2)
RE=$(grep '^KEYCLOAK_REGISTRATION_CLIENT_SECRET=' front-service/.env | cut -d= -f2)
FCID=$($KC get clients -r ddsi -q clientId=front-service --fields id --format json | grep -oE '[a-f0-9]{8}-[a-f0-9-]{27,}' | head -1)
RCID=$($KC get clients -r ddsi -q clientId=front-registration --fields id --format json | grep -oE '[a-f0-9]{8}-[a-f0-9-]{27,}' | head -1)
GCID=$($KC get clients -r ddsi -q clientId=grafana --fields id --format json | grep -oE '[a-f0-9]{8}-[a-f0-9-]{27,}' | head -1)

# 1) Secrets alineados con el despliegue
$KC update clients/$FCID -r ddsi -s "secret=$FE" >/dev/null
$KC update clients/$RCID -r ddsi -s "secret=$RE" >/dev/null

# 2) Redirect URIs del front (wildcard *.nip.io NO matchea en Keycloak)
$KC update clients/$FCID -r ddsi -s 'redirectUris=["https://tpa.134.65.30.226.nip.io/*","https://tpa.134.65.30.226.nip.io/login/oauth2/code/keycloak","https://localhost/*","http://localhost:8080/*","http://localhost:8080/login/oauth2/code/keycloak","https://localhost/login/oauth2/code/keycloak","http://127.0.0.1:8080/*","http://127.0.0.1:8080/login/oauth2/code/keycloak","https://front.144.33.2.80.nip.io/*","https://*.nip.io/*","https://*.duckdns.org/*"]' >/dev/null
# 3) Redirect de Grafana
$KC update clients/$GCID -r ddsi -s 'redirectUris=["http://127.0.0.1:3000/login/generic_oauth","http://localhost:3000/login/generic_oauth","https://grafana.144.33.2.80.nip.io/login/generic_oauth"]' >/dev/null

# 4) Roles de cuenta para los usuarios demo (la consola /account los exige)
for U in admin donante chofer entidad; do
  $KC add-roles -r ddsi --uusername $U --cclientid account \
    --rolename manage-account --rolename manage-account-links --rolename manage-consent \
    --rolename view-groups --rolename view-applications --rolename view-profile \
    --rolename view-consent --rolename delete-account >/dev/null 2>&1 || true
done

# 4b) Roles del service account front-registration (crear usuarios por admin API)
SACC=$($KC get clients -r ddsi -q clientId=front-registration --fields id --format json | grep -oE '[a-f0-9]{8}-[a-f0-9-]{27,}' | head -1)
SUSER=$($KC get clients/$SACC/service-account-user -r ddsi --fields id --format json | grep -oE '[a-f0-9]{8}-[a-f0-9-]{27,}' | head -1)
$KC add-roles -r ddsi --uid "$SUSER" --cclientid realm-management --rolename manage-users --rolename view-realm >/dev/null 2>&1 || true

# 4c) Perfil de usuario con los atributos versionados de aceptación de términos,
#     uno por rol (terminosAceptadosDonante, terminosAceptadosChofer, etc.) más
#     su fecha. Es idempotente: reemplaza la configuración por la misma que trae
#     realm-ddsi.json. Sin esto el front no puede guardar la aceptación.
sudo docker cp deploy/infra2-keycloak/user-profile.json \
  tpa-keycloak-vm1:/tmp/ddsi-user-profile.json >/dev/null
$KC update users/profile -r ddsi -f /tmp/ddsi-user-profile.json >/dev/null
sudo docker exec tpa-keycloak-vm1 rm -f /tmp/ddsi-user-profile.json >/dev/null

# 5) Temas explícitos (sin esto el SPA de cuentas ignora logoUrl del theme)
$KC update realms/ddsi -s loginTheme=donatrack -s accountTheme=donatrack \
  -s adminTheme=donatrack -s emailTheme=donatrack >/dev/null

echo "post-import OK"
