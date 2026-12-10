#!/usr/bin/env bash
set -euo pipefail

if [[ -z "${GOOGLE_OAUTH_CLIENT_ID:-}" || -z "${GOOGLE_OAUTH_CLIENT_SECRET:-}" ]]; then
  echo "Google OAuth sin configurar: se omite el proveedor Google."
  exit 0
fi

KC=/opt/keycloak/bin/kcadm.sh
"$KC" config credentials \
  --server http://keycloak:8080 \
  --realm master \
  --user "$KC_BOOTSTRAP_ADMIN_USERNAME" \
  --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" >/dev/null

provider_args=(
  -r ddsi
  -s alias=google
  -s displayName=Google
  -s providerId=google
  -s enabled=true
  -s trustEmail=true
  -s config.clientId="$GOOGLE_OAUTH_CLIENT_ID"
  -s config.clientSecret="$GOOGLE_OAUTH_CLIENT_SECRET"
  -s 'config.defaultScope=openid profile email'
)

if "$KC" get identity-provider/instances/google -r ddsi >/dev/null 2>&1; then
  "$KC" update identity-provider/instances/google "${provider_args[@]}"
  echo "Proveedor Google actualizado en el realm ddsi."
else
  "$KC" create identity-provider/instances "${provider_args[@]}"
  echo "Proveedor Google configurado en el realm ddsi."
fi
