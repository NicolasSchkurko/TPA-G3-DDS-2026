# Observabilidad

Stack: Prometheus, Alertmanager, Grafana, node-exporter, Loki + Alloy (logs) y
Tempo (trazas).

Hay dos despliegues:

- **Producción**: Prometheus, Alertmanager, Loki, Tempo, Alloy, node-exporter y
  RabbitMQ exporter en **infra 1** (`deploy/infra2-obs/`); Grafana en **vm1**
  (`deploy/vm1/grafana.yml`); Alloy también en vm1 y Azure.
- **Local**: el compose raíz levanta el stack completo con el perfil
  `observability`.

## Levantarlo en local

```bash
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml \
  --profile observability up -d --build
```

| Servicio | URL local |
|---|---|
| Grafana | http://localhost:3000 (admin/admin; SSO "DonaTrack") |
| Prometheus | http://localhost:9090 |
| Alertmanager | http://localhost:9093 |
| Tempo | http://localhost:3200 (solo API; las trazas se ven en Grafana) |
| Loki | http://localhost:3100 |

En producción se entra por `https://grafana.donatrk.duckdns.org`; los
datasources apuntan a infra 1 por la VCN.

## Dashboards

- **TPA - Vista general**: servicios, requests, 5xx, latencia, logs y alertas.
- **TPA - Métricas de negocio**: contadores de dominio de los servicios.
- **TPA - Trazas**: últimas trazas por servicio (se abren dentro de Grafana), p95 por hop y
  p95 servidor con exemplars. Los exemplars de las métricas abren la traza; el link `traceId`
  de los logs también.

## Logs (Loki)

Alloy recolecta stdout de Docker en las tres VMs y agrega los labels `host`, `container`,
`servicio` y `nivel`; `request_id` viaja como structured metadata. Las líneas tienen el formato:

```
INFO  [donaciones-service] [<request_id>] [ctx] [trace/span] mensaje clave=valor ...
```

El label `nivel` se normaliza a `ERROR|WARN|INFO|DEBUG|TRACE`. Alloy reconoce los formatos de
Spring Boot, Keycloak/Quarkus, Caddy y n8n (JSON), RabbitMQ, Envoy y MySQL (corchetes), MongoDB
y los servicios logfmt (Grafana, Prometheus, Tempo, Alertmanager, node-exporter). Las líneas sin
formato reconocido (banner de arranque de Spring, watchdog-sink, autoheal) quedan sin la label y
Grafana las agrupa como `SIN NIVEL`. n8n debe correr con `N8N_LOG_FORMAT=json`.

El segmento `ctx` lleva los tags de negocio (`donacion=… entidad=… accion=…`) que setean los
servicios con `LogCtx` en las operaciones clave. Ejemplos en Grafana (Explore → Loki):

```logql
{servicio="donaciones"} |= "Recepción confirmada"
{servicio="logisticas"} |= "donacion=8f3c"
{host="vm1"} |= "Cuenta registrada"
{servicio="donaciones"} |= "Cambio de estado" |= "a=ENTREGADO"
```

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

### Alertas creadas en Grafana

Las reglas creadas desde la UI de Grafana no pasan por Alertmanager: Grafana las evalúa
y notifica por su cuenta. El provisioning del repo las cablea al **mismo circuito** que
las de Prometheus:

```
regla de Grafana ─→ contact point webhook ─→ POST /api/notificaciones/alerta
                 ─→ dedup + historial + Rabbit ─→ n8n
```

- Contact point y política raíz versionados en `grafana/provisioning/alerting/`
  (`contact-points.yml`, `policies.yml`). El receiver `notificaciones-service` es el
  default: cualquier regla de Grafana notifica ahí sin configurar nada.
- Mismo dedup (`alerta:<fingerprint>:<status>:<startsAt>`), mismos destinatarios
  (`ALERTAS_EMAILS`) y mismo historial que las alertas de Alertmanager.
- Las reglas de `prometheus/alerts.yml` siguen yendo por Alertmanager → no hay doble
  notificación: los orígenes son disjuntos.
- No usar el contact point **Email** de Grafana: no hay SMTP configurado y no llega a
  nada.
- El provisioning de políticas **reemplaza el árbol editado a mano** en la UI: si se
  cambia la política desde Grafana, se pierde al reiniciar/reprovisionar.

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
(`127.0.0.1:9`) y solo queda el error en los logs. Para probar el circuito sin
servicio externo, el repo versiona el servicio `watchdog-sink` (perfil
`observability`): responde 200 e imprime cada heartbeat en stdout. Apuntarlo con
`WATCHDOG_URL=http://watchdog-sink:8080/heartbeat` y recrear Alertmanager. Sirve
para probar el cableado, no para alertar: si la máquina muere, el sink muere con
Alertmanager.

El Watchdog cubre Prometheus/Alertmanager. No cubre una caída de
notificaciones-service/n8n: para eso haría falta un segundo heartbeat que salga de
ese canal, o monitorear el servicio por fuera.

El panel "Alertas activas" excluye `Watchdog` para que no aparezca siempre como
alerta pendiente.

## Salud y reinicio de servicios

Cadena de defensa, de adentro hacia afuera:

| Capa | Qué hace | Dónde está |
|---|---|---|
| Probes | Cada contenedor prueba `/actuator/health/liveness` (30s, 3 reintentos). `readiness` sigue disponible para dependencias | `docker-compose.yml` (`x-healthcheck`) |
| Restart policy | `restart: unless-stopped` en los 5 servicios y la observabilidad (local y VM) | `docker-compose.yml` |
| JVM | `-XX:+ExitOnOutOfMemoryError`: ante OOM el proceso sale y Docker lo levanta | Dockerfiles de los servicios |
| Alertas | `Errores5xx`, `LatenciaP95Alta` (sin actuator), `HeapJvmAlto`, `HikariPoolAgotado`, `ServicioCaido` | `prometheus/alerts.yml` |
| Autoheal | Watchdog de Docker: reinicia el contenedor si el healthcheck de liveness falla. No actúa si el servicio está colgado pero liveness responde | `autoheal` en el compose de cada host |
| Watchdog externo | Heartbeat cada minuto; si cesa, el servicio de heartbeats avisa por su propio canal | Alertmanager + Healthchecks.io |
| Reinicio administrado | Botón por servicio en el panel; `POST /api/config/reinicio` responde 202 y el proceso sale para que Docker lo levante | `/admin/configuraciones` → Servicios |

El reinicio desde el panel está pensado para tareas de operación (aplicar un cambio de
`.env`, destrabar un servicio). No reemplaza al watchdog de autoheal ni al Watchdog
externo: si el front no responde, el panel tampoco; autoheal actúa si falla el liveness.

El stdout de autoheal lo recolecta Alloy y queda en Loki (`container=tpa-autoheal`), así
cada reinicio automático se ve en Grafana.

### Runbook por host

Los servicios Spring se pueden reiniciar desde el panel. La infraestructura no:

| Host | Qué corre | Cómo se reinicia |
|---|---|---|
| vm1 (`134.65.30.226`) | Keycloak, Caddy, uploads, Grafana | `cd ~/tpa-app && sudo docker compose restart keycloak`; Grafana: `sudo docker compose -f deploy/vm1/grafana.yml restart grafana` |
| infra 1 (`144.33.2.80`) | Prometheus, Alertmanager, Loki, Tempo, Alloy, MySQL de donaciones | `cd ~/tpa-obs && sudo docker compose restart <servicio>` |
| Azure (`191.232.55.109`) | n8n, MySQL, Caddy | `cd ~/tpa-data && sudo docker compose restart n8n` (o `mysql`/`caddy`) |
| CloudAMQP | Broker | Consola de CloudAMQP |

Blast radius antes de cada reinicio:

- **n8n**: dejan de salir mails de alertas y avisos. Alertmanager sigue firing y
  notificaciones-service responde 202: las notificaciones quedan `PENDIENTE` y el
  reintento las republica cuando n8n vuelve.
- **Keycloak**: nadie puede loguearse ni registrarse mientras esté caído; las
  sesiones existentes del front siguen hasta expirar.
- **MySQL de Azure**: incentivos y notificaciones devuelven 500 y el front
  degrada; los paneles de Grafana de esas bases quedan sin datos. Donaciones no
  se afecta (usa su MySQL en infra 1).
- **MySQL de infra 1**: donaciones devuelve 500; logísticas sigue operando.
- **RabbitMQ (CloudAMQP)**: si el broker falla, se frenan entregas y outboxes; al
  volver, los reintentos programados retoman lo pendiente. Se monitorea desde la
  consola de CloudAMQP y el exporter de infra 1.

## Métricas de infraestructura

Prometheus (infra 1) tiene **7 targets**: los cinco servicios Spring, el
node-exporter de infra 1 y el exporter de RabbitMQ. Donaciones y logísticas se
scrapean por la VCN; incentivos y notificaciones, por Caddy de Azure; el front,
por la IP privada de vm1.

### RabbitMQ

El broker está en **CloudAMQP** y se consume por AMQPS en 5671. El plan free
shared no expone `rabbitmq_prometheus` (:15692), pero sí la management API HTTP.
El exporter versionado en `deploy/infra2-obs/rabbitmq-api-exporter/` consulta
`/api/overview` y `/api/queues/<vhost>` y publica en `:9419`:

- `tpa_rabbitmq_queue_messages_ready{queue}`
- `tpa_rabbitmq_queue_messages_unacked{queue}`
- `tpa_rabbitmq_queue_consumers{queue}`
- `tpa_rabbitmq_connections`, `tpa_rabbitmq_channels`, `tpa_rabbitmq_queues_total`

`/api/nodes` da 401 en shared, así que no hay métricas de memoria/disco del nodo.

### Pendientes

- **MySQL exporter**: no está desplegado. Si se agrega, usar `mysqld-exporter`
  con un usuario de solo lectura (`PROCESS`, `REPLICATION CLIENT`, `SELECT`) y
  no publicar el 9104 a internet.
- **n8n**: no se scrapea. En Azure escucha en `127.0.0.1:5678` y no hay job en
  Prometheus; para medirlo habría que habilitar `N8N_METRICS=true` y exponer
  `/metrics` por la VCN o un túnel, nunca en el vhost público.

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
