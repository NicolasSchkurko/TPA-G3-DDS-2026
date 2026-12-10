<p align="center">
  <img src="docs/logo-donatrack.svg" width="96" height="96" alt="DonaTrack">
</p>

<h1 align="center">DonaTrack · TPA DDSI 2026 — Grupo 3</h1>

<p align="center">
  Plataforma de donaciones de bienes con incentivos para donantes (gamificación),<br>
  notificaciones y logística. Trabajo Práctico Anual de
  <strong>Diseño de Sistemas de Información (DDSI)</strong> — UTN FRBA.
</p>

<p align="center">
  <img src="docs/donatrack-demo.gif" alt="Demo de DonaTrack" width="100%">
</p>

<p align="center">
  <a href="https://tpa.donatrk.duckdns.org/"><strong>Demo en vivo — tpa.donatrk.duckdns.org</strong></a>
</p>

<p align="center">
  <a href="https://github.com/NicolasSchkurko/TPA-G3-DDS-2026/actions/workflows/ci.yml">
    <img src="https://github.com/NicolasSchkurko/TPA-G3-DDS-2026/actions/workflows/ci.yml/badge.svg" alt="CI">
  </a>
</p>

Recorrido por las pantallas principales: mapa público de donaciones, panel de administración, seguimiento logístico en tiempo real y gamificación.

## Integrantes

- María Mercedes Otero
- Nicolas Pannunzio
- Mateo Julián Galanti
- Sofía Muñoz
- Oriana Bellorín
- Valentín Fondovila
- Nahuel Marek
- Nicolas Schkurko
- Marcelo He Zhen

## Arquitectura

La aplicación está compuesta por cinco servicios de aplicación Spring Boot (`donaciones-service`, `incentivos-service`, `notificaciones-service`, `logisticas-service` y `front-service`) más el contrato gRPC compartido (`grpc-contract`). Los servicios usan MySQL para los datos relacionales y MongoDB para logística. La integración entre servicios es asíncrona por **RabbitMQ**: las donaciones se publican para logística y los eventos de trazabilidad se consumen para notificar. Los flujos que requieren un workflow externo se resuelven con **n8n** por webhooks.

La demo está publicada en **[tpa.donatrk.duckdns.org](https://tpa.donatrk.duckdns.org/)** y corre sobre infraestructura gestionada por el grupo. Las credenciales **no se versionan**: cada servicio las toma de su propio `.env` (ver `.env.example`). Los hosts, dominios y composes de cada VM están documentados en [`deploy/`](deploy/), que no es necesario para correr el proyecto en local.

| Servicio | Responsabilidad | Puerto | Base de datos |
| --- | --- | --- | --- |
| `incentivos-service` | Perfiles de donante, misiones e insignias, rankings y métricas | 8082 | `incentivos_db` |
| `notificaciones-service` | Registro y envío de notificaciones | 8083 | `notificaciones_db` |
| `donaciones-service` | Donaciones (alta e importación CSV), personas y entidades beneficiarias | 8084 | `donaciones_db` |
| `logisticas-service` | Asignación y seguimiento logístico de las donaciones | 8086 | MongoDB (`logistica`) |
| `front-service` | Interfaz web; usa gRPC para actualizar estados de donaciones y entregas | 8080 | — |

Cada servicio expone su API REST documentada con Swagger en `/api-docs`.

## Estructura del repositorio

```
pom.xml                     # POM padre: reactor de Maven, versiones y dependencyManagement
config/                     # Configuración de Checkstyle
grpc-contract/              # Contratos .proto y stubs gRPC compartidos
donaciones-service/         # Donaciones, personas y entidades beneficiarias — puerto 8084
incentivos-service/         # Gamificación: perfiles, misiones, insignias, rankings — puerto 8082
notificaciones-service/     # Notificaciones — puerto 8083
logisticas-service/         # Logística de las donaciones — puerto 8086
front-service/              # Interfaz web (Spring Boot + Thymeleaf) — puerto 8080
deploy/                     # Configuración de despliegue y observabilidad (no requerida en local)
deploy/local/               # Overlay local: variables, Keycloak y Prometheus
docs/                       # Logo, demo y documentación
docs/diagramas/             # Diagramas reales: DER por servicio, casos de uso, despliegue y front
docs/postman/               # Colecciones para probar los servicios (ciclo completo, smoke, webhooks n8n)
docs/sql/                   # Scripts SQL/JS de estructura y datos de prueba
certs/                      # Certificados gRPC de desarrollo (descartables; ver certs/README.md)
docker-compose.yml          # Servicios Spring; la infraestructura externa se configura por .env
docker-compose-local.yml    # Overlay local completo (MySQL, RabbitMQ, Mongo, Keycloak, n8n)
LICENSE                     # Licencia del proyecto
```

Los diagramas están en [`docs/diagramas/`](docs/diagramas/): DER por servicio
(`Donaciones`, `Logistica`, `Incentivos`, `Notificaciones`), casos de uso,
despliegue, clases y flujos/wireframes del front. Las colecciones Postman están
en [`docs/postman/`](docs/postman/) y los scripts SQL de estructura y datos de
prueba en [`docs/sql/`](docs/sql/).

> **Archivos locales descartables:** `certs/grpc-dev/` y los `.env.local` son
> exclusivos de desarrollo/demo. No se usan en producción y se pueden regenerar
> o descartar. Ver [`certs/README.md`](certs/README.md).

## Requisitos previos

- JDK 21
- Maven 3.9+
- Docker (opcional, solo para construir y ejecutar contenedores)

## Tecnologías

| Tecnología          | Versión       |
|---------------------|---------------|
| Java                | 21            |
| Spring Boot         | 3.5.16        |
| Lombok              | 1.18.48       |
| gRPC                | 1.86.0        |
| Maven               | 3.9+          |

El POM padre centraliza las versiones del reactor (Boot, gRPC, Springdoc y Brave) y aplica
parches de seguridad por encima del BOM de Boot (Jackson, Netty y Tomcat embebido).

## Desarrollo local (Maven)

Todos los comandos se ejecutan desde la **raíz del proyecto**.

```bash
# Compilar todos los módulos
mvn clean install

# Ejecutar un servicio
mvn spring-boot:run -pl incentivos-service
```

Maven resuelve las dependencias entre módulos directamente desde el reactor.

Ojo: los backends no leen su `.env` por sí solos; ese archivo lo carga Docker Compose con
`env_file`. Para correrlos con Maven hay que definir las variables de conexión en el entorno
(por ejemplo, con el plugin EnvFile de IntelliJ o exportándolas a mano). Sin `DB_USERNAME` y
`DB_PASSWORD`, `donaciones-service` y `logisticas-service` no arrancan a propósito. El front es
la excepción: importa `front-service/.env` desde `application.properties`.

## Tests

```bash
# Suite completa
mvn test

# Un módulo
mvn test -pl incentivos-service
```

Los tests no necesitan infraestructura: los de persistencia de `incentivos-service` levantan H2 en memoria y el resto son unitarios con mocks. La suite corre en CI (GitHub Actions) por módulo para los cinco servicios.

## Docker Compose

El `docker-compose.yml` construye y levanta los cinco servicios Spring. **No** levanta la
infraestructura externa (MySQL, MongoDB, RabbitMQ, Keycloak ni n8n): cada servicio la resuelve
con las URLs y credenciales de su `.env` (no versionado; ver `.env.example`).

Desde la raíz del repositorio:

```bash
docker compose up --build -d
docker compose ps
```

Puertos publicados por los servicios:

| Componente | Puerto |
|------------|--------|
| Front | 8080 |
| Incentivos | 8082 |
| Notificaciones | 8083 |
| Donaciones | 8084 |
| Logísticas | 8086 |

Los contenedores se comunican usando los nombres de servicio de Compose y el puerto interno del
contenedor. Los volúmenes mantienen los datos al recrear contenedores; no usar `docker compose
down -v` salvo que se quiera borrar también esos datos.

### Desarrollo 100% local

El overlay `docker-compose-local.yml` levanta MySQL, RabbitMQ, MongoDB, Keycloak, n8n,
Caddy, el proxy gRPC y el stack de observabilidad. Las URLs y credenciales se toman del
`.env.local` de la raíz y de los `.env.local` por módulo (no versionados).

1. Tené a mano los `.env.local` (raíz y módulos). Si faltan, copiá los `.env.example`
   y ajustá las URLs/puertos al compose local.
2. Levantá el stack:

```bash
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml \
  --profile observability up --build -d
```

| Servicio | URL local |
|---|---|
| Front | http://localhost:8080 |
| Keycloak | http://localhost:8180 (usuario de app `admin@ddsi.local` / `admin`) |
| RabbitMQ | http://localhost:15672 (`tpa` / `tpa-local`) |
| n8n | http://localhost:5678 |
| MySQL (IDE) | 127.0.0.1:3307 (credenciales en `.env.local`) |

n8n arranca **sin workflows**: hay que crear/importar los webhooks `incentivos` y
`notificaciones`; sin eso los mails no salen, pero el resto del TP funciona. El detalle
del stack local está en [`deploy/local/README.md`](deploy/local/README.md).

`logisticas-service` también escucha gRPC en el puerto interno `9090` para las llamadas de `front-service`; Compose no publica ese puerto hacia el host. El navegador sigue usando HTTP contra `front-service`.

RabbitMQ es el canal de integración entre servicios: donaciones publica las donaciones asignadas para logística y consume los eventos de trazabilidad para notificar. Las colas y los listeners viven en el código de cada servicio; configurar el broker en Compose por sí solo no los reemplaza.

## Observabilidad

Los cinco servicios exponen health probes y métricas Prometheus vía Actuator:

| Endpoint | Uso |
|---|---|
| `/actuator/health` | Estado general |
| `/actuator/health/liveness` | Proceso vivo |
| `/actuator/health/readiness` | Listo para recibir tráfico (lo usan los healthchecks de Compose) |
| `/actuator/prometheus` | Scrape de Prometheus (solo red interna) |

Cada request lleva `X-Request-Id` (se genera si no viene) y aparece en los logs junto al
servicio: `INFO [donaciones-service] [8f3c...] ...`.

El stack self-hosted (Prometheus, Alertmanager, Grafana, node-exporter, Loki, Alloy y Tempo)
se levanta con:

```bash
docker compose --profile observability up -d --build
```

Grafana queda en `http://localhost:3000` y se provisionan los dashboards "TPA - Vista general",
"TPA - Métricas de negocio" y "TPA - Trazas". Las trazas (Micrometer → Tempo) se ven en el
dashboard "TPA - Trazas": se eligen por servicio, desde un exemplar o desde el traceId de un
log, y el waterfall se abre dentro de Grafana. Las alertas de aplicación llegan al servicio de
notificaciones (`ALERTAS_EMAILS`) y se envían por n8n.

Además de las métricas técnicas que da Micrometer, cada servicio publica contadores de
dominio (`tpa.donaciones.creadas`, `tpa.donaciones.transiciones`, `tpa.entregas.estado`,
`tpa.notificaciones.recibidas`, `tpa.notificaciones.envios`, `tpa.publicaciones`, …) para
detectar el caso en que todo responde 200 pero el negocio está detenido.

Los logs de los contenedores se centralizan en Loki (Alloy los recolecta de Docker,
sin cambios en el código). Desde Grafana se puede seguir un request a través de los
servicios con `{job="docker"} | request_id = "<id>"`. Detalle y configuración en
[`deploy/observability/README.md`](deploy/observability/README.md).

## Documentación por servicio

Cada servicio tiene su Swagger en `/api-docs`. Las colecciones para probar los flujos están en [`docs/postman/`](docs/postman/) y los scripts SQL de estructura y datos de prueba en [`docs/sql/`](docs/sql/).

El detalle de despliegue, observabilidad y operación está en [`deploy/`](deploy/); los diagramas están en [`docs/diagramas/`](docs/diagramas/) y la demo en [`docs/`](docs/).
