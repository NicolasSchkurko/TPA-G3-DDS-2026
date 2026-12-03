# TPA DDSI 2026 — Grupo 3

Plataforma de donaciones de bienes con incentivos para donantes (gamificación), notificaciones y logística. Trabajo Práctico Anual de **Diseño de Sistemas de Información (DDSI)** — UTN FRBA.

[![CI](https://github.com/NicolasSchkurko/TPA-G3-DDS-2026/actions/workflows/ci.yml/badge.svg)](https://github.com/NicolasSchkurko/TPA-G3-DDS-2026/actions/workflows/ci.yml)

**Integrantes:**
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

La aplicación está compuesta por cuatro microservicios de dominio Spring Boot y un servicio web (`front-service`). Los servicios usan MySQL para los datos relacionales y MongoDB para logística. La integración entre servicios es asíncrona por **RabbitMQ**: las donaciones se publican para logística y los eventos de trazabilidad se consumen para notificar. Los flujos que requieren un workflow externo se resuelven con **n8n** por webhooks.

En el despliegue actual, **MySQL, RabbitMQ, Keycloak y n8n corren en una VM de Oracle Cloud**, mientras que **MongoDB está alojado en MongoDB Atlas**. Docker Compose construye y ejecuta los servicios de la aplicación; no levanta esas dependencias. Las direcciones y credenciales se configuran mediante archivos `.env` locales, que no se versionan.

| Servicio | Responsabilidad | Puerto | Base de datos |
| --- | --- | --- | --- |
| `incentivos-service` | Perfiles de donante, misiones e insignias, rankings y métricas | 8082 | `incentivos_db` |
| `notificaciones-service` | Registro y envío de notificaciones | 8083 | `notificaciones_db` |
| `donaciones-service` | Donaciones (alta e importación CSV), personas y entidades beneficiarias | 8084 | `donaciones_db` |
| `logisticas-service` | Asignación y seguimiento logístico de las donaciones | 8086 | MongoDB Atlas (`logistica`) |
| `front-service` | Interfaz web; usa gRPC para actualizar estados de donaciones y entregas | 8080 | — |

Cada servicio expone su API REST documentada con Swagger en `/api-docs`.

## Estructura del repositorio

```
pom.xml                     # POM padre: reactor de Maven, versiones y dependencyManagement
donaciones-service/         # Donaciones, personas y entidades beneficiarias — puerto 8084
incentivos-service/         # Gamificación: perfiles, misiones, insignias, rankings — puerto 8082
notificaciones-service/     # Notificaciones — puerto 8083
logisticas-service/         # Logística de las donaciones — puerto 8086
postman/                    # Colecciones para probar los servicios (ciclo completo, smoke, webhooks n8n)
docker-compose.yml          # Servicios Spring; infraestructura externa en Oracle Cloud y Atlas
```

## Requisitos previos

- JDK 21
- Maven 3.9+
- Docker (opcional, solo para construir y ejecutar contenedores)

## Tecnologías

| Tecnología          | Versión       |
|---------------------|---------------|
| Java                | 21            |
| Spring Boot         | 3.2.5         |
| Spring Cloud BOM    | 2025.1.1      |
| Lombok              | 1.18.38       |
| Maven               | 3.9+          |

El BOM de Spring Cloud está declarado en el POM padre para que los módulos puedan incorporar dependencias de Spring Cloud sin especificar versión explícita.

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

Los tests no necesitan infraestructura: los de persistencia de `incentivos-service` levantan H2 en memoria y el resto son unitarios con mocks. La suite corre en CI (GitHub Actions) por módulo para `donaciones`, `incentivos` y `notificaciones`. La de `logisticas-service` todavía no está estable y queda fuera del CI hasta arreglarla ([issue #2](https://github.com/NicolasSchkurko/TPA-G3-DDS-2026/issues/2)).

## Docker Compose

`docker-compose.yml` construye y levanta los cinco servicios Spring junto con Caddy. MySQL, RabbitMQ, Keycloak y n8n viven en la VM compartida del grupo; MongoDB está en Atlas. Cada servicio toma las URLs y credenciales de su propio `.env` (no se versiona; ver `.env.example`). Antes de iniciar, creá los `.env` a partir de los ejemplos y configurá las direcciones y credenciales de la infraestructura.

Con acceso a esa infraestructura, desde la raíz del repositorio:

```bash
docker compose up --build -d
docker compose ps
```

El front se accede por `https://localhost`, a través de Caddy. Caddy aplica rate limiting y redirige HTTP a HTTPS. El certificado usa la CA interna de Caddy, que hay que confiar en el navegador. El front también publica `127.0.0.1:8080` solo en loopback para diagnóstico local; acceder directamente por ese puerto omite el rate limiting del proxy. En Keycloak debe estar permitido el callback `https://localhost/login/oauth2/code/keycloak` si se usa el login con ese origen.

| Componente | Puerto publicado |
|------------|------------------|
| Caddy (HTTP/HTTPS) | 80, 443 |
| Front directo (solo loopback) | 127.0.0.1:8080 |
| Incentivos | 8082 |
| Notificaciones | 8083 |
| Donaciones | 8084 |
| Logísticas | 8086 |

La infraestructura compartida del grupo está en la VM `144.33.2.80`:

| Servicio | Endpoint |
|----------|----------|
| MySQL | `144.33.2.80:3306` |
| RabbitMQ | `144.33.2.80:5672` |
| Keycloak | `https://auth.144.33.2.80.nip.io` (realm `ddsi`) |
| n8n | `https://n8n.144.33.2.80.nip.io` |

MySQL, RabbitMQ, Keycloak, n8n y MongoDB no se publican desde este Compose. Sus direcciones deben ser accesibles desde el host donde corre cada servicio. Dentro de Compose, las llamadas entre microservicios usan los nombres de servicio y sus puertos internos.

Los webhooks `incentivos` y `notificaciones` deben estar configurados y activos en n8n. Las alertas de Prometheus también llegan a notificaciones-service por webhook y el correo se envía desde n8n; Alertmanager no usa SMTP directo.

`logisticas-service` escucha gRPC en el puerto interno `9090` y `donaciones-service` en `9091`. En local, Compose los liga a loopback en `19090`/`19091`; para servidores separados, se pueden ligar a la interfaz privada y a `9090`/`9091` con las variables del `.env` raíz. RabbitMQ es el canal de integración: donaciones publica las asignaciones para logística y consume eventos de trazabilidad para notificar.

### Sin la infraestructura compartida

Si no hay acceso a la VM, `docker-compose.local.yml` levanta MySQL, RabbitMQ, MongoDB en replica set, Keycloak y n8n en local. Caddy ya está incluido en el Compose base:

```bash
docker compose -f docker-compose.yml -f docker-compose.local.yml up --build -d
```

Puertos locales extra: MySQL 3306, MongoDB 27017, RabbitMQ 5672/15672, Keycloak 8180 y n8n 5678. Usuarios de prueba de Keycloak: `admin/admin123`, `donante/donante123`, `chofer/chofer123`, `entidad/entidad123`. La primera vez tarda mientras descarga imágenes, inicializa las bases e importa el realm.

Los volúmenes conservan los datos al recrear contenedores. No uses `docker compose down -v` salvo que quieras borrarlos. n8n arranca sin workflows; hay que configurar y activar `incentivos` y `notificaciones` para procesar publicaciones.

## Documentación por servicio

Cada microservicio tiene su Swagger en `/api-docs`, y la carpeta `postman/` trae colecciones para probar los flujos (entre ellas, un ciclo completo entre servicios). Para probar contra la infraestructura compartida, asegurate de usar las URLs del entorno y contar con acceso de red y credenciales válidas.

Los cuatro mantienen un `PENDIENTES.md` propio con los problemas técnicos conocidos que quedaron abiertos. Los IDs nunca se renumeran, así que hay huecos: cada punto dice su severidad, los archivos afectados y una propuesta concreta. Lo que ya se corrigió queda en la sección `# Corregidos` de cada archivo, con el motivo por el que se cambió.


Puertos del compose que se movieron a una nube:
| Componente | Puerto |
|------------|--------|
| RabbitMQ AMQP | 5672 |
| Panel de RabbitMQ | 15672 |
| n8n | 5678 |
| MySQL Incentivos | 3309 |
| MySQL Notificaciones | 3310 |
| MySQL Donaciones | 3311 |
| MongoDB Logísticas | 3312 |
Los contenedores se comunicaban usando los nombres de servicio de Compose y el puerto interno del contenedor. Los volúmenes mantenian los datos al recrear contenedores; no usar `docker compose down -v` salvo que se quiera borrar también esos datos.
n8n arranca sin workflows. Para que se procesen publicaciones, hay que configurar y activar los webhooks `incentivos` y `notificaciones`; los servicios apuntaban a `http://n8n:5678/webhook/<ruta>` dentro de Compose.

### Sin la infraestructura compartida

Si no hay acceso a la VM, `docker-compose.local.yml` levanta todo en local: MySQL, RabbitMQ (con
el plugin consistent-hash), MongoDB en replica set, Keycloak con el realm `ddsi` y n8n. También
pisa las URLs y credenciales de los `.env` para que apunten a esos contenedores:

```bash
docker compose -f docker-compose.yml -f docker-compose.local.yml up --build -d
```

Para levantar además el stack de observabilidad junto con la infra local:

```bash
docker compose -f docker-compose.yml -f docker-compose.local.yml --profile observability up -d
```

Puertos locales extra: MySQL 3306, MongoDB 27017, RabbitMQ 5672/15672, Keycloak 8180 y n8n 5678.
Usuarios de prueba de Keycloak: `admin/admin123`, `donante/donante123`, `chofer/chofer123`,
`entidad/entidad123`. La primera vez tarda: descarga imágenes, MySQL crea las bases y Keycloak
importa el realm.

Los contenedores se comunican usando los nombres de servicio de Compose y el puerto interno del
contenedor. Los volúmenes mantienen los datos al recrear contenedores; no usar `docker compose
down -v` salvo que se quiera borrar también esos datos.

n8n arranca sin workflows. Para que se procesen publicaciones, hay que configurar y activar los webhooks `incentivos` y `notificaciones`; los servicios ya apuntan a `http://n8n:5678/webhook/<ruta>` dentro de Compose.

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

El stack self-hosted (Prometheus, Alertmanager, Grafana, node-exporter, Loki y Alloy)
se levanta con:

```bash
docker compose --profile observability up -d --build
```

Grafana queda en `http://localhost:3000` y los dashboards "TPA - Vista general" y
"TPA - Métricas de negocio" se provisionan solos. Las alertas de aplicación llegan al
servicio de notificaciones (`ALERTAS_EMAILS`) y se envían por n8n.

Además de las métricas técnicas que da Micrometer, cada servicio publica contadores de
dominio (`tpa.donaciones.creadas`, `tpa.donaciones.transiciones`, `tpa.entregas.estado`,
`tpa.notificaciones.recibidas`, `tpa.notificaciones.envios`, `tpa.publicaciones`, …) para
detectar el caso en que todo responde 200 pero el negocio está detenido.

Los logs de los contenedores se centralizan en Loki (Alloy los recolecta de Docker,
sin cambios en el código). Desde Grafana se puede seguir un request a través de los
servicios con `{job="docker"} | request_id = "<id>"`. Detalle, accesos remotos y
pendientes en [`observability/README.md`](observability/README.md).

## Documentación por servicio

Cada microservicio tiene su Swagger en `/api-docs`, y la carpeta `postman/` trae colecciones para probar los flujos (entre ellas, un ciclo completo entre servicios). Para probar contra la infraestructura compartida, asegurate de usar las URLs del entorno y contar con acceso de red y credenciales válidas.

Los cuatro mantienen un `PENDIENTES.md` propio con los problemas técnicos conocidos que quedaron abiertos. Los IDs nunca se renumeran, así que hay huecos: cada punto dice su severidad, los archivos afectados y una propuesta concreta. Lo que ya se corrigió queda en la sección `# Corregidos` de cada archivo, con el motivo por el que se cambió.

### Qué hay que hacer

1. Agregar `Boolean visible` a `InsigniaObtenida`, con `true` por defecto en el constructor para no cambiar el comportamiento de las insignias ya emitidas.
2. Exponer un endpoint de toggle, por ejemplo `PUT /api/perfiles/{idUsuario}/insignias/{idInsignia}/visibilidad`.
3. Filtrar por `visible` en el listado de insignias y en el DTO que se expone públicamente, dejando las insignias ocultas fuera de la respuesta pero **sin** borrar el registro (sigue contando para el ranking y para el historial).
4. Solo la persona dueña del perfil debería poder cambiar la visibilidad.
