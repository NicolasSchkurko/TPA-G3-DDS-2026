# Observabilidad

Stack self-hosted para el TPA: métricas, dashboards, alertas y (fase 3) logs
correlacionados. Corre en el mismo compose de los servicios, bajo el perfil
`observability`, así comparte la red Docker y no hay que publicar puertos.

## Qué incluye

| Componente | Rol | Puerto (solo loopback) | Memoria |
|---|---|---|---|
| Prometheus | Scrape y reglas de alerta | 9090 | 256 MB |
| Alertmanager | Agrupa y rutea alertas | 9093 | 64 MB |
| Grafana | Dashboards | 3000 | 192 MB |
| node-exporter | CPU/RAM/disco del host | 9100 | 64 MB |
| Loki | Almacena y consulta logs | 3100 | 384 MB |
| Alloy | Recolecta los logs de los contenedores | 12345 | 128 MB |

Retención: 15 días o 2 GB en Prometheus, 15 días en Loki — la misma ventana en los
dos, para que una métrica y su log se puedan mirar juntos. Los cinco servicios
exponen `/actuator/prometheus` (Micrometer) y `/actuator/health/{liveness,readiness}`.

El stack completo pide ~1 GB de RAM. Sumado a los cinco servicios (`mem_limit: 512m`
cada uno) y a MySQL, RabbitMQ y n8n, entra en la VM de 6 GB pero no sobra: conviene
mirar `docker stats` después de levantarlo.

## Levantarlo

```bash
# Servicios + observabilidad
docker compose --profile observability up -d --build

# Solo observabilidad (con los servicios ya corriendo)
docker compose --profile observability up -d
```

Verificación rápida:

```bash
curl -fsS http://localhost:9090/-/ready
curl -fsS http://localhost:3000/api/health
curl -fsS http://localhost:3100/ready
# targets UP (5 servicios + node)
curl -fsS 'http://localhost:9090/api/v1/targets?state=active' | jq -r '.data.activeTargets[] | "\(.labels.job) \(.labels.instance) \(.health)"'
# Alloy esta recolectando y Loki ya tiene labels de los 5 servicios
curl -fsS 'http://localhost:3100/loki/api/v1/label/servicio/values' | jq -r '.data[]'
```

Grafana: `http://localhost:3000` (por defecto `admin` / `admin`; cambiar
`GRAFANA_ADMIN_PASSWORD`). Los dashboards **TPA - Vista general** y **TPA - Métricas
de negocio** se provisionan solos.

### SSO con Keycloak

Grafana acepta login con Keycloak (cliente OIDC `grafana` del realm `ddsi`).
No crea usuarios de antemano: los aprovisiona la primera vez que cada persona
entra con **Sign in with Keycloak**. El rol `ADMIN` de Keycloak se mapea a
`Admin` de Grafana; los demás roles son rechazados (`role_attribute_strict`).
El `admin` local sigue disponible como fallback.

Si ya tenés una instancia de Keycloak con el realm importado (por ejemplo la VM),
editar `docker/keycloak/realm-ddsi.json` no alcanza: el import solo corre con la
base vacía. Hay que crear el cliente `grafana` a mano (redirect URI
`http://localhost:3000/login/generic_oauth`, mapper de realm roles al userinfo)
o recrear el volumen de Keycloak. En la VM, además, definir en el `.env` de la
raíz las URLs públicas de `GRAFANA_OIDC_AUTH_URL` y el backchannel interno de
`GRAFANA_OIDC_TOKEN_URL`/`GRAFANA_OIDC_API_URL`.

## Acceso remoto

Grafana escucha en loopback. Para verlo desde afuera, agregar al Caddyfile de la VM:

```
grafana.144.33.2.80.nip.io {
    reverse_proxy 127.0.0.1:3000
}
```

Y bloquear los endpoints de management en el vhost público del front:

```
@actuator path /actuator/*
respond @actuator 404
```

Prometheus y Alertmanager no se publican: se consultan por SSH o desde Grafana.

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

1. Crear un check en Healthchecks.io (o Cronitor, UptimeRobot, etc.) con período 2
   minutos y gracia 2 minutos.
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

## Logs (fase 3)

Alloy descubre los contenedores por la API de Docker, parsea cada línea y la manda a
Loki. **No hay cambios en el código Java**: el patrón de `logging.pattern.level` ya
emite `[servicio] [requestId]`, así que alcanza con leerlo.

Lo que extrae `alloy/agent.alloy` de cada línea:

| Campo | Cómo queda en Loki | Por qué |
|---|---|---|
| servicio de Compose | label `servicio` | cardinalidad fija (un valor por contenedor) |
| nivel (`INFO`, `ERROR`…) | label `nivel` | cardinalidad fija, y es el filtro más usado |
| `requestId` | structured metadata `request_id` | **nunca como label**: es ilimitado y haría explotar el índice |

Las excepciones de Java se reagrupan con `stage.multiline`: Docker entrega el stack
trace de a una línea y sin eso cada línea sería una entrada suelta, sin nivel ni
servicio. También se usa el timestamp que escribió la aplicación y no el de ingesta,
para que el orden sea el real aunque Alloy se reinicie.

Consultas típicas en Grafana (datasource **Loki**):

```logql
{servicio="donaciones-service"}                  # todo un servicio
{nivel="ERROR"}                                  # errores de todo el sistema
{job="docker"} | request_id = "8f3c1e2a-..."     # un request a través de los servicios
```

La tercera es la que demuestra el requerimiento: una sola consulta devuelve las
líneas de todos los servicios que tocó ese request.

> **Acceso al socket de Docker:** Alloy monta `/var/run/docker.sock`, que equivale a
> acceso root sobre la VM (el flag `:ro` no sirve en un socket: no bloquea las
> llamadas a la API). Por eso ese contenedor no recibe ningún otro permiso. Para
> acotarlo, interponer `docker-socket-proxy` y apuntar el `host` de `agent.alloy` a
> él; es el único cambio necesario.

### El `requestId` cruza también por Rabbit

Sobre HTTP lo propagan `RequestIdFilter` (entrada) y `RequestIdInterceptor` (salida).
Para el salto por cola está `CorrelacionAmqp`, con el header `x-request-id`:

- **Al publicar**: un `RabbitTemplateCustomizer` engancha un `MessagePostProcessor` al
  `RabbitTemplate` autoconfigurado. Ningún productor cambió, y convive con el
  `MessagePostProcessor` por llamada que `ProductorLogistica` ya usaba para
  `x-id-donacion` (se aplican los dos).
- **Al consumir**: cada listener (`EventosListener`, `DonacionListener`,
  `ConsumidorNotificaciones`) abre y cierra el contexto MDC en un `try/finally`. Si el
  header no vino, o vino con algo que no matchea `[A-Za-z0-9._-]{1,64}`, se genera un id
  nuevo: así las líneas de ese consumo quedan por lo menos correlacionadas entre sí, y un
  mensaje no puede inyectar saltos de línea en el log.

> **Por qué a mano y no con un advice en el container factory.** Sería menos repetitivo,
> pero `getAdviceChain()` es `protected` y `setAdviceChain()` sobreescribiría la cadena de
> reintentos y DLQ que Spring Boot ya armó (notificaciones además tiene su propio
> `RabbitRetryTemplateCustomizer`). Romper eso en silencio sale mucho más caro que tres
> `try/finally`.

Como `CorrelacionAmqp` es código transversal y `common-lib` está vacío y fuera del POM
padre, hay una copia por servicio (cuatro: front no habla AMQP). Es el mismo criterio que
ya seguían `RequestIdFilter` y `RequestIdInterceptor`.

Lo que todavía falta no es la correlación sino los tiempos de cada tramo, que van con las
trazas distribuidas (fase 4).

## Panel de logs en Grafana

El dashboard **TPA - Vista general** tiene abajo dos paneles sobre el datasource Loki:

| Panel | Qué muestra |
|---|---|
| **Logs por nivel** | barras apiladas de volumen por nivel. Un escalón en ERROR (rojo) es la señal para bajar al panel siguiente |
| **Logs** | las líneas en sí, con el detalle expandible de labels y structured metadata |

Los dos comparten tres variables: `$servicio` (se puebla sola desde los label values de
Loki), `$nivel` y `$buscar`. **`$buscar` es la que demuestra el requerimiento**: pegando
un `requestId` salen las líneas de todos los servicios que tocó ese request, incluidos
los saltos por cola.

Dos detalles de las consultas que conviene no "arreglar" sin pensarlo:

- El `allValue` de las dos variables de label es `.*` y no `.+`. En Loki un regex que
  acepta vacío también matchea los streams que no tienen la label, así que con *All*
  entran los contenedores que no son Spring (MySQL, Rabbit, el propio Loki). Con `.+`
  quedarían invisibles.
- Por eso mismo aparece una serie sin nombre, y el `label_replace` del panel la renombra
  a `SIN NIVEL` en vez de dejar un hueco en la leyenda.
- El filtro de texto es ``|~ `(?i)$buscar` ``. Con el cuadro vacío queda
  ``|~ `(?i)` ``, que es un regex válido y trae todo; no hace falta un panel distinto
  para el caso "sin búsqueda".

## Trazas (fase 4)

Pendiente: `micrometer-tracing-bridge-otel` + exporter OTLP en el POM padre y Tempo
como backend, sumado como tercer datasource de Grafana. Lo que agrega sobre el
`requestId` que ya tenemos no es la correlación —eso ya se ve— sino el **tiempo de cada
tramo**: hoy sabemos que un request pasó por donaciones, una cola y logística, pero no
dónde se fueron los 800 ms. Al hacerlo, `spring.rabbitmq.*.observation-enabled` propaga
el contexto por Rabbit y `CorrelacionAmqp` se puede retirar; hay que agregar
`traceId`/`spanId` al patrón de log para enlazar log ↔ traza.

## Troubleshooting

- Target DOWN: verificar que el servicio esté `healthy` y que su hostname esté en
  `SERVICIOS_INTERNOS` (el ACL de los backends protege `/actuator/prometheus`).
- Grafana sin datos: revisar que Prometheus tenga el datasource `prometheus` (uid).
- Alertmanager no notifica: `docker compose logs alertmanager`. Si el webhook responde
  202, revisar `docker compose logs notificaciones-service` y que el workflow
  `notificaciones` de n8n esté activo. También se puede probar el webhook a mano:

```bash
curl -X POST http://localhost:8083/api/notificaciones/alerta \
  -H 'Content-Type: application/json' \
  -d '{"status":"firing","alerts":[{"status":"firing","fingerprint":"test","startsAt":"2026-11-29T10:00:00Z","labels":{"alertname":"Prueba","application":"demo","severity":"info"},"annotations":{"summary":"prueba","description":"prueba"}}]}'
```
