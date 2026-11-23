# gRPC entre Front y Logística

## Decisión

Se introduce gRPC para la operación síncrona de actualización del estado de una entrega, llamada desde `front-service` a `logisticas-service`. El navegador conserva HTTP/REST hacia Front; gRPC se usa en el salto interno entre aplicaciones Java.

`donaciones-service` publica las nuevas entregas a RabbitMQ mediante `ProductorLogistica`, y `logisticas-service` las consume en `DonacionListener`. Ese flujo es asíncrono y desacoplado, por lo que permanece en RabbitMQ. `LOGISTICAS_URL` existe en la configuración de Donaciones, pero no se encontraron consumidores de esa propiedad en sus fuentes Java.

`front-service` sí contiene un cliente HTTP real hacia Logística (`LogisticasClient`). Para acotar el cambio, se migra una operación de negocio concreta: el cambio de estado de la entrega. Las consultas y demás comandos de administración siguen en REST por ahora. Esto permite mostrar el uso de gRPC sin migrar todo el CRUD ni introducir gRPC en el navegador.

## Contrato compartido

El contrato vive una sola vez en `grpc-contract`. Maven genera desde allí los mensajes Protocol Buffers y el stub Java. El artefacto `grpc-contract` es una dependencia normal de `front-service` (cliente) y `logisticas-service` (servidor), por lo que ambos compilan contra la misma definición.

RPC implementado:

```text
LogisticaService/ActualizarEstadoEntrega
```

La solicitud lleva `id_donacion`, `estado`, `foto_url` y `justificacion`; la respuesta devuelve un mensaje de confirmación. Se usan cadenas vacías para los campos opcionales porque los escalares `string` de proto3 no representan `null` sin un campo `optional` o un wrapper.

## Cambios realizados

### Módulo contrato

- `pom.xml` raíz: agrega `logistica-grpc-contract` al reactor antes de los servicios que lo consumen.
- `grpc-contract`: configura `protobuf-maven-plugin` y `protoc`/`protoc-gen-grpc-java` para generar código durante la compilación.
- `grpc-contract`: define el servicio y los mensajes compartidos.

### logisticas-service (servidor)

- `logisticas-service/pom.xml`: agrega la dependencia al contrato y el runtime de gRPC.
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/grpc/LogisticaGrpcServer.java`: publica el RPC en el puerto configurable, adapta la solicitud al DTO existente y delega en `EntregaService.actualizarEstado`. Traduce errores a códigos gRPC (`INVALID_ARGUMENT`, `NOT_FOUND`, `FAILED_PRECONDITION` e `INTERNAL`).
- `logisticas-service/src/main/resources/application.properties`: define `GRPC_SERVER_PORT` con default `9090`.
- `logisticas-service/Dockerfile`: declara el puerto gRPC además del HTTP.
- `logisticas-service/.env.example`: documenta el puerto usado fuera de Compose.

### front-service (cliente)

- `front-service/pom.xml`: agrega el mismo artefacto de contrato y runtime gRPC.
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/clients/LogisticaGrpcClient.java`: crea el canal, aplica deadline de cinco segundos y llama al stub generado.
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/clients/LogisticasClient.java`: enruta `actualizarEstadoEntrega` por gRPC; los demás métodos del cliente continúan usando REST.
- `front-service/src/main/resources/application.properties` y `.env.example`: permiten configurar el host y puerto gRPC.

### Docker Compose

- `docker-compose.yml`: configura el servidor en `9090` y el cliente con destino `logisticas-service:9090`. El puerto no se publica en el host; permanece en la red interna de Compose.

## Compilar y ejecutar

Desde la raíz, Maven incluye automáticamente el contrato cuando se compilan los servicios con `-am`:

```bash
mvn -pl front-service -am package -DskipTests
mvn -pl logisticas-service -am package -DskipTests
docker compose up --build
```

En ejecución local sin Compose, configurar `GRPC_SERVER_PORT=9090` para Logística y `LOGISTICAS_GRPC_HOST=localhost`, `LOGISTICAS_GRPC_PORT=9090` para Front. El `.env.example` solo contiene valores de ejemplo; las direcciones reales de infraestructura se configuran por entorno.

La respuesta REST del Front a sus vistas no cambia; solo cambia el transporte del salto interno para esta operación. Los cambios de estado continúan aplicando las mismas reglas de negocio porque se delegan al `EntregaService` existente.

## Alcance y siguientes pasos

- La migración es parcial: listados, rutas, camiones, choferes y otras operaciones internas del Front continúan en HTTP/REST.
- RabbitMQ sigue transportando nuevas entregas y eventos de trazabilidad.
- Si se decide migrar más operaciones, se deben agregar métodos al `.proto` compartido y adaptar cliente/servidor en el mismo cambio.
- En producción, el canal debe configurarse con TLS y autenticación de servicio. El puerto gRPC no debe exponerse públicamente sin controles de acceso.
- Donaciones → Incentivos: Donaciones tiene un cliente HTTP para notificar el impacto de una donación. Podría migrarse a gRPC, pero es una llamada puntual y ya hay lógica de reintento/outbox. HTTP cumple bien ese caso; el valor de gRPC sería bajo. Considerar si aparece una necesidad concreta de más volumen, menor latencia o un contrato interno más estricto.
- La documentación también señala como siguiente paso configurar TLS y autenticación para el canal gRPC antes de exponerlo fuera de la red interna.

# Rate Limiting

| Servicio / entrada | Prioridad | Qué limitar |
|---|---|---|
| `front-service` | Alta | Solicitudes por IP o usuario autenticado; priorizar login, consultas de seguimiento y operaciones que disparan procesos costosos. |
| `donaciones-service` | Alta | Alta de donaciones e importación de CSV, por su impacto en bases de datos y procesamiento. |
| `logisticas-service` | Media-alta | Planificación de rutas, cambios de estado y endpoints administrativos. El servidor gRPC también debería tener límites de concurrencia o llamadas. |
| `incentivos-service` | Media | Endpoints que crean impactos o modifican perfiles; proteger especialmente llamadas internas si pueden reintentarse. |
| `notificaciones-service` | Media | Creación de notificaciones para evitar que una ráfaga genere envíos o acumulación excesiva. |

aplicaría el rate limiting en las entradas HTTP de los servicios, donde llegan solicitudes externas o acciones que pueden consumir recursos. En este sistema, lo más práctico es centralizarlo en Envoy delante de front-service y, si quieren proteger también las APIs internas, poner un límite adicional para el tráfico que llega directamente a los servicios.

## Dónde colocarlo:
- Envoy a la entrada pública, antes de front-service, limita el tráfico externo a toda la aplicación.
- Para limitar una API de dominio directamente, Envoy debe estar delante de ese servicio y ser el único camino de entrada. Si los puertos de los servicios siguen publicados y accesibles por fuera, el tráfico podría saltarse el proxy.
- Para gRPC, Envoy puede aplicar límites a métodos específicos; por ejemplo, al RPC de actualización de estado en Logística.
- RabbitMQ no se limita con el rate limiting HTTP/gRPC de Envoy. Para proteger esos consumidores se ajustan concurrencia, prefetch, colas y capacidad de procesamiento del broker.

Como los servicios de dominio también publican puertos en Compose, para que la protección sea efectiva habría que revisar qué puertos deben quedar accesibles desde el host y cuáles solo dentro de la red interna.
