# Certificados gRPC de desarrollo

Son **descartables** y solo sirven para el entorno local y la demo de vm1. No
usar en producción. Si se filtraron, se regeneran: no hay que preservarlos.

Estos archivos **no se versionan**. Después de clonar el repo, ejecutá
`./certs/generate-grpc-dev-certs.sh` antes del primer `docker compose up`.
En vm1 viven en `/home/ubuntu/tpa-app/certs/grpc-dev` y el rsync de
`deploy.sh` los excluye para no borrarlos.

## Qué usa cada archivo

| Archivo | Uso |
|---|---|
| `ca.crt` | CA autofirmada que confían front, Envoy y (si corren con mTLS) los backends. |
| `grpc-proxy.crt/.key` | Certificado del listener mTLS de Envoy; SAN `grpc-proxy`. |
| `front-client.crt/.key` | Identidad de `front-service` hacia Envoy; SAN `spiffe://ddsi.local/front-service`. |
| `donaciones-server.crt/.key` | Certificado del backend de donaciones si corre con `GRPC_SECURITY=mtls`. |
| `logisticas-server.crt/.key` | Ídem logísticas. |

En local y en vm1 los backends de infra-1 corren `GRPC_SECURITY=plain`: Envoy
termina mTLS del front y hacia el backend va sin TLS dentro de la red privada.

## Regenerar todo el set

```bash
./certs/generate-grpc-dev-certs.sh
```

El script crea una CA nueva y firma todos los certificados con ella. No mezclar
certificados viejos con la CA nueva. Después de regenerar hay que recrear los
contenedores que montan los archivos (los bind mounts conservan el inodo viejo):

```bash
# Local
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml up -d --force-recreate \
  grpc-proxy front-service donaciones-service logisticas-service

# vm1 (después de copiar certs/grpc-dev)
docker compose up -d --force-recreate grpc-proxy front-service
```
