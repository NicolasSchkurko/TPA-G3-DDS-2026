# Caddy y rate limiting

Caddy forma parte de `docker-compose.yml` y aplica rate limiting al trafico del front. Las rutas de autenticacion tienen un limite de 60 solicitudes/minuto; el trafico dinamico restante, 1200/minuto. Los recursos de `/css`, `/images`, `/js` y `/favicon.ico` no consumen cuota. Caddy devuelve `429` con `Retry-After` cuando se excede el limite.

En local, los valores por defecto publican `https://localhost` y reenvian a `front-service:8080`:

```bash
docker compose up --build -d
```

Para una VM, configurar en el `.env` raiz `FRONT_DOMAIN=<dominio-publico>` y `FRONT_UPSTREAM=<dns-privado-del-front>:8080`. El DNS publico debe apuntar al Caddy y los puertos 80/443 deben llegar a este contenedor; Caddy obtendra y renovara el certificado publico automaticamente. En local, Caddy usa su CA para `localhost`. Keycloak debe permitir el callback `https://<FRONT_DOMAIN>/login/oauth2/code/keycloak`; las URLs publicas del Front deben usar ese mismo origen.

`FRONT_UPSTREAM` puede conservar un nombre DNS estable aunque cambie la IP del servidor Front. Si Caddy y Front comparten el mismo proyecto Compose, dejar los valores predeterminados. Si corren en servidores distintos, publicar el puerto 8080 del Front con `FRONT_BIND_ADDRESS=0.0.0.0` y permitirlo en el firewall solo desde Caddy; si ya existe otro Caddy en la VM, liberar 80/443 antes de iniciar este contenedor.

Las zonas estan inicialmente altas para reducir falsos positivos cuando muchos usuarios comparten una IP NAT. Los limites son por IP remota; el prefijo IPv6 `/64` agrupa direcciones del mismo segmento. El estado del limitador es local al proceso Caddy; si se escalan replicas, el presupuesto agregado se multiplica.
