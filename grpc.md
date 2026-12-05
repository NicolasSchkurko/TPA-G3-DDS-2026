# gRPC entre Front, Donaciones y Logística

## Decisión

Se introduce gRPC para la operación síncrona de actualización del estado de una entrega, llamada desde `front-service` a `logisticas-service`. El navegador conserva HTTP/REST hacia Front; gRPC se usa en el salto interno entre aplicaciones Java.

También se migra el cambio síncrono del estado de una donación desde `front-service` a `donaciones-service`. Las lecturas y el resto del CRUD de Donaciones desde Front permanecen en REST. Donaciones → Logística sigue siendo asíncrono por RabbitMQ, tal como requiere el enunciado.

`donaciones-service` publica las nuevas entregas a RabbitMQ mediante `ProductorLogistica`, y `logisticas-service` las consume en `DonacionListener`. Ese flujo es asíncrono y desacoplado, por lo que permanece en RabbitMQ. `LOGISTICAS_URL` existe en la configuración de Donaciones, pero no se encontraron consumidores de esa propiedad en sus fuentes Java.

`front-service` sí contiene un cliente HTTP real hacia Logística (`LogisticasClient`). Para acotar el cambio, se migra una operación de negocio concreta: el cambio de estado de la entrega. Las consultas y demás comandos de administración siguen en REST por ahora. Esto permite mostrar el uso de gRPC sin migrar todo el CRUD ni introducir gRPC en el navegador.

## Contrato compartido

Los contratos viven centralizados en `grpc-contract`: `logistica.proto` define el servicio de Logística y `donaciones.proto` define el servicio de Donaciones. Cada contrato tiene su propio paquete Protobuf y Java para mantener separados los namespaces. Maven genera los mensajes y stubs durante la compilación; Front y cada servicio dependen del mismo artefacto.

RPC implementado:

```text
LogisticaService/ActualizarEstadoEntrega
DonacionesService/CambiarEstadoDonacion
```

La solicitud lleva `id_donacion`, `estado`, `foto_url` y `justificacion`; la respuesta devuelve un mensaje de confirmación. Se usan cadenas vacías para los campos opcionales porque los escalares `string` de proto3 no representan `null` sin un campo `optional` o un wrapper.

`CambiarEstadoDonacion` recibe `id_donacion`, `nuevo_estado` y `justificacion`, y devuelve mensaje y estado aplicado. Ambos RPC comparten el contrato `grpc-contract`.

## Cambios realizados

### Módulo contrato

- `pom.xml` raíz: agrega `logistica-grpc-contract` al reactor antes de los servicios que lo consumen.
- `grpc-contract`: configura `protobuf-maven-plugin` y `protoc`/`protoc-gen-grpc-java` para generar código durante la compilación.
- `grpc-contract/src/main/proto/logistica.proto`: contrato de Front → Logística.
- `grpc-contract/src/main/proto/donaciones.proto`: contrato de Front → Donaciones, aislado en `ddsi.donaciones.v1` y `ar.edu.utn.frba.ddsi.donaciones.grpc.v1`.

### logisticas-service (servidor)

- `logisticas-service/pom.xml`: agrega la dependencia al contrato y el runtime de gRPC.
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/grpc/LogisticaGrpcServer.java`: publica el RPC en el puerto configurable, adapta la solicitud al DTO existente y delega en `EntregaService.actualizarEstado`. Traduce errores a códigos gRPC (`INVALID_ARGUMENT`, `NOT_FOUND`, `FAILED_PRECONDITION` e `INTERNAL`).
- `logisticas-service/src/main/resources/application.properties`: define `GRPC_SERVER_PORT` con default `9090`.
- `logisticas-service/Dockerfile`: declara el puerto gRPC además del HTTP.
- `logisticas-service/.env.example`: documenta el puerto usado fuera de Compose.

### donaciones-service (servidor)

- Depende de `grpc-contract` y del runtime gRPC.
- `DonacionesGrpcServer` expone `CambiarEstadoDonacion` en el puerto configurable `GRPC_SERVER_PORT` (default `9091`) y delega en `DonacionService.cambiarEstado`.
- El puerto `9091` se declara en el Dockerfile y se mantiene interno en Compose.

### front-service (cliente)

- `front-service/pom.xml`: agrega el mismo artefacto de contrato y runtime gRPC.
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/clients/LogisticaGrpcClient.java`: crea el canal, aplica deadline de cinco segundos y llama al stub generado.
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/clients/LogisticasClient.java`: enruta `actualizarEstadoEntrega` por gRPC; los demás métodos del cliente continúan usando REST.
- `front-service/src/main/resources/application.properties` y `.env.example`: permiten configurar el host y puerto gRPC.
- `DonacionesGrpcClient` invoca el RPC para cambiar el estado de la donación con deadline de cinco segundos; `DonacionesClient` conserva REST para las demás operaciones.
- Ambos clientes confían en la CA configurada y presentan el certificado de `front-service`.
- Los certificados de desarrollo se montan como archivos de solo lectura en `/run/grpc-certs`; `ca.key` no se monta en ningún contenedor.
- Los servidores requieren mTLS y un interceptor autoriza la identidad SAN URI `spiffe://ddsi.local/front-service`.

### Docker Compose

- `docker-compose.yml`: configura Logística en `9090` y Donaciones en `9091`; Front apunta a ambos servicios. Para desarrollo, Compose publica esos puertos solo en loopback (`19090`/`19091`); Envoy llama a los puertos internos por la red de Compose.

## Compilar y ejecutar

Desde la raíz, Maven incluye automáticamente el contrato cuando se compilan los servicios con `-am`:

```bash
mvn -pl front-service -am package -DskipTests
mvn -pl logisticas-service -am package -DskipTests
mvn -pl donaciones-service -am package -DskipTests
docker compose up --build
```

En ejecución local sin Compose, configurar `GRPC_SERVER_PORT=9090` para Logística, `GRPC_SERVER_PORT=9091` para Donaciones y los hosts/puertos `LOGISTICAS_GRPC_*` y `DONACIONES_GRPC_*` en Front. El `.env.example` solo contiene valores de ejemplo; las direcciones reales se configuran por entorno.

La respuesta REST del Front a sus vistas no cambia; solo cambia el transporte del salto interno para esta operación. Los cambios de estado continúan aplicando las mismas reglas de negocio porque se delegan a los servicios de dominio existentes.

## Alcance y siguientes pasos

- La migración es parcial: lecturas y demás operaciones administrativas de Front → Donaciones/Logística continúan en HTTP/REST; solo los cambios de estado de donación y entrega usan gRPC.
- RabbitMQ sigue transportando nuevas entregas y eventos de trazabilidad.
- Si se decide migrar más operaciones, se deben agregar métodos al `.proto` compartido y adaptar cliente/servidor en el mismo cambio.
- TLS mutuo está configurado para Front → Donaciones y Front → Logística. Los certificados de `certs/grpc-dev` son solo para desarrollo; producción requiere emitirlos y rotarlos mediante la PKI/gestor de secretos del entorno.
- En local, los puertos gRPC publicados se limitan a loopback. En nube, el acceso remoto debe quedar restringido por firewall/security group al servidor de Envoy; no abrirlos a Internet.
- Donaciones → Incentivos: Donaciones tiene un cliente HTTP para notificar el impacto de una donación. Podría migrarse a gRPC, pero es una llamada puntual y ya hay lógica de reintento/outbox. HTTP cumple bien ese caso; el valor de gRPC sería bajo. Considerar si aparece una necesidad concreta de más volumen, menor latencia o un contrato interno más estricto.

## Actualizacion en vivo de estados en el Front

- El navegador mantiene un flujo SSE autenticado en `/api/entidad/seguimiento/eventos`.
- `front-service` se suscribe a `logistica.eventos.exchange` en RabbitMQ y difunde invalidaciones, sin exponer datos de otras entidades.
- Al recibir un evento, el navegador vuelve a consultar el seguimiento y las donaciones por las APIs REST del Front; el polling existente queda como respaldo si se corta SSE.
- Cuando Front cambia el estado de una donacion por gRPC, tambien emite una invalidacion SSE local.
- gRPC sigue siendo el transporte interno de comandos sincronicos. SSE es el canal de notificacion hacia el navegador; Donaciones -> Logistica continua asincrono por RabbitMQ.

# Rate Limiting

Los cinco servicios HTTP tienen `RateLimitFilter`, con una rafaga de 120 solicitudes y reposicion a 120 tokens por minuto por proceso. En el Compose, el filtro del Front se desactiva (`RATE_LIMIT_ENABLED=false`) porque Caddy limita el ingreso publico; los otros cuatro servicios mantienen su filtro activo. Si se ejecuta Front directamente fuera del Compose, el filtro queda activo por defecto. Al agotarse el bucket responden `429 Too Many Requests` con `Retry-After`; los health checks quedan excluidos. Se ajusta con `RATE_LIMIT_REQUESTS` y `RATE_LIMIT_WINDOW_SECONDS`.

### Limite para gRPC a traves de Envoy

La configuracion esta en `deploy/docker/envoy/grpc-ratelimit.yaml` y se carga desde el servicio `grpc-proxy` de `docker-compose.yml`. Limita el trafico gRPC que va de `front-service` a `donaciones-service` y `logisticas-service`:

- Front se conecta a Envoy por el listener `19091` para Donaciones y `19090` para Logistica.
- Cada listener aplica su propio filtro `envoy.filters.http.local_ratelimit`, con un bucket de 60 tokens que repone 60 tokens cada 60 segundos. Permite una rafaga inicial de 60 RPC y luego un promedio de 60 por minuto, compartido entre todas las llamadas que pasan por ese listener.
- Cuando se agota el bucket, Envoy rechaza la llamada con HTTP `429` e incluye `Retry-After`.
- Envoy recibe la conexion de Front por mTLS, verificando la CA y la identidad SPIFFE. Luego establece mTLS hacia el servicio de destino con el certificado cliente de Front; los servidores siguen validando esa identidad.
- Los puertos del proxy no se publican en el host.

### Ubicacion en servidores separados

Envoy conserva los nombres DNS `donaciones-service` y `logisticas-service` como identidades estables: son los destinos `STRICT_DNS` y coinciden con el SAN DNS de los certificados de servidor. Al mover un backend, actualizar esos registros DNS privados para que apunten a la nueva IP; no cambiar el cluster ni el SNI del certificado. El DNS debe ser resoluble desde el contenedor `grpc-proxy`.

Si Envoy y los backends estan en servidores distintos, publicar `9091` para Donaciones y `9090` para Logistica. Compose los liga por defecto a loopback con puertos altos (`19091`/`19090`) para desarrollo; se configura con `DONACIONES_GRPC_BIND_ADDRESS`, `DONACIONES_GRPC_HOST_PORT`, `LOGISTICAS_GRPC_BIND_ADDRESS` y `LOGISTICAS_GRPC_HOST_PORT` en el `.env` raiz. En nube se puede usar `0.0.0.0` para que el binding sobreviva a un cambio de IP, siempre que el firewall/security group solo permita conexiones desde Envoy. Los DNS privados estables `donaciones-service` y `logisticas-service` se actualizan para apuntar a la nueva IP; Envoy re-resuelve esos destinos con `STRICT_DNS` y el SAN/SNI de los certificados no cambia.

Ejemplo para ejecutar solo los componentes de cada host desde el Compose compartido:

```bash
# Host de Front: Caddy, Front y Envoy
docker compose up -d --build caddy grpc-proxy front-service

# Host de Donaciones
docker compose up -d --build donaciones-service

# Host de Logistica
docker compose up -d --build logisticas-service
```

Caddy acepta `FRONT_DOMAIN` y `FRONT_UPSTREAM` desde el `.env` raiz. El primero fija el hostname publico (por defecto `localhost`) y el segundo el destino HTTP del Front; usar un nombre DNS privado estable para que un cambio de IP solo requiera actualizar DNS. `FRONT_PUBLIC_URL` define el origen que usa el Front para links y redirects de Keycloak (default `http://localhost:8080`; con Caddy local, `https://localhost`). Si Caddy corre en otro servidor, el Front publica el puerto 8080 con `FRONT_BIND_ADDRESS=0.0.0.0` y el firewall solo acepta conexiones desde Caddy. Para dominios publicos Caddy gestiona TLS automaticamente; para `localhost` usa su CA local. Keycloak debe tener permitido el callback HTTPS de ese hostname. La configuracion base coloca Caddy y Envoy junto al Front; los limites siguen siendo por proceso y requieren coordinacion distribuida si se escala cualquiera de los proxies.

La observabilidad usa contadores separados: `tpa.http.rate_limit.rejected` para los rechazos HTTP y `envoy_http_local_rate_limit_enforced` para los RPC rechazados por Envoy. Prometheus recolecta ambos y el dashboard `TPA - Vista general` los muestra en paneles propios. El contador `tpa.notificaciones.envios{resultado="4xx_transitorio"}` sigue midiendo respuestas transitorias de n8n, incluidos sus `429`; no mide los rechazos de nuestros limitadores.

RabbitMQ corre en una VM externa, por lo que no se agrega un proxy de mensajes en este Compose. Los consumidores usan prefetch y concurrencia acotados para limitar el trabajo simultaneo y los mensajes sin confirmar; en Front y Logistica el valor predeterminado queda en un mensaje en vuelo. Esto aplica backpressure al consumo, pero no fija un maximo de publicaciones por segundo. Un limite de entrada de publicaciones requiere una politica/plugin en el broker o limitacion en los productores, y debe configurarse en la VM de RabbitMQ.

Los filtros HTTP y los buckets de Envoy son locales a cada proceso. Si se despliegan varias replicas, el limite agregado se multiplica; para mantener un presupuesto comun hace falta un gateway/limitador distribuido.
