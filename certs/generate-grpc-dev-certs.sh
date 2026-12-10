#!/usr/bin/env bash
# Regenera el set completo de certificados gRPC de desarrollo.
#
# Son descartables: solo sirven para el entorno local y la demo de vm1. No usar
# en producción. El script crea una CA nueva y firma TODOS los certificados con
# ella; no mezclar certs viejos con la CA nueva.
#
# Uso: ./certs/generate-grpc-dev-certs.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OUT="$ROOT/grpc-dev"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
DAYS="${DAYS:-825}"

mkdir -p "$OUT"

# CA autofirmada (la clave queda solo en TMP: no se versiona).
openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days "$DAYS" \
  -keyout "$TMP/ca.key" -out "$TMP/ca.crt" \
  -subj "/CN=DonaTrack gRPC Dev CA" \
  -addext "basicConstraints=critical,CA:TRUE" \
  -addext "keyUsage=critical,keyCertSign,cRLSign" >/dev/null 2>&1

cd "$TMP"

issue_server() {
  local name="$1" cn="$2" san="$3"
  openssl req -new -newkey rsa:2048 -nodes -sha256 \
    -keyout "$OUT/$name.key" -out "$TMP/$name.csr" -subj "/CN=$cn" >/dev/null 2>&1
  openssl x509 -req -in "$TMP/$name.csr" -CA "$TMP/ca.crt" -CAkey "$TMP/ca.key" \
    -CAcreateserial -days "$DAYS" -sha256 -out "$OUT/$name.crt" \
    -extfile <(printf '%s\n' \
      "basicConstraints=critical,CA:FALSE" \
      "keyUsage=critical,digitalSignature,keyEncipherment" \
      "extendedKeyUsage=serverAuth" \
      "subjectAltName=$san") >/dev/null 2>&1
}

issue_client() {
  local name="$1" cn="$2" san="$3"
  openssl req -new -newkey rsa:2048 -nodes -sha256 \
    -keyout "$OUT/$name.key" -out "$TMP/$name.csr" -subj "/CN=$cn" >/dev/null 2>&1
  openssl x509 -req -in "$TMP/$name.csr" -CA "$TMP/ca.crt" -CAkey "$TMP/ca.key" \
    -CAcreateserial -days "$DAYS" -sha256 -out "$OUT/$name.crt" \
    -extfile <(printf '%s\n' \
      "basicConstraints=critical,CA:FALSE" \
      "keyUsage=critical,digitalSignature" \
      "extendedKeyUsage=clientAuth" \
      "subjectAltName=$san") >/dev/null 2>&1
}

# Backends: solo se usan si corren con GRPC_SECURITY=mtls.
issue_server donaciones-server donaciones-service "DNS:donaciones-service,DNS:localhost"
issue_server logisticas-server logisticas-service "DNS:logisticas-service,DNS:localhost"
# Listener mTLS de Envoy (el front se conecta como grpc-proxy:19091/19090).
issue_server grpc-proxy grpc-proxy "DNS:grpc-proxy"
# Identidad de front-service que exige Envoy (SPIFFE URI).
issue_client front-client front-service "URI:spiffe://ddsi.local/front-service"

cp "$TMP/ca.crt" "$OUT/ca.crt"
chmod 644 "$OUT"/*.crt "$OUT"/*.key

echo "Certificados dev regenerados en $OUT"
openssl verify -CAfile "$OUT/ca.crt" \
  "$OUT/donaciones-server.crt" \
  "$OUT/logisticas-server.crt" \
  "$OUT/grpc-proxy.crt" \
  "$OUT/front-client.crt"
