# deploy — infraestructura y componentes de soporte

Acá vive lo que no es servicio de dominio: proxies, identidad, automatización,
almacenamiento de imágenes y observabilidad. No participa del reactor Maven ni
de los tests de los cinco servicios Spring.

| Componente | Ruta | Qué es |
|---|---|---|
| Uploader | `deploy/uploads/` | Servicio Python de imágenes compatible con catbox; el front le sube las fotos por la red interna y el navegador las lee por `img.*` a través de Caddy. |
| Caddy | `deploy/caddy/` | TLS con Let's Encrypt, ACL, rate limit y reverse proxy HTTP. |
| Envoy | `deploy/docker/envoy/` | Proxy gRPC: mTLS/SPIFFE front→Envoy, rate limit y salida plain por la VCN. |
| Keycloak | `deploy/infra2-keycloak/` | Realm `ddsi`, temas y script de post-import. |
| n8n | `deploy/azure/n8n/` | Patch del workflow asíncrono de insignias. |
| Observabilidad | `deploy/observability/` | Prometheus, Grafana, Loki, Tempo y Alertmanager. |
| Alloy | `deploy/alloy/` | Recolección de logs de Docker hacia Loki. |
| Autoheal | `autoheal` en los compose de cada host | Watchdog de Docker: reinicia los servicios con label `autoheal=true` si falla su liveness. |
| Hosts / composes | `deploy/vm1/`, `deploy/infra1/`, `deploy/azure/`, `deploy/infra2-obs/` | vm1: presentación e identidad; infra 1: donaciones, logísticas y observabilidad; Azure: datos y async. |

## Cómo se despliega

Cada host tiene su README:

- `deploy/vm1/README.md`: presentación (Caddy, front, Keycloak, uploader, Envoy, Grafana).
- `deploy/infra1/README.md`: backend y observabilidad.
- `deploy/azure/README.md`: datos y async.
- `deploy/observability/README.md`: stack de observabilidad.

## Secretos y workflows

- Los `.env` no se versionan; cada servicio tiene su `.env.example`.
- Los workflows de n8n viven en el volumen de n8n. El repo versiona el patch y la documentación, no el workflow completo. Para reproducibilidad, exportarlos como JSON sin credenciales.
