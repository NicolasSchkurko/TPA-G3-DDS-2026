# Caddy y rate limiting

Caddy forma parte de `docker-compose.yml` y aplica rate limiting al trafico del front. Las rutas de autenticacion tienen un limite de 60 solicitudes/minuto; el trafico dinamico restante, 1200/minuto. Los recursos de `/css`, `/images`, `/js` y `/favicon.ico` no consumen cuota. Caddy devuelve `429` con `Retry-After` cuando se excede el limite.

En local, los valores por defecto publican `https://localhost` y reenvían a
`front-service:8080`; el front también queda directo en `http://localhost:8080`:

```bash
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml up --build -d
```

Para una VM, configurar en el `.env` raiz `FRONT_DOMAIN=<dominio-publico>`, `FRONT_PUBLIC_URL=https://<dominio-publico>` y `FRONT_UPSTREAM=<dns-privado-del-front>:8080`. El DNS publico debe apuntar al Caddy y los puertos 80/443 deben llegar a este contenedor; Caddy obtendra y renovara el certificado publico automaticamente. En local, Caddy usa su CA para `localhost`. Keycloak debe permitir el callback `https://<FRONT_DOMAIN>/login/oauth2/code/keycloak`; las URLs publicas del Front deben usar ese mismo origen. `FRONT_PUBLIC_URL` es la que usan los links y el post-logout de Keycloak: por defecto `http://localhost:8080` para probar directo, y `https://localhost` si se prueba por el Caddy local.

`FRONT_UPSTREAM` puede conservar un nombre DNS estable aunque cambie la IP del servidor Front. Si Caddy y Front comparten el mismo proyecto Compose, dejar los valores predeterminados. Si corren en servidores distintos, publicar el puerto 8080 del Front con `FRONT_BIND_ADDRESS=0.0.0.0` y permitirlo en el firewall solo desde Caddy; si ya existe otro Caddy en la VM, liberar 80/443 antes de iniciar este contenedor.

## Local y VM a la vez

El Caddy de la VM y el local son independientes: el local usa `FRONT_DOMAIN=localhost` (con la CA interna de Caddy) y el de la VM el dominio publico. Para que OAuth arme bien la `redirect_uri` detras del proxy, el front corre con `SERVER_FORWARD_HEADERS_STRATEGY=framework` (ya esta en el compose); Keycloak tiene que permitir tanto `http://localhost:8080/*` como `https://localhost/*`.

`FRONT_PUBLIC_URL` decide a donde vuelven los links y el post-logout de Keycloak. Default `http://localhost:8080` (prueba directa sin Caddy); para probar por el Caddy local, `FRONT_PUBLIC_URL=https://localhost`; en la VM, `https://<FRONT_DOMAIN>`.

Este Caddy es el de vm1. Infra 1 y Azure tienen sus propios Caddyfiles para
las APIs internas: `deploy/infra1/Caddyfile` y `deploy/azure/caddy/Caddyfile`.

Las zonas estan inicialmente altas para reducir falsos positivos cuando muchos usuarios comparten una IP NAT. Los limites son por IP remota; el prefijo IPv6 `/64` agrupa direcciones del mismo segmento. El estado del limitador es local al proceso Caddy; si se escalan replicas, el presupuesto agregado se multiplica.
