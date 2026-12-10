# Stack local

Desde la raíz del repositorio, levantar la aplicación completa y observabilidad:

```powershell
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml --profile observability up -d --build
```

El stack local no levanta `autoheal`: los healthchecks siguen activos, pero no hay
watchdog que reinicie contenedores durante el arranque. En cloud se mantiene. Si
venías de una versión anterior, borrá el contenedor que haya quedado:
`docker rm -f tpa-autoheal`.

Accesos locales:

- Front: <http://localhost:8080> o <https://localhost> (Caddy usa su CA local).
- Keycloak: <http://localhost:8180> — usuario/clave `admin` / `admin`.
- n8n: <http://localhost:5678>.
- RabbitMQ: <http://localhost:15672> — `tpa` / `tpa-local`.
- Grafana: <http://localhost:3000> — `admin` / `admin` por defecto; cambiar `GRAFANA_ADMIN_PASSWORD` en `.env`.
- Prometheus: <http://localhost:9090>.

Keycloak importa el realm `ddsi` al primer inicio. El usuario de demo es `admin@ddsi.local` / `admin`. Los datos persisten en volúmenes con sufijo `-local`. Para detener el stack sin borrar datos: `docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml --profile observability down`.

El tema de acceso muestra el formulario DonaTrack y agrega el botón de Google cuando hay credenciales OAuth configuradas. Para habilitarlo, completar `GOOGLE_OAUTH_CLIENT_ID` y `GOOGLE_OAUTH_CLIENT_SECRET` en el `.env.local` de la raíz y registrar en Google como URI de redirección autorizada `http://localhost:8180/realms/ddsi/broker/google/endpoint`. Luego ejecutar `docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml up -d keycloak-google-config`. Las cuentas nuevas de Google, al no tener roles, llegan a `/cuenta/roles` para completar el perfil de Donante o Entidad.

El cliente de servicio `front-registration` necesita los roles `query-users`, `view-users`, `manage-users` y `view-realm` de `realm-management` para que el front pueda consultar usuarios, consultar roles y crear cuentas en Keycloak. El realm local incluye esos permisos.

n8n queda fijado en `2.50.7`. Desde la versión 1.x, n8n recomienda actualizar primero a 2.x y revisar **Settings → Migration Report** antes de pasar a 3.x. Si ya guardaste workflows o credenciales en el volumen, exportalos o hacé un backup antes de actualizar.

La verificación de correo del front está habilitada. Los mensajes se envían al workflow de Notificaciones en n8n y salen por Gmail usando la credencial SMTP guardada en el volumen de n8n (`smtp.gmail.com`). Mailpit no forma parte de este overlay.

Al importar workflows protegidos con Header Auth, crea una credencial llamada `Webhook Header Auth (TPA)` con header `X-Webhook-Token` y valor `local-webhook-token-change-me`, y asignala a los nodos Webhook. El mismo token está configurado para ambos servicios que llaman a n8n en sus `.env.local`.

El archivo raíz `.env.local` selecciona los archivos `.env.local` de cada servicio. Así el overlay no toma los `.env` de despliegue que pueden contener hosts de Oracle. Los valores de estos archivos son solo para desarrollo; duplicá el formato con otros valores locales si necesitás cambiarlos.

Las credenciales de este overlay son solo para desarrollo local. Las bases locales inicializan `donaciones_db`, `incentivos_db` y `notificaciones`; el usuario `tpa` tiene permisos sobre esas bases.

## Ubicaciones en los mapas

Donaciones intenta geocodificar primero con Georef. Para el alta o cambio de dirección pública de una entidad, si Georef no responde el overlay local habilita Nominatim como respaldo; las coordenadas encontradas se guardan en MySQL y aparecen en los mapas. El respaldo identifica a DonaTrack, cachea las búsquedas y limita las consultas a cuatro por minuto. No envía domicilios de donantes ni lo usa el proceso periódico de backfill. Los mapas muestran la atribución a OpenStreetMap. Revisá la [política de uso de Nominatim](https://operations.osmfoundation.org/policies/nominatim/) antes de habilitarlo fuera del entorno local.
