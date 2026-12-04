# Observabilidad

Stack self-hosted: Prometheus, Alertmanager, Grafana, node-exporter, Loki + Alloy (logs) y
Tempo (trazas).

## Levantarlo

```bash
docker compose --profile observability up -d --build
```

| Servicio | URL local |
|---|---|
| Grafana | http://localhost:3000 (admin/admin; SSO "DonaTrack") |
| Prometheus | http://localhost:9090 |
| Alertmanager | http://localhost:9093 |
| Tempo | http://localhost:3200 (solo API; las trazas se ven en Grafana) |
| Loki | http://localhost:3100 |

## Dashboards

- **TPA - Vista general**: servicios, requests, 5xx, latencia, logs y alertas.
- **TPA - Métricas de negocio**: contadores de dominio de los servicios.
- **TPA - Trazas**: últimas trazas por servicio (se abren dentro de Grafana), p95 por hop y
  p95 servidor con exemplars. Los exemplars de las métricas abren la traza; el link `traceId`
  de los logs también.

## Alertas

`prometheus/alerts.yml` define las reglas; `alertmanager/alertmanager.yml` tiene dos
receivers:

- Todas las alertas (`equipo="app"` e `equipo="infra"`) → webhook
  `POST /api/notificaciones/alerta` del servicio de notificaciones. Ese endpoint arma
  una notificación por destinatario, la persiste y la publica en Rabbit; el envío real
  lo hace n8n. Queda en el historial y usa los reintentos/DLQ existentes.
- `Watchdog` → webhook directo a un servicio externo de heartbeats. Es la única
  alerta que no pasa por notificaciones/n8n: si ese canal se cae, el Watchdog tiene
  que seguir latiendo.

No hay SMTP directo en Alertmanager. El único camino de mail es
notificaciones-service → n8n → proveedor de correo.

> **Punto ciego:** si notificaciones-service o n8n están caídos, las alertas de
> infraestructura tampoco salen. El Watchdog cubre que Prometheus y Alertmanager
> sigan vivos, pero no la caída de notificaciones/n8n; para eso hace falta un
> chequeo externo adicional.

### Alertas P0 de recursos

Además de `ServicioCaido`, `Errores5xx`, `LatenciaP95Alta` y `DiscoBajo`:

- `HeapJvmAlto`: heap JVM por encima del 85% del máximo durante 10 minutos.
- `HikariPoolAgotado`: conexiones pendientes o timeouts en el pool durante 5 minutos.
- `SinMetricas`: no hay ninguna serie `up` del job `spring-services` (se perdió el
  scrape o la configuración).

`ServicioCaido` usa `for: 10m` para que un rebuild o una corrida de tests que reinicia
los servicios no dispare la alerta. Grafana muestra las reglas de Prometheus y el
Alertmanager externo.

Cuando `ServicioCaido` está activo, Alertmanager inhibe `Errores5xx`, `LatenciaP95Alta`,
`HeapJvmAlto` y `HikariPoolAgotado` para el mismo `application`: si el servicio no
responde, esas alertas derivadas son ruido. Por eso el job de Prometheus copia el
nombre del contenedor a la etiqueta `application`, que es la que usan las métricas de
Micrometer.

### Destinatarios

En `notificaciones-service/.env`:

```properties
ALERTAS_EMAILS=admin1@dominio.com,admin2@dominio.com
```

Sin esa variable el webhook responde 202 pero no encola nada (queda un warning).

El mail lo manda n8n, no el servicio. El workflow `notificaciones` tiene que estar
activo y escuchar `POST /webhook/notificaciones`; si no, la notificación queda
persistida con `resultado="4xx_permanente"` y el mail no sale.

### Deduplicación

La clave de la notificación es `alerta:<fingerprint>:<status>:<startsAt>`. Un mismo
episodio genera un solo mail por admin aunque Alertmanager repita el webhook; si la
alerta se resuelve y vuelve a dispararse, `startsAt` cambia y se notifica de nuevo.

### Watchdog (P1)

`Watchdog` es una regla que siempre está firing (`vector(1)`). Alertmanager la manda
cada minuto a un servicio externo de heartbeats. Si Prometheus o Alertmanager se caen,
los heartbeats dejan de llegar y el servicio externo avisa por su propio canal.

Configuración:

1. Crear un check en Healthchecks.io (o Cronitor, UptimeRobot, etc.) con período 2-5
   minutos y gracia 5 minutos.
2. Copiar la URL de ping (`https://hc-ping.com/<uuid>`) en `WATCHDOG_URL` del `.env`
   de la raíz.
3. Recrear Alertmanager: `docker compose --profile observability up -d alertmanager`.

Sin `WATCHDOG_URL`, Alertmanager arranca pero el heartbeat va a un puerto cerrado
(`127.0.0.1:9`) y solo queda el error en los logs. En el overlay local,
`docker-compose.local.yml` levanta un `watchdog-sink` que imprime los heartbeats;
sirve para probar el circuito, no para alertar.

El Watchdog cubre Prometheus/Alertmanager. No cubre una caída de
notificaciones-service/n8n: para eso haría falta un segundo heartbeat que salga de
ese canal, o monitorear el servicio por fuera.

El panel "Alertas activas" excluye `Watchdog` para que no aparezca siempre como
alerta pendiente.

## Salud y reinicio de servicios

Cadena de defensa, de adentro hacia afuera:

| Capa | Qué hace | Dónde está |
|---|---|---|
| Probes | Cada contenedor prueba `/actuator/health/readiness` (30s, 3 reintentos) | `docker-compose.yml` (`x-healthcheck`) |
| Restart policy | `restart: unless-stopped` en los 5 servicios y la observabilidad (local y VM) | `docker-compose.yml` |
| JVM | `-XX:+ExitOnOutOfMemoryError`: ante OOM el proceso sale y Docker lo levanta | Dockerfiles de los servicios |
| Alertas | `Errores5xx`, `LatenciaP95Alta` (sin actuator), `HeapJvmAlto`, `HikariPoolAgotado`, `ServicioCaido` | `prometheus/alerts.yml` |
| Watchdog externo | Heartbeat cada minuto; si cesa, el servicio de heartbeats avisa por su propio canal | Alertmanager + Healthchecks.io |
| Reinicio administrado | Botón por servicio en el panel; `POST /api/config/reinicio` responde 202 y el proceso sale para que Docker lo levante | `/admin/configuraciones` → Servicios |

El reinicio desde el panel está pensado para tareas de operación (aplicar un cambio de
`.env`, destrabar un servicio). No reemplaza al Watchdog: si el front no responde, el
panel tampoco.

### Runbook de la VM (`infra-2`)

n8n, Keycloak, MySQL y RabbitMQ viven en la VM y **no** se reinician desde el panel
(no son servicios Spring). Para operarlos:

```bash
ssh infra-2
cd <directorio-del-compose-de-infra>
docker compose restart n8n       # o keycloak | mysql | rabbitmq
```

Blast radius a tener en cuenta antes de cada reinicio:

- **n8n**: dejan de salir mails de alertas y avisos por n8n. Alertmanager sigue firing
  y notificaciones-service responde 202: las notificaciones quedan `PENDIENTE` y el
  reintento las republica cuando n8n vuelve.
- **Keycloak**: nadie puede loguearse ni registrarse mientras esté caído; las sesiones
  existentes del front siguen hasta expirar.
- **MySQL**: donaciones, incentivos y notificaciones devuelven 500 y el front degrada
  (los listados pueden quedar vacíos). Reiniciar en una ventana sin demo.
- **RabbitMQ**: se frenan entregas y outboxes; al volver, los reintentos programados
  retoman lo pendiente.

## Sumar Rabbit, MySQL y n8n (fase 2)

Objetivo: que Prometheus vea la salud de la infraestructura, no solo de los 5
servicios Spring. Hoy están comentados en `prometheus/prometheus.yml` porque la
infra vive en la VM `144.33.2.80` y su compose no está versionado en este repo.

### Qué se necesita en la VM

| Exporter | Cambio en infra | Puerto | Qué aporta |
|---|---|---|---|
| RabbitMQ | `rabbitmq-plugins enable rabbitmq_prometheus` y exponerlo | 15692 | colas, consumers, mensajes ready/unacked, conexiones |
| MySQL | Levantar `mysqld-exporter` con usuario de solo lectura | 9104 | conexiones, queries lentas, buffer pool, uptime |
| n8n | `N8N_METRICS=true` en el entorno de n8n | 5678 `/metrics` | ejecuciones, fallos, cola interna de n8n |

### RabbitMQ

En la VM, donde corre RabbitMQ:

```bash
docker exec <rabbit-container> rabbitmq-plugins enable rabbitmq_prometheus
```

Verificar:

```bash
curl -fsS http://144.33.2.80:15692/metrics | head
```

Si el puerto no está publicado, hay que agregarlo en el compose de infra de la VM.
Después descomentar el job `rabbitmq` en `observability/prometheus/prometheus.yml`
y recrear Prometheus.

### MySQL

Crear un usuario de exportación (solo lectura de estado):

```sql
CREATE USER 'exporter'@'%' IDENTIFIED BY '<clave>' WITH MAX_USER_CONNECTIONS 3;
GRANT PROCESS, REPLICATION CLIENT, SELECT ON *.* TO 'exporter'@'%';
FLUSH PRIVILEGES;
```

Levantar el exporter en la VM (misma red Docker que MySQL, idealmente):

```yaml
mysqld-exporter:
  image: prom/mysqld-exporter:v0.15.1
  command:
    - "--mysqld.address=mysql:3306"
    - "--mysqld.username=exporter"
  environment:
    MYSQLD_EXPORTER_PASSWORD: <clave>
  ports:
    - "127.0.0.1:9104:9104"
```

O pasar el DSN por `DATA_SOURCE_NAME`. No exponer 9104 a internet; si Prometheus
corre en otra máquina, usar túnel SSH o red privada.

### n8n

Agregar en el entorno de n8n:

```env
N8N_METRICS=true
```

Verificar:

```bash
curl -fsS http://144.33.2.80:5678/metrics | head
```

Si n8n está detrás de auth/proxy, el scrape necesita configuración extra. En la
VM actual el puerto 5678 no está publicado al host; lo expuesto es el vhost nip.io.

### Qué puedo dejar listo desde este repo

- Jobs de Prometheus comentados con los targets cloud en `observability/prometheus/prometheus.yml`.
- Documentación y checklist.

### Qué no puedo hacer desde este repo

- Modificar el compose de infraestructura de la VM: no está versionado acá.
- Abrir puertos 15692/9104 en la VM o en su firewall.
- Cambiar la configuración de n8n/Rabbit/MySQL en producción sin acceso a esa VM.

Cuando la infra esté versionada, conviene agregar estos exporters al compose de
infra y un dashboard simple de colas/DB/n8n.

## Métricas de negocio

Micrometer ya daba las métricas técnicas (requests, latencia, JVM, pool de conexiones)
sin escribir una línea. Lo que no puede inferir es si el dominio avanza: un sistema con
0 errores 5xx y p95 de 40 ms puede estar sin registrar una sola donación. Estos
contadores llenan ese hueco y son los que alimentan **TPA - Métricas de negocio**.
El dashboard **TPA - Vista general** suma JVM/Hikari, logs y el estado de las alertas.

| Métrica | Tags | Servicio | Qué responde |
|---|---|---|---|
| `tpa.donaciones.creadas` | — | donaciones | ¿entran donaciones? |
| `tpa.donaciones.transiciones` | `estado` | donaciones | ¿en qué estado se traban las donaciones? |
| `tpa.importacion.filas` | `resultado=ok\|error` | donaciones | ¿cuántas filas de CSV se caen? |
| `tpa.entregas.asignadas` | — | logisticas | ¿logística toma lo que se dona? |
| `tpa.entregas.estado` | `estado=ENTREGADA\|PENDIENTE\|NO_RECIBIDA` | logisticas | ¿llega a destino? |
| `tpa.notificaciones.recibidas` | — | notificaciones | ¿entran notificaciones al servicio? |
| `tpa.notificaciones.envios` | `resultado=ok\|4xx_transitorio\|4xx_permanente\|dato_invalido\|transitorio\|inesperado` | notificaciones | ¿n8n está entregando? |
| `tpa.publicaciones` | `resultado=encolada\|confirmada\|reintentada\|descartada` | incentivos | ¿la outbox de n8n avanza? |
| `tpa.misiones.completadas` | — | incentivos | ¿los donantes progresan? |
| `tpa.misiones.asignadas` | — | incentivos | |
| `tpa.categorias.alcanzadas` | — | incentivos | |

En Prometheus se leen con sufijo `_total` y separador `_` (`tpa_donaciones_creadas_total`).
El tag común `application` ya lo agrega `management.metrics.tags.application`, así que
todas se pueden desglosar por servicio.

Dos decisiones que conviene no revertir sin pensarlo:

- **Un solo tag por métrica, nunca claves distintas según el caso.** Prometheus exige
  que todas las series de un mismo nombre compartan el juego de claves; por eso el
  detalle del fallo de una notificación va como *valor* de `resultado` y no como un tag
  aparte. Mezclar claves rompe el scrape de la métrica entera.
- **Nada de IDs como tag** (donación, usuario, importación). Cada valor nuevo es una
  serie nueva en Prometheus y no se borra hasta que vence la retención. Para mirar un
  caso puntual está Loki con `request_id`, que es justo para eso.

En incentivos los contadores no están en `PerfilService` sino en
`services/MetricasIncentivos.java`, escuchando los eventos de dominio en `AFTER_COMMIT`.
La razón es que la insignia se otorga dentro del agregado `Perfil`, que es una entidad
JPA y no puede recibir un `MeterRegistry` por constructor; de paso, colgarse del commit
evita contar lo que después se va en un rollback.

### Tests de los contadores

Los once contadores tienen tests que verifican que incrementan (un `SimpleMeterRegistry`
real en vez de un mock, porque los `Counter` se arman en el constructor del service).
No son tests de una línea: lo que cuidan son las decisiones de arriba, que son las que
se rompen sin que falle nada.

| Test | Qué pasa si alguien lo rompe |
|---|---|
| `EntregaServiceTest$ContadoresDeNegocio.estadoInvalidoNoCuenta` | si se contara antes de validar, cada payload roto agregaría un valor de tag nuevo: una serie por error |
| `ConsumidorNotificacionesTest.todasLasSeriesUsanLaMismaClaveDeTag` | un tag extra en una sola rama rompe el scrape de todo `/actuator/prometheus` |
| `ConsumidorNotificacionesTest.error4xx{Transitorio,Permanente}CuentaAparte` | si los dos 4xx cayeran en el mismo valor, el panel no sirve para decidir si hay que intervenir |
| `DonanteServiceTest.okMasErrorCierraConElTotal` | mover el contador adentro del bucle por fila hace que la métrica contradiga al reporte de importación |
| `MetricasIncentivosTest.losHandlersEscuchanDespuesDelCommit` | con `@EventListener` común o `BEFORE_COMMIT` se cuentan misiones que después se van en un rollback |
| `MetricasIncentivosTest.ningunContadorLlevaTags` | un tag con el `idUsuario` sería una serie por donante |
| `NotificacionAsignacionUnicaTest` | si `cambiarEstado` no cuenta, el panel de transiciones queda vacío |
| `NotificadorServiceTest` | una solicitud idempotente no debe inflar `tpa.notificaciones.recibidas` |
| `PublicacionesN8nServiceTest` | cada resultado de la outbox (`encolada`, `confirmada`, `reintentada`, `descartada`) tiene que caer en su propio tag |

## Logs

Alloy lee los logs de Docker, agrega `job=docker`, `servicio` y `nivel`, y los manda a Loki.
Los servicios loguean `[servicio] [requestId] [traceId/spanId]`.

## Trazas

Micrometer Tracing (Brave) exporta los spans en formato Zipkin y los manda a Tempo
(`ZIPKIN_URL`, default `http://tempo:9411/api/v2/spans`), el backend de trazas de
Grafana. Propagación B3, sampling 100%; HTTP, Rabbit y gRPC instrumentados.

Todo se consulta desde Grafana, sin otra UI:

- **TPA - Trazas**: lista las últimas trazas del servicio elegido; el click en el Trace ID abre
  el waterfall en Grafana (Explore).
- **Exemplars**: click en un punto de las métricas HTTP abre la traza.
- **Logs**: el campo derivado `traceId` de Loki convierte el `[traceId/spanId]` del log en
  un link que abre la traza.

Tempo no tiene UI propia: es solo storage. El formato de export sigue siendo Zipkin porque
es el que habla Brave; si en el futuro se migra a OTLP, solo cambia el exporter.

## Troubleshooting

- Target DOWN: verificar que el servicio esté `healthy` y que su hostname esté en
  `SERVICIOS_INTERNOS` (el ACL de los backends protege `/actuator/prometheus`).
- Sin trazas: `ZIPKIN_URL` (default `http://tempo:9411/api/v2/spans`) y `docker compose logs tempo`.
- Sin logs: `docker compose logs alloy loki`.
- Grafana sin datos: revisar que Prometheus tenga el datasource `prometheus` (uid).
- Alertmanager no notifica: `docker compose logs alertmanager`. Si el webhook responde
  202, revisar `docker compose logs notificaciones-service` y que el workflow
  `notificaciones` de n8n esté activo. También se puede probar el webhook a mano:

```bash
curl -X POST http://localhost:8083/api/notificaciones/alerta \
  -H 'Content-Type: application/json' \
  -d '{"status":"firing","alerts":[{"status":"firing","fingerprint":"test","startsAt":"2026-11-29T10:00:00Z","labels":{"alertname":"Prueba","application":"demo","severity":"info"},"annotations":{"summary":"prueba","description":"prueba"}}]}'
```
