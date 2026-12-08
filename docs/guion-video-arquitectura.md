# Guion — Arquitectura y componentes externos (DonaTrack)

**Duración objetivo:** 8 minutos.
**Pantalla principal:** `docs/diagrama-despliegue.png` (el `.puml` es la fuente).
**Idea fuerza:** no leer archivos ni clases; contar **cómo viaja una donación**, **quién hace cada cosa** y **qué decisiones tomamos**.

---

## Mapa de la charla

| Tiempo | Bloque | Qué se muestra |
|---|---|---|
| 0:00–0:30 | Apertura y alcance | Diagrama completo |
| 0:30–1:30 | Los tres hosts y las cinco aplicaciones | Diagrama, zoom por recuadro |
| 1:30–4:30 | Recorrido de una donación (6 pasos) | Diagrama + pantallas de la app |
| 4:30–5:30 | Componentes externos | Diagrama / tabla |
| 5:30–7:20 | Decisiones tomadas (5) | Diagrama |
| 7:20–8:00 | Cierre y límites | Diagrama completo |

> Los tiempos son orientativos. Están pensados para cortar entre bloques si graban de a partes. Si vas justo de tiempo, recortá la frase de Plataforma en externos; las cinco decisiones no se tocan.

---

## Nota sobre el diagrama

El diagrama está actualizado para el deploy de la nube:

- **front → Envoy**: `gRPC + mTLS`, con certificado cliente y SAN URI `spiffe://ddsi.local/front-service`.
- **Envoy → donaciones/logística**: `gRPC plain (VCN)`, protegido por ACL. `deploy/infra1/docker-compose.yml` setea `GRPC_SECURITY: plain` para ambos servicios.
- El mTLS punta a punta es del compose local, no del deploy.

Detalles que conviene tener presentes si alguien pregunta:

- **`REST`** en Front→Caddy de infra 1: el tramo real es HTTPS a Caddy, que resuelve el dominio a la IP privada de la VCN por `extra_hosts`. El diagrama lo abrevia como REST.
- **Cloudflare R2**: es el storage de las insignias; no hay una integración S3 aparte.
- **Uploader**: el front sube por la red interna (`uploads:8000`); el navegador lee por `img.*` a través de Caddy. Caddy rechaza las escrituras públicas.
- **Canales**: el diagrama muestra Discord, Gmail, Mail/SMTP, WhatsApp y teléfono; el workflow de n8n decide cuál se usa. La demo muestra mail.
- **Colas**: el note del diagrama lista `notificaciones`, `logistica.integracion.queue(.n)`, `donaciones.eventos.queue` y `front.live.logistica.events`, con las DLQ de notificaciones y logística.

---

## Antes de grabar

- Abrir el diagrama en pantalla completa y hacer zoom a los tres recuadros grandes.
- Tener a mano, sin credenciales visibles: Swagger de un servicio, panel de administración, Grafana, Keycloak y n8n.
- Cerrar pestañas con `.env`, tokens, contraseñas, mails personales, `deploy/vm1/grafana.yml` y `certs/grpc-dev`.
- Si muestran RabbitMQ/CloudAMQP, que sea la vista de colas, nunca la de credenciales.
- No leer IPs, tamaños de VM ni números de línea: no aportan y distraen.
- Grabar en bloques de 1–2 minutos: es más fácil corregir y editar.

---

## Guion completo

### 00:00 — Apertura

**En pantalla:** diagrama completo, zoom out. Logo si tienen.

**Decir:**

> Buenas. En este video voy a explicar cómo está armado DonaTrack y qué componentes externos usa. DonaTrack es una plataforma de donaciones de bienes: un donante publica lo que quiere donar, una entidad beneficiaria lo recibe, y logística lo retira y lo entrega. Atrás hay cinco aplicaciones Spring Boot, tres servidores y varios servicios gestionados o de terceros. La idea no es leer archivos, sino contar cómo viaja una donación, quién hace cada cosa y qué decisiones tomamos.

---

### 00:30 — El mapa: tres hosts, cinco aplicaciones

**En pantalla:** diagrama completo. Ir señalando los recuadros con el cursor.

**Decir:**

> El diagrama tiene tres hosts. Arriba, el host de presentación: Caddy recibe el tráfico público por 80 y 443, termina TLS con Let's Encrypt y enruta. Ahí corren el front, Keycloak, el uploader de imágenes, Grafana y Envoy, que es el proxy gRPC.
>
> En el medio, el host de backend y observabilidad: Caddy para las APIs, donaciones-service, logísticas-service, el MySQL de donaciones y el stack de Prometheus, Loki, Tempo, Alertmanager y Alloy.
>
> Abajo, en Azure, el host de datos y asincronía: Caddy para las APIs, incentivos-service, notificaciones-service, un MySQL con dos esquemas y n8n.
>
> Alrededor, los gestionados: CloudAMQP para RabbitMQ, MongoDB Atlas para logística, y los terceros que n8n orquesta: AI Horde, Cloudflare R2 y los canales de mail, WhatsApp, teléfono y Discord/Gmail.

**En pantalla:** hacer zoom a las cinco aplicaciones.

**Decir:**

> Las cinco aplicaciones son un front con Thymeleaf y cuatro servicios de dominio: donaciones, logística, incentivos y notificaciones. El navegador no llama a los servicios de dominio: el front hace de BFF y es el punto de entrada del usuario a esas APIs. Donaciones quedó como monolito modular porque personas, donaciones y entidades comparten transacciones; los otros tres son servicios separados. Cada servicio de dominio tiene su esquema y no hay joins cruzados. Eso permite desplegar por separado y aísla fallas: si n8n se cae, la donación se sigue creando.

---

### 01:30 — Recorrido de una donación

**En pantalla:** volver al diagrama. A medida que avanza cada paso, señalar el componente involucrado.

#### Paso 1 — Login (01:30–01:58)

**Decir:**

> Todo empieza en el navegador. El usuario entra por Caddy y llega al front. Sin sesión, el front lo redirige a Keycloak por OIDC. Keycloak autentica y guarda las credenciales; el front no las persiste. En el alta, el backend del front crea el usuario por la Admin API, así que la password pasa por ahí, pero no se guarda. Keycloak devuelve token y roles: DONANTE, ENTIDAD, CHOFER, ADMIN. Atrás se valida red y token interno.

#### Paso 2 — Alta de la donación (01:58–02:30)

**En pantalla:** formulario de donación o Swagger de donaciones.

**Decir:**

> El donante carga el formulario y el front manda un POST REST a donaciones. Donaciones valida, agrupa los bienes por categoría, unidad y vencimiento, y guarda en MySQL. Dos cosas salen del request: Georef geocodifica la dirección y el front sube las fotos al uploader por la red interna; al servicio solo le llega la URL. Georef corre después del commit, en segundo plano, y un cron nocturno reintenta en lotes de hasta mil. Si Georef o la foto fallan, la donación se crea igual.

#### Paso 3 — Matchmaking y RabbitMQ (02:30–03:05)

**Decir:**

> Con la donación guardada, donaciones corre el matchmaking: compara lo donado con las necesidades de las entidades. Cuando asigna, escribe una fila en la outbox en la misma transacción y, después del commit, publica en RabbitMQ, gestionado en CloudAMQP. Si el broker está caído, la fila queda pendiente y se reintenta con lease y backoff. Usa un exchange consistent-hash y pone como cabecera el menor ID de donación del mensaje: misma donación, misma cola, misma instancia. Hoy hay una instancia; el exchange permite sharding si escalan.

#### Paso 4 — Logística (03:05–03:30)

**Decir:**

> logisticas-service consume el evento, guarda la entrega en MongoDB Atlas y gestiona la entrega: vehículo, chofer y paradas. MongoDB no es capricho: la entrega es un documento con paradas y eventos variables. Cada cambio de estado se publica como evento de trazabilidad en un topic exchange.

#### Paso 5 — Fan-out y notificaciones (03:30–04:00)

**Decir:**

> Ese evento lo consumen dos servicios. donaciones actualiza el estado y dispara la notificación. front lo empuja por SSE —Server-Sent Events, un canal HTTP unidireccional— al navegador de la entidad, que ve el seguimiento en vivo; si el front se cae, queda polling. La notificación viaja por el exchange de notificaciones, también con outbox. notificaciones-service la persiste y la envía por n8n. Es asíncrono: el donante ve la donación asignada aunque el mail tarde. Si el mail falla, hay reintento y DLQ; la donación no se rompe.

#### Paso 6 — Incentivos e insignias (04:00–04:30)

**Decir:**

> Cuando la entrega se completa, logística publica el evento; donaciones actualiza el estado y avisa a incentivos por REST. Ese aviso va por outbox: se persiste y se reintenta con lease y backoff. Incentivos actualiza perfil, misiones, insignias y ranking en su MySQL. Si gana una insignia, incentivos encola una publicación para n8n; n8n genera la imagen con AI Horde, la sube a R2 y hace callback con la URL. Si AI Horde tarda o falla, el outbox reintenta.

**En pantalla:** si tienen la demo, mostrar perfil/insignia. Si no, volver al diagrama y señalar el camino `incentivos → n8n → AI Horde → R2 → incentivos`.

---

### 04:30 — Componentes externos

**En pantalla:** diagrama, o una tabla simple con los grupos. No leer la tabla completa: agrupar con la mano.

**Decir:**

> Ahora, los externos, agrupados por función.
>
> **Identidad:** Keycloak. Self-hosted, OIDC, roles y registro de cuentas. No inventamos el login: Keycloak autentica y guarda las credenciales.
>
> **Datos:** MySQL para lo transaccional, un esquema por servicio. Son dos instancias: donaciones en el host de backend; incentivos y notificaciones en la de Azure, con esquemas separados. MongoDB Atlas para logística, como cluster gestionado. CloudAMQP para RabbitMQ, con AMQPS en 5671. No administramos el broker ni el cluster de Mongo.
>
> **Automatización y canales:** n8n. Self-hosted, recibe webhooks y orquesta AI Horde, R2 y los canales: mail/SMTP, WhatsApp, teléfono, Discord y Gmail. Hoy la demo tiene probado mail; el resto está soportado por los workflows. n8n no está en el camino crítico: está detrás de un outbox y con callback.
>
> **APIs públicas:** Georef para geocodificar direcciones, OpenStreetMap para los tiles del mapa, y el uploader compatible con catbox para las fotos. Usamos un uploader propio porque catbox bloquea IPs de datacenter.
>
> **Borde:** Caddy para TLS, ACL por IP y rate limit; Envoy para gRPC, con mTLS y SPIFFE —el nombre del servicio en el certificado— en el tramo front→Envoy, y rate limit. De Envoy a donaciones y logística va plain dentro de la VCN, protegido por ACL.
>
> **Observabilidad:** Prometheus, Grafana, Loki, Tempo, Alertmanager y Alloy. No solo medimos HTTP: tenemos contadores de negocio, como donaciones creadas y transiciones de estado.
>
> **Plataforma:** Oracle Cloud para las dos VMs de presentación y backend, Azure para datos y async, Docker Compose para el despliegue y GitHub Actions para CI. No usamos Kubernetes: por costo, tamaño del equipo y porque Compose nos da reproducibilidad suficiente.

**Si preguntan “¿por qué ese y no otro?”:**

| Componente | Por qué lo elegimos | Si falla |
|---|---|---|
| Keycloak | Identidad estándar (OIDC), roles y registro; self-hosted para controlar el realm | No hay logins nuevos; las sesiones existentes siguen hasta expirar |
| MySQL | Transaccional y relacional; un esquema por servicio | Se cae la escritura de ese servicio (en Azure, la de incentivos y notificaciones) |
| MongoDB Atlas | Documento flexible para entregas/rutas/eventos; cluster gestionado | Logística no lee/escribe; el resto sigue |
| CloudAMQP | RabbitMQ gestionado; AMQPS; no administramos broker | Las publicaciones quedan en la outbox y se reintentan; la donación ya está persistida |
| n8n | Integra canales y AI Horde sin meter código; cambios rápidos | Notificaciones/imágenes se reintentan; no bloquea el dominio |
| AI Horde | Imágenes de insignias sin GPU propia | La publicación queda pendiente y se reintenta |
| Cloudflare R2 | Storage S3-compatible para las imágenes | No hay URL de imagen; se reintenta |
| Georef | Datos oficiales de direcciones, gratis | Se reintenta; la dirección queda sin lat/lon |
| OpenStreetMap | Tiles de mapa sin API key | El mapa no carga tiles; el resto sigue |
| Uploader propio | Mismo contrato que catbox, pero sin bloqueo de IPs de datacenter | No se adjunta foto; la donación se puede crear igual |
| Caddy | TLS automático con Let's Encrypt, ACL y rate limit de borde | Sin entrada pública |
| Envoy | mTLS/SPIFFE en el tramo front→Envoy y rate limit para gRPC | Fallan los comandos gRPC; REST sigue |
| Prometheus/Grafana/Loki/Tempo | Métricas, logs y trazas en un solo lugar | No hay visibilidad; la app sigue |

> Nota: el servicio de notificaciones modela mail, WhatsApp y teléfono; incentivos publica en Discord o Gmail. El canal efectivo lo decide el workflow de n8n. En la demo se muestra mail. Si al grabar ya están probados WhatsApp y teléfono, cambiá “soportado” por “probado”.

---

### 05:30 — Decisiones tomadas

**En pantalla:** diagrama completo.

**Decir:**

> Cinco decisiones explican la arquitectura.
>
> **Primera: descomposición por dominio.** El front es un BFF; atrás hay cuatro servicios: donaciones, logística, incentivos y notificaciones. Donaciones quedó como monolito modular porque personas, donaciones y entidades comparten transacciones; separarlo metía consistencia distribuida sin beneficio. El costo es una unidad de despliegue más grande; el beneficio, dominios que evolucionan por separado.
>
> **Segunda: comunicación híbrida.** REST para consultas y CRUD; gRPC solo para los dos comandos de estado —donación y entrega— por contrato tipado y deadline; RabbitMQ para eventos; SSE para el navegador. El costo es tener cuatro mecanismos; cada uno resuelve algo distinto: consultar, comandar, desacoplar y notificar.
>
> **Tercera: datos.** Un esquema por servicio, sin joins cruzados: MySQL para lo transaccional y MongoDB Atlas para logística, porque la entrega es un documento con paradas y eventos. Hay dos instancias MySQL: donaciones en backend; incentivos y notificaciones comparten la de Azure. El costo es consistencia eventual y duplicación; se paga con outbox e idempotencia.
>
> **Cuarta: despliegue.** Tres hosts por capa —presentación, backend+observabilidad, datos+async— con Docker Compose. CloudAMQP y Atlas son gestionados; Keycloak, n8n y MySQL son self-hosted. El costo es una instancia de aplicación por capa, sin HA; para el TP priorizamos costo y reproducibilidad. Si escala, se replican los servicios.
>
> **Quinta: seguridad y observabilidad.** Keycloak para identidad y roles; Caddy para TLS, ACL y rate limit; Envoy para gRPC, con mTLS y SPIFFE en el tramo front→Envoy; dentro de la VCN, plain con ACL y token interno. Todo converge en Prometheus, Grafana, Loki, Tempo y Alertmanager. El costo es que el mTLS no es punta a punta; el beneficio, simplicidad operativa y visibilidad centralizada.

---

### 07:20 — Cierre y límites

**Decir:**

> Y lo digo claro: esto es un TP, no producción. La capa de aplicaciones tiene una instancia por capa; CloudAMQP y Atlas son gestionados. El rate limit de borde lo aplica Caddy por host y los límites internos son por instancia. Si se cae una VM, se cae esa capa. Lo que sí está resuelto es la consistencia de los flujos: outbox durable, idempotencia, DLQ, reintentos y orden por donación con una instancia; el exchange permite sharding si se escala.
>
> En resumen: DonaTrack separa presentación, dominio y datos; usa REST para lo simple, gRPC para comandos internos y RabbitMQ para desacoplar. Los externos están elegidos por una razón: Keycloak para identidad, CloudAMQP y Atlas para no administrar infraestructura, n8n para integrar canales sin meter código, y Caddy y Envoy para seguridad de borde. Si tuviera que resumirlo en una frase: cada pieza tiene un dueño y un contrato, y lo que puede fallar, falla sin romper la donación.

---

## Versión de 60 segundos

Para un corte corto o para el inicio del video:

> DonaTrack es una plataforma de donaciones de bienes. Tiene cinco aplicaciones Spring Boot: un front con Thymeleaf y cuatro servicios de dominio: donaciones, logística, incentivos y notificaciones. Cada servicio de dominio tiene su esquema: MySQL en dos instancias y MongoDB Atlas para logística. La comunicación es híbrida: REST para consultas y CRUD, gRPC para los dos comandos de cambio de estado —con mTLS front→Envoy y plain en la VCN— y RabbitMQ en CloudAMQP para eventos. Keycloak maneja identidad y roles; n8n orquesta mail, WhatsApp, teléfono, Discord/Gmail, AI Horde y Cloudflare R2. Georef geocodifica direcciones y OpenStreetMap aporta los tiles. Corre en tres hosts con Docker Compose. Lo que puede fallar va por outbox, reintentos, DLQ e idempotencia, para que una caída de n8n o del mail no rompa la donación.

---

## Versión de 3 minutos

Si el segmento es corto, esta es la columna vertebral:

> DonaTrack tiene cinco aplicaciones Spring Boot: un front con Thymeleaf y cuatro servicios de dominio: donaciones, logística, incentivos y notificaciones. Corren en tres hosts: presentación, backend y datos. La entrada es Caddy; la identidad es Keycloak; las bases son MySQL y MongoDB Atlas; la mensajería es RabbitMQ en CloudAMQP; y n8n orquesta los canales externos.
>
> El recorrido es así: el donante entra por Keycloak, el front hace de BFF y manda la donación por REST a donaciones. Donaciones guarda en MySQL, geocodifica con Georef en segundo plano y corre el matchmaking. Cuando asigna, escribe la publicación en una outbox y publica en RabbitMQ con un exchange consistent-hash; la clave es el menor ID de donación del mensaje. Logística consume, guarda en MongoDB y publica eventos de trazabilidad. Esos eventos actualizan la donación, disparan notificaciones por n8n y empujan SSE al front. Cuando se entrega, donaciones avisa a incentivos por un outbox REST; incentivos actualiza misiones e insignias y, si gana una, n8n genera la imagen con AI Horde, la sube a R2 y hace callback.
>
> Lo importante: REST para consultas y CRUD; gRPC con mTLS en el tramo front→Envoy y plain en la VCN para los comandos de cambio de estado; RabbitMQ para todo lo que puede pasar después. Cada servicio de dominio es dueño de su esquema. Lo que puede fallar va por outbox, idempotencia, DLQ y reintentos. Es un TP con una instancia de aplicación por capa; CloudAMQP y Atlas son gestionados. Lo que sí está resuelto es que una caída de n8n o del mail no rompa la donación.

---

## Preguntas previsibles (y respuestas cortas)

**¿Por qué no usaron Kubernetes?**
> Por tamaño y costo: son tres VMs y un equipo chico. Compose nos da reproducibilidad y `restart: unless-stopped`; Kubernetes agregaría complejidad operativa sin beneficio para el TP. Si escalara, migraríamos a réplicas y orquestador.

**¿Por qué gRPC solo en dos operaciones?**
> Porque el valor está en los dos comandos de cambio de estado: contrato tipado, deadline y un canal interno controlado. El resto es CRUD simple y el navegador no habla gRPC. Migrar todo agrega complejidad sin beneficio.

**¿Por qué RabbitMQ y no Kafka?**
> Volumen bajo, necesidad de routing flexible, DLQ y un exchange consistent-hash. Kafka está pensado para streaming y retención; acá los eventos son de dominio y se consumen una vez. CloudAMQP nos evita administrar el broker.

**¿Qué pasa si RabbitMQ se cae?**
> La donación ya está persistida en MySQL y la publicación queda en la outbox durable: se escribe en la misma transacción y se reintenta con lease y backoff. Lo mismo para notificaciones. Incentivos tiene su propia outbox para n8n. No hay que reasignar nada. Es at-least-once, así que los consumidores son idempotentes: `EventoProcesado` en donaciones y el estado de la notificación en notificaciones.

**¿Cómo garantizan idempotencia?**
> En donaciones, `EventoProcesado` tiene PK única por ID de evento: la violación de PK es el lock y se traduce en “ya procesado” (ACK). En notificaciones, el estado de la notificación evita reenviar. En incentivos, el callback confirma la fila de outbox por su ID; si se repite, no vuelve a publicar. La outbox tiene lease y reintento con backoff.

**¿Cómo garantizan el orden?**
> El exchange consistent-hash particiona por el menor ID de donación del mensaje: misma donación, misma cola, misma instancia. Hoy hay una instancia; el sharding entre instancias está apagado por defecto y se activa asignando shards. Además, prefetch y concurrencia acotados.

**¿Por qué MongoDB para logística?**
> La entrega es un documento con paradas y eventos variables; se lee y escribe como agregado. MySQL queda para lo transaccional. Atlas nos da un cluster gestionado; los backups dependen del plan.

**¿Por qué n8n y no código?**
> Los canales y AI Horde cambian seguido; el workflow visual permite ajustar sin recompilar. Está detrás de un outbox y con callback, así que su disponibilidad no condiciona la donación.

**¿Qué pasa si n8n se cae?**
> Las notificaciones quedan en la cola con reintento y las publicaciones de insignias en el outbox con lease. Cuando vuelve, se procesan. La donación no se bloquea.

**¿Por qué no usaron un API Gateway?**
> Porque el navegador no llama a los servicios de dominio: el front hace de BFF. Caddy cubre TLS, ACL y rate limit; Envoy cubre el canal gRPC. Un gateway dedicado agregaría una pieza sin necesidad. Si hubiera múltiples clientes externos, sí.

**¿Por qué SSE y no WebSocket?**
> El navegador solo necesita recibir invalidaciones del servidor; SSE es unidireccional, viaja por HTTP y es más simple que WebSocket. El polling queda como respaldo si se corta.

**¿Cómo se comunican Oracle y Azure?**
> Por HTTPS a través de Caddy, con ACL por IP/CIDR; no comparten VCN. Para producción, VPN o private link.

**¿Cómo se autentican los servicios internos?**
> Red privada/VCN, ACL por IP/CIDR, token interno comparado en tiempo constante y rate limit. Para gRPC, mTLS con SPIFFE en el tramo front→Envoy; de Envoy al backend va plain dentro de la VCN. No hay confianza implícita.

**¿Dónde está el cuello de botella?**
> En el MySQL de donaciones y el matchmaking. Lo mitigamos con consultas agregadas, índices, geocodificación asíncrona y lotes. Para escalar: réplicas de lectura y particionar.

**¿Qué pasa si Keycloak se cae?**
> No hay logins nuevos; las sesiones existentes pueden seguir hasta expirar. En producción, Keycloak en clúster y con una base dedicada, no el H2 de desarrollo.

**¿Por qué no hay pasarela de pagos?**
> Porque es donación de bienes, no de dinero. El flujo termina en la entrega, no en un pago.

**¿Cómo manejan secretos?**
> `.env` por servicio, no versionado; `.env.example` documenta las variables. Los certificados de `certs/grpc-dev` son de desarrollo y están versionados a propósito; las claves reales no se versionan. En producción iría un gestor de secretos.

**¿Cómo protegen el uploader?**
> El uploader no acepta escrituras desde Internet: Caddy bloquea POST/PUT/PATCH/DELETE en `img.*`, y el front sube por la red interna (`http://uploads:8000`). La lectura sigue siendo pública por URL; si las imágenes fueran sensibles, irían por el front con autorización o con URLs firmadas.

**¿Qué es el exchange consistent-hash?**
> Un exchange que reparte por el hash de una cabecera. La misma clave cae siempre en la misma cola; así se preserva el orden por donación y se puede escalar consumidores.

**¿Por qué dos MySQL y no uno?**
> Porque cada servicio es dueño de su esquema y no hay joins cruzados. Hay dos instancias por una decisión de despliegue: donaciones queda cerca de su servicio en el host de backend; incentivos y notificaciones comparten la instancia de Azure, con esquemas separados. Una sola instancia sería un punto único y mezclaría dominios; separarlas aísla fallas y permite evolucionar cada base por separado. La integración es por API o por eventos.

**¿Donaciones es un microservicio o un monolito modular?**
> Es un monolito modular: un solo proceso y una base, pero separado internamente por contextos (personas, donaciones, entidades, logística, incentivos). Lo separamos de logística, incentivos y notificaciones porque tienen ciclos de vida y datos distintos. Partir donaciones en más servicios agregaría consistencia distribuida sin beneficio para el equipo.

**¿Por qué Caddy y Envoy?**
> Caddy es el borde HTTP: TLS automático, ACL y rate limit. Envoy es el borde gRPC: termina mTLS, valida SPIFFE y aplica rate limit. Separarlos deja cada protocolo con su proxy y evita meter gRPC en Caddy.

**¿Qué pasa si se cae una VM?**
> Se cae la capa que vive ahí: si es vm1, no hay entrada pública ni login nuevo; si es infra1, no hay donaciones/logística ni observabilidad; si es Azure, no hay incentivos, notificaciones ni n8n. Las donaciones ya persistidas y las outboxes quedan en la base; cuando vuelve, se reintenta. Es un TP, no producción: no hay HA de aplicaciones.

**¿Qué pasa si un servicio se cuelga?**
> Si el scrape de Prometheus también falla, `up` queda en 0 y se ve en Grafana. Si el healthcheck de liveness falla, autoheal reinicia el contenedor; el reinicio queda en Loki y se ve en Grafana. Si está colgado pero liveness responde, no se reinicia: ahí hace falta intervención manual.

---

## Errores que conviene evitar al decirlo

- **“Todo es asíncrono”**: el login, las consultas y el CRUD son sincrónicos. Asíncrono es lo que pasa después del request.
- **“Son microservicios puros”**: hay un front que hace de BFF y `donaciones-service` es un monolito modular; los otros tres son servicios separados. Decir “servicios de dominio” es más preciso.
- **“n8n es el broker”**: el broker es RabbitMQ/CloudAMQP; n8n es un orquestador de workflows.
- **“MongoDB porque es más rápido”**: justificarlo por el modelo documental, no por velocidad.
- **“Keycloak es externo/SaaS”**: es self-hosted, corre en el host de presentación.
- **“Keycloak es el único que ve contraseñas”**: Keycloak autentica y guarda; en el alta, el backend del front crea el usuario por la Admin API y la password pasa por ahí, pero no se persiste.
- **“Usamos S3 y R2”**: para las insignias usamos Cloudflare R2; no hay una integración S3 aparte.
- **“Tenemos alta disponibilidad”**: la capa de aplicaciones tiene una instancia por capa; CloudAMQP y Atlas son gestionados.
- **“El diagrama dice `plain` y está mal”**: el diagrama está bien; el mTLS es front→Envoy y de Envoy al backend va plain en la VCN.
- **“Rabbit es el punto frágil”**: las publicaciones van por outbox durable y se reintentan; no se pierden.
- **“Una base por servicio”**: son dos instancias MySQL y un esquema por servicio; incentivos y notificaciones comparten instancia.
- **“El uploader está público”**: las lecturas sí, las escrituras no; el front sube por la red interna y Caddy rechaza POST/PUT/PATCH/DELETE en `img.*`.
- **Leer nombres de archivos, líneas o cantidad de clases**: aburre y se desactualiza. Si quieren depth técnico, que sea en preguntas.

---

## Anexo: por qué el guion anterior no sirve para este video

El guion anterior que te pasaron (`message(2).txt`) **no está “mal” en lo que dice**: es un inventario bastante fiel del código de `donaciones-service`. El problema es que es otra cosa:

1. **Es un recorrido por archivos, no una arquitectura.** Está organizado por bloques de implementación (`Donante`, `Asignador`, `Propuesta`, `Notificaciones`) y por rutas de clases. Para este video necesitás runtime, despliegue, contratos y flujos.
2. **Solo cubre un servicio.** Logística, incentivos y notificaciones asoman como clientes o destinos, pero no como servicios con su despliegue y su base. No aparecen el front, CloudAMQP, MongoDB Atlas, n8n, AI Horde, R2, Caddy, Envoy ni el stack de observabilidad como componentes. Es decir, justo lo que te pidieron.
3. **Arranca con “Bloque 1 — Donante (el que ya tenés asignado)”.** Es una guía de reparto de trabajo, no un guion autónomo. Si lo leés en cámara, vas a hablar de un bloque y no del sistema.
4. **Es frágil en el tiempo.** Los conteos de líneas, los nombres de clases y los números de línea cambian; la arquitectura y los flujos, no.
5. **Pone lo más vendible al final y como opcional.** gRPC con mTLS, SPIFFE, rate limiting y observabilidad aparecen en el bloque “F — si sobra tiempo”, cuando son decisiones centrales para explicar la arquitectura.
6. **Mezcla detalle de implementación con arquitectura.** Cosas como “LRU”, “BOM”, “4 excepciones de CSV” o cantidad de líneas no aportan a este video y consumen los minutos que necesitás para los externos.

**Qué rescatar del anterior:** sirve como material de estudio para las preguntas técnicas (patrones, outbox, idempotencia, matchmaking). No como guion.

---

## Mapa mental para ensayar

```
Navegador
   │ HTTPS
Caddy ── front ── Keycloak (OIDC)
   │        │
   │        ├── REST ──> donaciones ── MySQL
   │        │                 │  ├── Georef (async + cron)
   │        │                 │  ├── outbox Rabbit ──> logística ── MongoDB Atlas
   │        │                 │  │                        └── eventos ──> donaciones / front (SSE)
   │        │                 │  ├── outbox Rabbit ──> notificaciones ── n8n ──> mail/WhatsApp/teléfono
   │        │                 │  └── outbox REST ──> incentivos ── MySQL
   │        │                 │                         └── outbox n8n ──> AI Horde / R2
   │        └── REST ──> incentivos / notificaciones (lecturas)
   └── Envoy ── mTLS/SPIFFE (front→Envoy) ── plain + ACL (VCN) ──> donaciones / logística
```

---

## Checklist final

- [ ] El diagrama se lee en la grabación (zoom y contraste).
- [ ] No se ven `.env`, tokens, contraseñas, mails personales ni certificados.
- [ ] Cada bloque dura 1–2 minutos y se puede cortar.
- [ ] Se dijo explícitamente qué es sincrónico y qué es asíncrono.
- [ ] Se nombraron los componentes externos por grupo, no de memoria.
- [ ] Se aclaró que el mTLS es front→Envoy y que Envoy→backend va plain en la VCN.
- [ ] Se dijo que las publicaciones a Rabbit van por outbox durable.
- [ ] Se aclaró que el uploader no acepta escrituras públicas.
- [ ] Se aclaró que autoheal reinicia solo si falla el liveness.
- [ ] Se aclararon las dos instancias MySQL y los canales de n8n.
- [ ] Se aclaró que es un TP y cuáles son los límites.
- [ ] El cierre repite la idea fuerza: cada pieza tiene dueño y contrato.
