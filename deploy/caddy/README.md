# Proxy local y rate limiting

El proxy opcional publica solamente `front-service` por Caddy. Usa TLS interno para `https://localhost`, limita por IP las rutas de autenticacion a 60 solicitudes/minuto y el resto del trafico dinamico a 1200 solicitudes/minuto. Los recursos de `/css`, `/images`, `/js` y `/favicon.ico` no consumen cuota. Caddy devuelve `429` con `Retry-After` cuando se excede el limite.

El proxy ahora forma parte de `docker-compose.yml`; desde Git Bash se levanta con:

```bash
docker compose up --build -d
```

Para usar la infraestructura local ignorada, agregar `-f docker-compose.local.yml`. Abrir `https://localhost`. Caddy crea y persiste su CA en el volumen `caddy-data`; el navegador debe confiar en esa CA. Si se conserva el volumen `keycloak-data`, seguir los pasos de callback HTTPS en `front-service/KEYCLOAK.md`, porque Keycloak solo importa `realm-ddsi.json` al crearse el realm.

Para una VM, establecer `FRONT_PUBLIC_URL=https://<dominio-publico>` en el `.env` de la raiz de Compose y las URLs publicas de Keycloak en `front-service/.env`. Caddy usa mapeo de puertos `80` y `443` para que el mismo overlay funcione en Docker Desktop y Linux. Si la VM ya tiene un Caddy instalado en el host, detenerlo antes de arrancar este contenedor.

Las zonas estan inicialmente altas para reducir falsos positivos cuando muchos usuarios comparten una IP NAT. Los limites son por IP remota; el prefijo IPv6 `/64` agrupa direcciones del mismo segmento. Ajustarlos con datos de uso antes del rollout.
