# Guías TPA G3 DDS 2026

**Logística · Donaciones · Incentivos · Frontend · Observabilidad**

Documento único que reúne las cinco guías para el coloquio. Cada guía conserva
sus secciones originales (`qué hace`, piezas, modelo, flujos, integraciones,
decisiones y demo).

## Índice

0. cambios antes de la defensa
1. Servicio de Logística
2. Servicio de Donaciones
3. Servicio de Incentivos
4. Frontend
5. Observabilidad y monitoreo

---

## cambios antes de la defensa

Esta sección reúne los cambios de último momento que no formaban parte de las guías originales y las respuestas cortas para la defensa. El resto del documento se mantiene igual.

### 1. Aceptación de términos para todos los roles: de rol a atributos versionados

**Antes:** al aceptar, el front asignaba el rol de realm `TERMINOS_ACEPTADOS` y el interceptor lo buscaba en las autoridades del usuario. El rol viajaba en `realm_access.roles` del ID token.

**Ahora:** la aceptación se guarda en la cuenta de Keycloak con **un atributo por rol**, para poder cambiar las condiciones de un rol sin obligar a los demás a aceptar de nuevo:

| Rol | Versión | Fecha |
|---|---|---|
| Donante | `terminosAceptadosDonante` | `terminosAceptadosEnDonante` |
| Entidad | `terminosAceptadosEntidad` | `terminosAceptadosEnEntidad` |
| Chofer | `terminosAceptadosChofer` | `terminosAceptadosEnChofer` |
| Admin | `terminosAceptadosAdmin` | `terminosAceptadosEnAdmin` |

Cada atributo de versión guarda `v1` y el de fecha un ISO-8601 UTC.

- La versión vigente de cada rol vive en el enum `RolTerminos` (`DONANTE`, `ENTIDAD`, `CHOFER`, `ADMIN`). Cambiar la versión de un rol hace que solo esos usuarios vuelvan a aceptar.
- `TerminosAceptacionInterceptor` protege los portales de los cuatro roles y las páginas privadas compartidas (`/admin/**`, `/chofer/**`, `/donante/**`, `/entidad/**`, `/panel`, `/perfil`, `/realizar-donacion`, `/notificaciones/**`, `/cuenta/**`, `/rol/**`), excepto `/aceptar-terminos`. Consulta los atributos por el `sub` autenticado con la Admin API y cachea en la sesión la versión aceptada de cada rol.
- `POST /aceptar-terminos` valida `aceptaTerminos=true` y llama a `KeycloakRegistrationClient.marcarTerminosAceptados(sub, rolesPendientes)`. El cliente hace GET del usuario, fusiona los atributos existentes, escribe los atributos de los roles pendientes, conserva `username`, `email`, `firstName`, `lastName` y `emailVerified`, y **relee** para verificar que quedaron persistidos. Si no quedaron, lanza error y el usuario no pasa.
- El registro (`/register`) sigue exigiendo el checkbox y ahora registra la aceptación del rol elegido. Los usuarios creados por un administrador (por ejemplo, un chofer) aceptan en su primer ingreso. Las cuentas que ya existían también aceptan en el próximo ingreso.
- La aceptación **no** viaja en el ID token ni se mezcla con los roles de la aplicación.

**Configuración del realm:** los ocho atributos deben estar declarados en el user profile. Están en `deploy/infra2-keycloak/user-profile.json`, embebidos en `deploy/local/keycloak/ddsi-realm.json` y `deploy/infra2-keycloak/realm-ddsi.json`, y se aplican de forma idempotente con `deploy/infra2-keycloak/post-import.sh` (`kcadm update users/profile`). Se declaran con `view/edit` solo para `admin`; el service account `front-registration` los escribe por la Admin API.

> **Corrección técnica:** en Keycloak 26.1 `UnmanagedAttributePolicy` solo admite `ENABLED`, `ADMIN_VIEW` y `ADMIN_EDIT`. No existe `DISABLED`: la política deshabilitada es el comportamiento por defecto cuando el campo se omite. El `user-profile.json` no lo declara a propósito; si se pusiera `DISABLED`, el import/update fallaría.

### 2. ¿Por qué en Keycloak y no en la base de donaciones?

Para el alcance actual conviene Keycloak:

- la aceptación es un dato de **identidad/consentimiento**, no de donaciones ni de logística;
- el `sub` es el identificador estable;
- un usuario creado por un admin puede no tener fila de identidad en donaciones, y el email puede cambiar;
- no agrega endpoint, tabla, migración ni un nuevo paso crítico entre servicios;
- ante error de Keycloak la verificación devuelve un mapa vacío: **falla cerrado**, el usuario no entra.

Una tabla propia gana si se necesita **historial inmutable** (todas las aceptaciones, no solo la última), reportes por SQL, evidencia legal o independencia del IdP. Si se migra, lo natural es una tabla append-only `aceptaciones_terminos` con `sub`, `rol`, `version`, `aceptado_en` e `ip`/`user_agent` si aplica, en el servicio dueño de identidades o en logística guardando el `sub`; no conviene meterla “dentro de donaciones” solo porque ahí esté la base.

### 3. Seguridad: qué cubre y qué queda pendiente

**Cubre:**

- El usuario no puede auto-marcarse: los atributos son `view/edit: ["admin"]`; la consola de cuenta no puede editarlos.
- No hay IDOR: el backend escribe siempre para el `sub` de la sesión, no para un id que venga del request.
- La fecha la genera el servidor en UTC, no el cliente.
- El `POST` está protegido por CSRF (Spring Security + `th:action`).
- La verificación posterior a la escritura hace que un fallo de Keycloak no deje pasar al usuario.
- Si el user profile no está aplicado, los atributos no se guardan y el sistema falla cerrado.

**Riesgos a cuidar:**

- **Service account `front-registration` con `manage-users`:** si se filtra su secret, puede editar perfiles y roles. Ya era un privilegio necesario para el registro; cuidar el `.env`/secret manager, rotarlo y no exponer la Admin API fuera de la red interna.
- **Configuración del realm:** si alguien habilita atributos no gestionados (`ENABLED`), el usuario podría editarlos y saltear el bloqueo. Mantener el `user-profile.json` versionado y revisado.
- **Caché de sesión:** guarda la **versión aceptada por rol**, no un booleano. Si se sube la versión de un rol, ese rol vuelve a quedar pendiente; si la sesión es persistente, la comparación igual lo detecta.
- **Disponibilidad de Keycloak:** el primer request de cada rol consulta la Admin API. Si está caída, el usuario ve la pantalla de aceptación y el POST falla: se prioriza no dejar pasar antes que la disponibilidad.
- **Auditoría:** Keycloak conserva la última aceptación de cada rol. Si se necesita evidencia histórica, ahí sí hace falta la tabla append-only.

### 4. Checklist para la defensa

- Si preguntan “¿dónde está la aceptación?”: en atributos de usuario de Keycloak, uno por rol, no en un rol de realm.
- Si preguntan “¿cómo sé que no lo falsea?”: atributos admin-only, escritura server-side con el `sub` de la sesión, CSRF y verificación posterior.
- Si preguntan “¿por qué no una tabla?”: identidad estable, usuarios sin fila de dominio garantizada, menos acoplamiento; una tabla se justifica por auditoría/historial.
- Si preguntan “¿qué pasa si cambia la versión?”: se cambia la versión de ese rol en `RolTerminos`; los que tienen la versión anterior vuelven a aceptar y los demás roles no se enteran.
- Si preguntan “¿y los usuarios que ya existían?”: en el próximo ingreso el interceptor no encuentra la versión de su rol y los manda a `/aceptar-terminos`.
- En una instancia ya importada: correr `bash deploy/infra2-keycloak/post-import.sh`; los usuarios que habían aceptado con el atributo viejo van a aceptar una vez más.

---

## Parte 1 — Servicio de Logística

# Servicio de logística — guía para el coloquio

`logisticas-service` es el microservicio que se ocupa de **llevar la donación desde el depósito hasta la entidad beneficiaria**. Recibe las donaciones que ya fueron asignadas por matchmaking, las registra como ítems de entrega, planifica rutas, asigna choferes, sigue el ciclo de cada entrega y publica eventos de trazabilidad para que el resto del sistema se entere.

- **Puerto HTTP:** `8086` (REST + Swagger en `/api-docs`).
- **Puerto gRPC:** `9090` (lo usa `front-service`).
- **Base:** MongoDB, base `logistica`.
- **Integración:** RabbitMQ para entrada y salida; HTTP para el callback del proveedor de rutas; gRPC/REST para el front.

La idea central para el coloquio es esta: **logística es dueña del estado logístico, no del estado de la donación**. No llama a `donaciones-service` ni a incentivos ni a notificaciones. Recibe un mensaje, trabaja sobre su propia base y publica eventos. El resto del sistema reacciona a esos eventos.

![Arquitectura e integraciones](../diagramas/logistica-arquitectura.png)

---

## 1. Qué hace y qué no hace

**Hace:**

- Registrar cada donación asignada como un `ItemEntrega` en estado `PENDIENTE`.
- Agrupar ítems pendientes en rutas, con paradas por entidad beneficiaria.
- Pedirle las rutas a un proveedor externo (hoy simulado) y procesar su callback.
- Asignar camiones y choferes disponibles.
- Llevar el ciclo `PENDIENTE → EN_CAMINO → RECIBIDA → ENTREGADA`, con la variante `NO_RECIBIDA`.
- Publicar eventos: `INICIO_RUTA`, `ENTREGA_EN_CAMINO`, `RECEPCION_CONFIRMADA`, `ENTREGA_CONFIRMADA`, `ENTREGA_FALLIDA`, `REINGRESO_DEPOSITO`.
- Exponer el seguimiento de rutas y el estado de las entregas.

**No hace:**

- No decide a qué entidad va una donación: eso lo resuelve el matchmaking de `donaciones-service`.
- No notifica directamente al donante ni a la entidad: publica eventos y `donaciones-service` dispara las notificaciones.
- No conoce el estado completo de la donación (`EN_DEPOSITO`, `ASIGNADO`, `ENTREGADO`, etc.): solo su estado logístico.
- No consulta a `donaciones-service` para armar la entrega: el mensaje trae todo lo necesario (ids, bienes, dirección de la entidad).

---

## 2. Las piezas de la arquitectura

| Pieza | Rol |
|---|---|
| `DonacionListener` | Consume la cola de integración. Valida, reintenta y delega el alta. |
| `EntregaService` | Fachada de entregas: alta, consulta y cambio de estado; coordina la sincronización con la ruta. |
| `GestorEntregas` | Crea los `ItemEntrega` (resolviendo la entidad/dirección destino) y aplica las transiciones de su ciclo de vida. |
| `GestorRutas` | Arma la URL de seguimiento y publica el inicio de ruta; refresca y sincroniza los ítems embebidos en la ruta. |
| `RutaService` | Inicia y termina rutas, consulta rutas activas y arma el DTO con el depósito. |
| `PlanificadorDeRutasScheduler` | Se dispara por cron, junta pendientes y camiones, y llama al planificador. |
| `PlanificadorDeRutas` | Parte en lotes, valida el callback y arma las rutas. |
| `ProveedorRutasExterno` | Interfaz del proveedor. Hoy se usa `ProveedorRutasExternoSimulado`. |
| `GestorAsignacionChoferes` | Reserva choferes y persiste solo las rutas que consiguen uno. |
| `PublicadorEventosLogistica` | Infraestructura: persiste los eventos y los publica **después del commit**. |
| `EventoLogisticaService` | API de polling de eventos (`GET /api/eventos`). |
| `DonacionListener` / `EventosListener` (en donaciones) | Consumen la cola de integración y la de eventos, respectivamente. |

### Por qué MongoDB

Porque el agregado natural es un documento: una `Ruta` con sus `Parada`s y los `ItemEntrega` embebidos se lee y se escribe entera. No hay joins entre rutas, paradas e ítems; el seguimiento necesita la ruta completa. Además, MongoDB permite:

- `@Version` para concurrencia optimista.
- Índices sobre arrays anidados (`paradas.items._id`).
- TTL para los eventos (`evento_logistica.fecha`, 30 días).
- `findAndModify` atómico para reservar un chofer.

El costo es la consistencia entre el ítem “autoritativo” (`item_entrega`) y la copia embebida en la ruta; el código lo resuelve con `GestorRutas.obtenerRutaActualizada` y `sincronizarItem`.

---

## 3. Modelo de datos

| Documento | Campos importantes | Notas |
|---|---|---|
| `item_entrega` | `_id = idDonacion`, `cantidad`, `unidad`, `estado`, `fechaCambioEstado`, `fotoComprobante`, `fotoRecepcion`, `entidadDestino`, `eventos` | Es la **copia autoritativa** del ítem. El `_id` es el id de la donación: eso da idempotencia gratis. |
| `ruta` | `idRuta`, `camionAsignado` (embebido), `fechaProgramada`, `estado`, `urlSeguimiento`, `paradas` | `paradas` embebe `Parada`, y cada parada embebe sus `ItemEntrega`. |
| `parada` | `idParada`, `direccion`, `entidadDestino`, `items` | Se agrupa por entidad destino, no por donación. |
| `camiones` | `patente` (`_id`), `chofer` embebido, capacidades, `disponible`, `pesoOcupado`, `volumenOcupado`, `ciudadDestinoActual` | El camión se ocupa al asignarle chofer y se resetea al terminar la ruta. |
| `choferes` | `_id`, `nombre`, `email`, `disponible`, `activo`, `fechaBaja` | Baja lógica: nunca se borra físicamente. |
| `entidad_destino` | `_idEntidadBeneficiaria`, `direccionDestino` | Catálogo local; se crea si no existe. |
| `evento_logistica` | `_id` secuencial, `tipoEvento`, `fecha` (TTL 30 días), `referenciaId`, `justificacion`, `payloadJson` | Es el historial completo y la fuente del polling. |
| `secuencias` | `_id = "evento_logistica"`, `valor` | Genera ids secuenciales con `findAndModify` + upsert. |
| `configuracion` | `clave`, `valor` | Cron, depósito y reintentos editables desde el admin. |

**Relaciones importantes:**

- Una `Ruta` tiene un `Camion` y un `Chofer` embebidos (snapshot).
- Una `Ruta` tiene N `Parada`s; cada `Parada` tiene N `ItemEntrega`.
- Un `ItemEntrega` pertenece a lo sumo a una ruta activa.
- Los eventos viven aparte, en `evento_logistica`; el ítem guarda solo el último evento para no crecer sin límite.

**Índices que importan:**

- `ruta.paradas.items._id`: responder “¿qué ruta lleva esta donación?” sin escanear toda la colección.
- `ruta.camionAsignado.chofer._id + estado`: rutas de un chofer.
- `ruta.estado`: rutas activas.
- `item_entrega.estado`: pendientes y no recibidas.
- TTL de `evento_logistica.fecha`.

---

## 4. Flujo 1 — Llega una donación asignada

![Secuencia: recibir una donación](../diagramas/logistica-secuencia-recibir-donacion.png)

1. `donaciones-service` termina de asignar la propuesta y, **después del commit**, publica un `EntregaDTO` en el exchange `logistica.integracion.hash`.
2. El exchange es **consistent-hash** y usa el header `x-id-donacion` (el menor UUID del mensaje). Todos los mensajes de la misma donación caen en la misma cola y los procesa la misma instancia, en orden.
3. `DonacionListener` recibe el mensaje y llama a `EntregaService.procesarPeticion`.
4. `GestorEntregas.registrar` valida el payload: que no sea nulo, que traiga resumen y entidad, que las listas de bienes e ids existan y tengan el mismo tamaño.
5. `GestorCatalogoUbicaciones.resolverEntidad` busca la entidad por id. Si no existe, resuelve o crea país, provincia, ciudad y dirección. Es idempotente por nombre.
6. El alta corre en una transacción aparte (`REQUIRES_NEW`), igual que la resolución del catálogo de ubicaciones.
7. Por cada bien, se fija si ya existe un `ItemEntrega` con ese `idDonacion`:
   - Si existe, se omite (mensaje repetido).
   - Si no, se guarda un `ItemEntrega` en `PENDIENTE` con cantidad, unidad, entidad destino y fecha.
8. Si todo sale bien, el listener hace ACK.

**Manejo de errores:**

- `IllegalArgumentException` (payload inválido): se descarta y se hace ACK. Reintentar no cambia nada.
- `DataIntegrityViolationException` (otra instancia ganó la carrera): se hace ACK. El ítem ya está.
- `RuntimeException` (fallo de infraestructura): se reintenta hasta 3 veces con 2 segundos de espera. Si se agotan, se rechaza sin requeue y el mensaje va a `logistica.integracion.dlq`.

**Garantía:** el broker entrega **at-least-once**. La idempotencia no viene de “exactly-once”, viene de que `ItemEntrega._id` es el id de la donación y de que el alta tolera duplicados.

---

## 5. Flujo 2 — Planificación de rutas

![Secuencia: planificar rutas](../diagramas/logistica-secuencia-planificar-rutas.png)

1. `ConfiguracionJobsConfig` programa `PlanificadorDeRutasScheduler.iniciarPlanificacionAutomatica` con un `CronTrigger` en `America/Argentina/Buenos_Aires`. Por defecto: `0 0 2 * * ?` (2 AM). También se puede disparar a mano con `POST /api/PlanificacionRutas/planificar-manual`.
2. El scheduler lee:
   - Rutas en `PROGRAMADA` o `EN_CURSO` para excluir los ítems que ya están cubiertos.
   - `ItemEntrega` en `PENDIENTE`.
   - Camiones con `disponible = true`.
3. Si no hay pendientes o no hay camiones, no planifica.
4. `PlanificadorDeRutas.iniciarPlanificacion` parte los pendientes en lotes de hasta 100 ítems y reparte los camiones en subconjuntos **disjuntos** (un camión no puede estar en dos lotes del mismo día).
5. Le pide la planificación al proveedor externo. El simulado:
   - Agrupa los ítems por ciudad de la entidad destino.
   - Prefiere un camión que ya vaya a esa ciudad; si no, uno vacío.
   - Verifica peso y volumen antes de cargar.
   - Espera 2 segundos y hace un `POST` al callback.
6. El callback (`POST /api/PlanificacionRutas/callback`) recibe un mapa `patente → [ids de donación]`.
7. `PlanificadorRutasService`:
   - Parsea el JSON y valida el formato.
   - Trae camiones e ítems con `findAllById`.
   - Si falta un id, rechaza todo con 400 antes de armar nada.
8. `PlanificadorDeRutas.procesarCallbackRutas` arma una `Ruta` por patente:
   - Agrupa los ítems por entidad destino, creando una `Parada` por entidad.
   - Valida que la ruta no exceda peso ni volumen del camión. Si el proveedor se pasó, lanza `IllegalStateException` → 422.
   - Actualiza la ocupación del camión con el peso y volumen reales de la ruta.
   - Deja la ruta en `PROGRAMADA`, pero **todavía no la persiste**.
9. `GestorAsignacionChoferes.asignarChoferes`:
   - Toma choferes activos y disponibles que no estén en rutas activas.
   - Reserva al chofer con `findAndModify` (`disponible = true` → `false`) para que dos callbacks concurrentes no elijan al mismo.
   - Revalida que el chofer no haya quedado en una ruta activa.
   - Persiste camión, parada, ítems y ruta. El camión queda ocupado hasta que la ruta se termine.
   - Vuelve a marcar al chofer como disponible: la ruta `PROGRAMADA` ya lo referencia; se ocupará cuando inicie la ruta.
10. Si no hay choferes suficientes, **solo se persisten las rutas que consiguieron chofer**. Las demás no se guardan y sus ítems siguen `PENDIENTE` para la próxima planificación.

**Si el proveedor falla:** el simulado loguea el error y no hay callback. Los ítems quedan `PENDIENTE` y se reintenta en la próxima corrida o con la planificación manual. No se pierde nada.

**Si el callback es inválido:** 400 y no se persiste nada. Si el proveedor devuelve una ruta que excede la capacidad: 422 y no se persiste nada.

---

## 6. Flujo 3 — Ciclo de vida de la entrega

![Secuencia: ciclo de entrega](../diagramas/logistica-secuencia-ciclo-entrega.png)

### 6.1 Inicio de la ruta

El chofer marca el inicio con `PATCH /api/rutas/chofer/{idChofer}/iniciar`.

- La ruta pasa de `PROGRAMADA` a `EN_CURSO`.
- Se publica `INICIO_RUTA` con la lista de ids de todas las donaciones de la ruta y la `urlSeguimiento` (por defecto `http://localhost:8080/seguimiento/{idRuta}`).
- El chofer queda ocupado.
- **Ojo:** los ítems no pasan a `EN_CAMINO` automáticamente. El chofer tiene que marcar cada entrega cuando arranca esa parada.

### 6.2 Entrega en camino

`PATCH /api/entregas/{idDonacion}/estado` con `EN_CAMINO`.

- El ítem debe estar `PENDIENTE`.
- La ruta que lo contiene debe estar `EN_CURSO`; si no, 409.
- El ítem pasa a `EN_CAMINO` y se publica `ENTREGA_EN_CAMINO`.
- Se sincroniza la copia embebida en la ruta.

### 6.3 Recepción por la entidad

`PATCH /api/entregas/{idDonacion}/estado` con `RECIBIDA` y `fotoUrl`.

- El ítem debe estar `EN_CAMINO`.
- La foto es obligatoria.
- El ítem pasa a `RECIBIDA`, se guarda `fotoRecepcion` y se publica `RECEPCION_CONFIRMADA`.

### 6.4 Cierre por el chofer

`PATCH /api/entregas/{idDonacion}/estado` con `ENTREGADA` y `fotoUrl`.

- El ítem debe estar `RECIBIDA`: primero la entidad tiene que haber confirmado la recepción.
- La foto es obligatoria.
- El ítem pasa a `ENTREGADA`, se guarda `fotoComprobante` y se publica `ENTREGA_CONFIRMADA` con fecha, hora, patente y nombre del chofer.

### 6.5 Entrega fallida

`PATCH /api/entregas/{idDonacion}/estado` con `NO_RECIBIDA` y `justificacion`.

- El ítem debe estar `EN_CAMINO`.
- La justificación es obligatoria.
- El ítem pasa a `NO_RECIBIDA` y se publica `ENTREGA_FALLIDA` con el motivo.

### 6.6 Reingreso a depósito

`PATCH /api/entregas/{idDonacion}/estado` con `PENDIENTE`.

- Solo se permite si el ítem está `NO_RECIBIDA` (o `EN_CAMINO` al cerrar la ruta).
- El ítem vuelve a `PENDIENTE` y se publica `REINGRESO_DEPOSITO`.
- Vuelve a ser candidato para la próxima planificación.

### 6.7 Fin de la ruta

`PATCH /api/rutas/chofer/{idChofer}/terminar`.

- Si queda algún ítem `RECIBIDA`, falla con 409: hay que cerrar la entrega antes de terminar la ruta.
- Los ítems `ENTREGADA` se **eliminan de `item_entrega`**. El histórico queda en la ruta y en `evento_logistica`.
- Los ítems `EN_CAMINO` o `NO_RECIBIDA` se reingresan a `PENDIENTE` y se publica `REINGRESO_DEPOSITO`.
- Los ítems que todavía están `PENDIENTE` (nunca se iniciaron) siguen pendientes y vuelven a ser candidatos; no se borran.
- Se libera el chofer y se resetea el camión (chofer, ocupación y disponibilidad).
- La ruta pasa a `FINALIZADA`.

---

## 7. Flujo 4 — Eventos de trazabilidad

![Secuencia: eventos](../diagramas/logistica-secuencia-eventos.png)

Cada cambio de estado relevante hace dos cosas:

1. **Persiste** un `EventoLogistica` en MongoDB. El id es secuencial y se genera con `findAndModify` + upsert sobre la colección `secuencias`.
2. **Publica** el evento en RabbitMQ al exchange `logistica.eventos.exchange` con routing key `logistica.evento`, **después del commit** de la transacción.

La publicación se registra con `TransactionSynchronization.afterCommit`. Si la transacción hace rollback, el evento no se publica. Si Rabbit falla después del commit, el error se loguea pero la operación de negocio ya está commiteada; el evento queda persistido en `evento_logistica` y se puede recuperar por polling.

### Consumidores

- **`donaciones-service`** (`EventosListener`): consume la cola durable `donaciones.eventos.queue`. Deduplica con la tabla `eventos_logistica_procesados`: una fila por id de evento, con PK. Si el evento ya fue procesado, hace ACK sin reprocesar. Si falla, la transacción hace rollback y el listener propaga la excepción: el contenedor reintenta hasta 3 veces (con backoff) y, si se agota, descarta el mensaje.
- **`front-service`** (`LiveLogisticaListener`): consume una cola no durable y autoDelete (`front.live.logistica.events`) y empuja los cambios por SSE a los mapas abiertos.

### Efecto de cada evento en donaciones

| Evento | Efecto en `donaciones-service` |
|---|---|
| `INICIO_RUTA` | Pasa la donación a `EN_TRASLADO` y dispara la notificación de viaje. |
| `RECEPCION_CONFIRMADA` | Pasa la donación a `ENTREGADO`, dispara el comprobante y el impacto en incentivos. |
| `ENTREGA_CONFIRMADA` | También cierra la donación como `ENTREGADO` (el contrato acepta ambos). |
| `ENTREGA_FALLIDA` | Pasa a `ENTREGA_FALLIDA` y notifica al donante, a la entidad y a los administradores. |
| `REINGRESO_DEPOSITO` | Vuelve la donación a `EN_DEPOSITO`. |

### Polling de respaldo

`GET /api/eventos?desdeId=N&limite=100` devuelve los eventos con id **estrictamente mayor** a `N`, ordenados por id. `limite` se acota entre 1 y 500. Es un mecanismo de consulta y recuperación, no el camino principal: el flujo normal es Rabbit. Los eventos tienen TTL de 30 días.

---

## 8. Máquina de estados

![Estados de ItemEntrega](../diagramas/logistica-estados-entrega.png)

| Desde | Hacia | Condición | Evento |
|---|---|---|---|
| — | `PENDIENTE` | Alta desde donaciones | — |
| `PENDIENTE` | `EN_CAMINO` | Ruta `EN_CURSO` | `ENTREGA_EN_CAMINO` |
| `EN_CAMINO` | `RECIBIDA` | Foto obligatoria | `RECEPCION_CONFIRMADA` |
| `RECIBIDA` | `ENTREGADA` | Foto obligatoria | `ENTREGA_CONFIRMADA` |
| `EN_CAMINO` | `NO_RECIBIDA` | Justificación obligatoria | `ENTREGA_FALLIDA` |
| `NO_RECIBIDA` | `PENDIENTE` | Reingreso manual | `REINGRESO_DEPOSITO` |
| `EN_CAMINO` | `PENDIENTE` | Reingreso al terminar la ruta | `REINGRESO_DEPOSITO` |
| `ENTREGADA` | — | Se elimina de `item_entrega` al terminar la ruta | — |

### Estados de la ruta

![Estados de Ruta](../diagramas/logistica-estados-ruta.png)

| Desde | Hacia | Condición |
|---|---|---|
| — | `PROGRAMADA` | Callback con chofer asignado; sin chofer la ruta no se persiste |
| `PROGRAMADA` | `EN_CURSO` | El chofer inicia la ruta; se publica `INICIO_RUTA` |
| `EN_CURSO` | `FINALIZADA` | El chofer termina; no quedan ítems `RECIBIDA` |

**Ruta:** `PROGRAMADA → EN_CURSO → FINALIZADA`. No hay vuelta atrás. Una ruta `PROGRAMADA` sin chofer no se persiste; una ruta `EN_CURSO` no se puede terminar si queda una recepción pendiente de cierre.

**No confundir:** el estado de la **donación** (`PENDIENTE_INGRESO`, `EN_DEPOSITO`, `PENDIENTE_ASIGNACION`, `ASIGNADO`, `LISTA_PARA_ENTREGAR`, `EN_TRASLADO`, `ENTREGADO`, `ENTREGA_FALLIDA`, `VENCIDO`) lo lleva `donaciones-service`. Logística solo maneja el estado del **ítem de entrega** y de la **ruta**.

---

## 9. Integraciones y contratos

### RabbitMQ

| Dirección | Exchange | Routing key | Cola | Header |
|---|---|---|---|---|
| Entrada | `logistica.integracion.hash` (consistent-hash) | `donaciones.creada` | `logistica.integracion.queue` (o `.0`, `.1`, … si hay shards) | `x-id-donacion` |
| Salida | `logistica.eventos.exchange` (topic) | `logistica.evento` | `donaciones.eventos.queue`, `front.live.logistica.events` | — |
| Muertos | — | — | `logistica.integracion.dlq` | — |

- `spring.rabbitmq.listener.simple.default-requeue-rejected=false`: un rechazo va a la DLQ, no se reencola para siempre.
- `prefetch=1`, `concurrency=1`, `max-concurrency=2`: se prioriza el orden y se acota el trabajo simultáneo.
- El exchange de integración es **consistent-hash**: el binding usa un peso, no la routing key. La routing key `donaciones.creada` viaja en el mensaje, pero el enrutamiento real lo decide el header `x-id-donacion`.
- El modo particionado es opcional (`logistica.shards.asignadas`). Por defecto hay una sola cola compartida: prioriza disponibilidad sobre orden global. El orden se garantiza **por donación**, no entre donaciones distintas.

### REST (los endpoints que importan)

| Método | Ruta | Para qué |
|---|---|---|
| `POST` | `/api/entregas` | Alta manual o reproceso de una entrega. |
| `GET` | `/api/entregas` | Listado paginado de ítems. |
| `GET` | `/api/entregas/{id}` | Detalle de un ítem. |
| `GET` | `/api/entregas/no-recibidas` | Ítems `NO_RECIBIDA` para revisión. |
| `PATCH` | `/api/entregas/{id}/estado` | Cambiar estado (`EN_CAMINO`, `RECIBIDA`, `ENTREGADA`, `NO_RECIBIDA`, `PENDIENTE`). |
| `GET` | `/api/rutas/activas` | Rutas `PROGRAMADA` o `EN_CURSO` para el mapa. |
| `GET` | `/api/rutas/chofer/{id}/activa` | Ruta activa de un chofer. |
| `PATCH` | `/api/rutas/chofer/{id}/iniciar` | Pasar la ruta a `EN_CURSO`. |
| `PATCH` | `/api/rutas/chofer/{id}/terminar` | Cerrar la ruta. |
| `POST` | `/api/PlanificacionRutas/callback` | Callback del proveedor externo. |
| `POST` | `/api/PlanificacionRutas/planificar-manual` | Forzar la planificación. |
| `GET` | `/api/eventos?desdeId=&limite=` | Polling de eventos. |
| `GET/PUT` | `/api/config` | Leer y editar cron, depósito y reintentos. |
| `POST` | `/api/config/reinicio` | Reiniciar el servicio (el cron se rearma al arrancar). |

### gRPC

`grpc-contract/src/main/proto/logistica.proto`:

```proto
service LogisticaService {
  rpc ActualizarEstadoEntrega (ActualizarEstadoEntregaRequest)
      returns (ActualizarEstadoEntregaResponse);
}
```

Lo usa `front-service` para confirmar estados de entrega de forma síncrona. Por defecto el canal es **mTLS** con los certificados de `certs/grpc-dev`; en modo `plain` la seguridad queda a cargo de la red privada. Los errores se mapean a `INVALID_ARGUMENT`, `NOT_FOUND`, `FAILED_PRECONDITION` o `INTERNAL`.

---

## 10. Decisiones que conviene defender

**1. ¿Por qué no hay exactly-once?**
Porque RabbitMQ entrega at-least-once y no se puede garantizar exactly-once de punta a punta sin una transacción distribuida. La solución es idempotencia: `ItemEntrega._id = idDonacion` para el alta, y `eventos_logistica_procesados` para los eventos. Un mensaje repetido no duplica nada.

**2. ¿Por qué se publica después del commit?**
Para no publicar eventos de operaciones que hicieron rollback. Si se publicara antes, donaciones podría marcar `EN_TRASLADO` una donación cuya transacción local falló. El `afterCommit` evita ese evento fantasma.

**3. ¿Qué pasa si Rabbit está caído cuando se quiere publicar?**
La transacción de negocio ya está commiteada. El evento queda guardado en `evento_logistica` y el error se loguea. No se pierde el dato; se puede recuperar por polling o reenviar. No hay reentrega automática: es una limitación conocida y una mejora posible (outbox con reintentos).

**4. ¿Por qué se guarda el evento en Mongo y también se publica?**
Porque cumplen funciones distintas: Mongo es el historial y la fuente de verdad para auditoría/polling; Rabbit es el mecanismo de notificación en tiempo real. Si el broker falla, el historial queda.

**5. ¿Cómo se evita que dos callbacks asignen el mismo chofer?**
Con una reserva atómica: `findAndModify` busca un chofer con `disponible=true`, `activo != false` y lo marca `disponible=false` en una sola operación. Después se revalida que no tenga una ruta activa. Si algo falla, se libera con la versión esperada. No alcanza con un `synchronized` local porque puede haber varias instancias.

**6. ¿Por qué las rutas sin chofer no se guardan?**
Porque una ruta `PROGRAMADA` sin chofer no se puede iniciar ni terminar, y sus ítems quedarían bloqueados para siempre (el scheduler excluye ítems en rutas activas). Se persisten solo las rutas con chofer; las demás quedan en memoria y sus ítems siguen `PENDIENTE` para la próxima planificación.

**7. ¿Por qué hay una copia del ítem dentro de la ruta?**
Para que el seguimiento y el mapa lean la ruta completa en un solo documento, sin hacer N consultas. El riesgo es que la copia quede vieja; por eso `item_entrega` es la fuente autoritativa y `GestorRutas.obtenerRutaActualizada` refresca las paradas antes de operar. Si un ítem ya no está en `item_entrega` (porque se entregó y se borró), se conserva la copia embebida.

**8. ¿Por qué los ítems `ENTREGADA` se borran de `item_entrega`?**
Para que no vuelvan a entrar en una planificación futura. El histórico no se pierde: queda el snapshot en la ruta y el evento `ENTREGA_CONFIRMADA` en `evento_logistica`.

**9. ¿Por qué el cron es a las 2 AM?**
Porque la planificación es diaria y se hace fuera del horario operativo. Es configurable desde `/api/config` (`logistica.rutas.cron`) y también se puede disparar manualmente. El cambio de cron se aplica al reiniciar el servicio.

**10. ¿Qué pasa si el proveedor de rutas devuelve algo inválido?**
Se valida antes de persistir: JSON malformado, camión inexistente, ítem inexistente o capacidad excedida. En esos casos el callback responde 400/422 y no se guarda ninguna ruta. Es preferible no planificar a planificar mal.

**11. ¿Cómo se sigue una ruta en el mapa?**
Al publicar `INICIO_RUTA`, se setea `urlSeguimiento` con la base configurable (`LOGISTICA_SEGUIMIENTO_URL`, por defecto `http://localhost:8080/seguimiento/`) y el id de la ruta. Ese link viaja en el payload y lo usa la notificación de viaje. La vista pública del front es `GET /seguimiento/{token}`: recibe un token AES/GCM que genera el panel de administración a partir del id, resuelve la ruta y arma un GeoJSON con las coordenadas de las paradas. **Ojo:** la URL del evento usa el id crudo y la vista pública usa el token; hoy no son el mismo link. Si se quiere que el enlace de la notificación abra el mapa, hay que generar el token o adaptar la vista.

**12. ¿Qué diferencia hay entre `RECIBIDA` y `ENTREGADA`?**
`RECIBIDA` es la confirmación de la entidad beneficiaria: llegó y recibió, con foto. `ENTREGADA` es el cierre del chofer, también con foto. La ruta no se puede terminar si queda algún `RECIBIDA` sin cerrar.

**13. ¿Qué pasa si se cae el servicio en medio de una asignación?**
Si se cae después de reservar al chofer y antes de persistir la ruta, el chofer puede quedar `disponible=false` sin ruta. Es una ventana chica y una limitación conocida; la mitigación es la revalidación y la liberación en el `catch`, pero un crash abrupto no ejecuta ese código. En un sistema real se resolvería con un proceso de reconciliación o una transacción en Mongo que abarque la reserva y la persistencia.

**14. ¿Por qué no se usa `synchronized`?**
Porque el servicio puede correr en varias instancias. Un lock en memoria solo protege un proceso. La exclusión tiene que estar en la base: `findAndModify` atómico y `@Version`.

**15. ¿Qué pasa con los mensajes que van a la DLQ?**
Quedan en `logistica.integracion.dlq` para inspección. No se reintentan automáticamente. El camino de recuperación es revisar el error, corregir la causa y reenviar el mensaje (o volver a publicar la donación).

---

## 11. Cómo demostrarlo

```bash
# Arrancar el servicio (desde la raíz; usa el .env, no lo modifiques)
mvn spring-boot:run -pl logisticas-service

# Swagger
# http://localhost:8086/api-docs

# Forzar una planificación
curl -X POST http://localhost:8086/api/PlanificacionRutas/planificar-manual

# Ver rutas activas
curl http://localhost:8086/api/rutas/activas

# Ver eventos nuevos
curl "http://localhost:8086/api/eventos?desdeId=0&limite=50"
```

La colección Postman está en `postman/servicio logistica.postman_collection.json`. Para una demo completa hace falta el resto del stack (RabbitMQ, MongoDB, MySQL, los otros servicios) según el `docker-compose.yml`.

---

## 12. Archivos de esta guía

| Archivo | Contenido |
|---|---|
| `logistica.md` | Esta guía. |
| `logistica-arquitectura.mmd` / `.png` | Contexto e integraciones. |
| `logistica-secuencia-recibir-donacion.mmd` / `.png` | Alta desde Rabbit. |
| `logistica-secuencia-planificar-rutas.mmd` / `.png` | Cron, proveedor y callback. |
| `logistica-secuencia-ciclo-entrega.mmd` / `.png` | Inicio, estados y cierre de ruta. |
| `logistica-secuencia-eventos.mmd` / `.png` | Publicación afterCommit y consumidores. |
| `logistica-estados-entrega.mmd` / `.png` | Máquina de estados del `ItemEntrega`. |
| `logistica-estados-ruta.mmd` / `.png` | Máquina de estados de la `Ruta`. |

Los `.mmd` se pueden importar en Lucidchart con **Diagram as code** o pegar en [mermaid.live](https://mermaid.live). Los PNG se generaron con Mermaid 11 y Playwright.

### Fuentes en el código

- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/messaging/DonacionListener.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/services/EntregaService.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/models/gestores/GestorEntregas.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/models/gestores/GestorRutas.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/messaging/PublicadorEventosLogistica.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/models/gestores/GestorAsignacionChoferes.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/services/PlanificadorRutasService.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/scheduler/PlanificadorDeRutasScheduler.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/models/entities/PlanificadorDeRutas/PlanificadorDeRutas.java`
- `logisticas-service/src/main/java/ar/edu/utn/frba/ddsi/logisticas/config/RabbitMQConfig.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/messaging/ProductorLogistica.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/messaging/EventosListener.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/messaging/LiveLogisticaListener.java`
- `grpc-contract/src/main/proto/logistica.proto`

---

## Parte 2 — Servicio de Donaciones

# Servicio de Donaciones — guía para el coloquio

`donaciones-service` es el microservicio que gestiona el ciclo de vida completo de las donaciones: desde el formulario hasta la asignación, la logística y el cierre. Se comunica con incentivos-service, front-service y logisticas-service.

- **Puerto HTTP:** `8084`
- **Puerto gRPC:** `9091` con mTLS
- **Base de datos:** MySQL (`donaciones_db`)

---

## 1. Qué hace y qué no hace

**Hace:**

- Recibir formularios de donación y segmentarlos por subcategoría, unidad de medida y fecha de vencimiento.
- Ejecutar matchmaking para emparejar donaciones con entidades beneficiarias usando algoritmos de compatibilidad semántica y sub-atendidos.
- Gestionar el estado de la donación a través de su máquina de estados (`PENDIENTE_INGRESO → EN_DEPOSITO → PENDIENTE_ASIGNACION → ASIGNADO → LISTA_PARA_ENTREGAR → EN_TRASLADO → ENTREGADO/ENTREGA_FALLIDA/VENCIDO`).
- Distinguir el origen del alta: una donación creada por un donante desde la web nace en `PENDIENTE_INGRESO` y pasa a `EN_DEPOSITO` cuando un admin confirma el ingreso; solo el alta administrativa nace directamente en `EN_DEPOSITO`.
- Publicar eventos de asignación al exchange `logistica.integracion.hash` (consistent-hash) `afterCommit`, para que logística pueda planificar rutas.
- Gestionar la outbox de notificaciones hacia incentivos-service con lease de 60 s, backoff de 30 s a 1 h y máximo 20 por ciclo.
- Consumir eventos de logística y aplicarlos a la donación (INICIO_RUTA → EN_TRASLADO, RECEPCION_CONFIRMADA → ENTREGADO, etc.), con deduplicación por id de evento en `eventos_logistica_procesados`.
- Ofrecer endpoints REST y gRPC para consulta y manipulación de donaciones, entidades, formularios y matchmaking.

**No hace:**

- No decide el estado logístico de las entregas: eso lo controla `logisticas-service` mediante sus propios eventos.
- No se comunica directamente con `n8n` ni con `notificaciones-service` para el envío de mails: las notificaciones a incentivos fluyen por la outbox y el job `procesarPendientes`.
- No garantiza exactly-once: la integración es at-least-once con deduplicación idempotente (PK `idDonacion` en `ImpactoDonacion`, y tabla `eventos_logistica_procesados` para eventos de logística).
- No modifica los bienes de una donación a menos que esté en `EN_DEPOSITO` (tampoco en `PENDIENTE_INGRESO`).
- No consulta a `logisticas-service` para armar la entrega: el mensaje trae todo lo necesario (ids, bienes, dirección de la entidad).

---

## 2. Las piezas de la arquitectura

| Pieza | Rol |
|---|---|
| `GestorFormulario` | Ejecuta la segmentación a partir de un formulario ya guardado; crea las donaciones con el estado inicial recibido (`PENDIENTE_INGRESO` por defecto, `EN_DEPOSITO` si el alta es administrativa). |
| `GestorMatchmaking` | Coordina la ejecución de los algoritmos (`CompatibilidadSemantica`, `SubAtendidos`) y la consolidación de intersecciones. |
| `AsignadorDonaciones` | Ejecuta el matchmaking por donación, valida intersecciones, calcula scores y registra el resultado antes de cambiar el estado. |
| `GestorAsignaciones` | Cambia el estado de la donación (`PENDIENTE_ASIGNACION`, `ASIGNADO`, `LISTA_PARA_ENTREGAR`) y gestiona la auditoría. |
| `ProductorLogistica` | Publica `EntregaDTO` al exchange `logistica.integracion.hash` después del commit de la transacción de asignación. |
| `DonacionService` | Orquesta el flujo completo: formulario → estado inicial según `origen` → segmentación → matchmaking → asignación → publicación a logística. |
| `SegmentadorDonaciones` | Agrupa bienes por clave de segmentación (subcategoría + unidad + vencimiento + estado) y crea donaciones con el estado inicial indicado. |
| `GestorEventosLogistica` | Procesa los eventos de logística entrados por RabbitMQ, con deduplicación y cambios de estado asociados. |
| `EventosLogisticaService` | Orquesta el evento: pide al gestor el cambio de estado y, si quedó `ENTREGADO`, encola el impacto en incentivos en la misma transacción. |
| `RepositorioDeDonaciones / RepositorioDeResultadosMatchmaking` | Persistencia de donaciones y resultados de matchmaking (idempotencia). |

### Por qué PostgreSQL/MySQL

Las transacciones locales con `REQUIRES_NEW` y la idempotencia por PK garantizan que los mensajes repetidos no dupliquen datos. El uso de `afterCommit` evita publicar eventos de operaciones que hicieron rollback.

---

## 3. Modelo de datos (elementos clave)

| Entidad / Tabla | Campos importantes | Notas |
|---|---|---|
| `donacion` | `id`, `donante`, `entidad`, `necesidad`, `subcategoria`, `estado`, `fecha_entrega` | La PK es `id`. El estado controla el ciclo de vida. `fecha_entrega` se escribe una sola vez al pasar a `ENTREGADO`. |
| `resultado_matchmaking` | `id PK`, `hubo_coincidencia_total`, `donacion_id FK` | Se guarda **antes** de cambiar el estado a `PENDIENTE_ASIGNACION`. Si el guardado falla, no queda una donación pendiente sin resultado. |
| `resultado_matchmaking_propuestas` | PK compuesta `(resultado_id, orden)` | `algoritmo` es texto, no FK. Ordena las propuestas por posición. |
| `eventos_logistica_procesados` | PK sobre `id` de evento | Deduplicación de eventos de logística: si el evento ya fue procesado, se descarta. |
| `impacto_donacion` | `idDonacion PK`, `idUsuario`, `completMision`, `categoria`, `subCategoria`, `estado` | Idempotente por `idDonacion`. Si la donación ya fue procesada, devuelve el resultado guardado. |
| `necesidad` | `id`, `entidad_beneficiaria_id`, `activa`, `descripcion`, `cantidad_objetivo`, `unidad_de_medida`, `subcategoria_id` | Se agrupa por entidad. `NecesidadRecurrente` tiene `plazo_en_dias`. |
| `bien` | `id`, `descripcion`, `peso`, `unidad_utilizada`, `subcategoria_id`, `formulario_id`, `donacion_id` | Cada donación puede tener varios bienes. La unidad de medida impacta la clave de segmentación. |
| `donacion_historial_estados` | `donacion_id + registro` (PK compuesta) | Registro auditado de cada cambio de estado. |

**Índices y optimización:**

- `donacion.estado`: para filtrar donaciones por estado (scheduler, matchmaking).
- `donacion.necesidad_id + donacion.entidad_id`: para consultas de entidad y necesidad.
- `impacto_donacion.idDonacion`: idempotencia del impacto a incentivos.
- `eventos_logistica_procesados.id`: deduplicación de eventos.

---

## 4. Flujos principales

### Flujo 1 — Alta de donación desde formulario

1. El front envía el formulario por `/api/donaciones/formulario` (POST). El alta administrativa manda `origen: "ADMIN"`; el alta web del donante manda `origen: "DONANTE"`. El campo es opcional y cualquier valor distinto de `ADMIN` (incluido ausente) se toma como alta de donante.
2. `DonacionService.procesarFormulario` valida el donante, resuelve los bienes, deriva el estado inicial y llama a `GestorFormulario.procesarFormulario(formulario, estadoInicial)`.
   - `origen = "ADMIN"` → `EN_DEPOSITO`.
   - ausente / `DONANTE` / desconocido → `PENDIENTE_INGRESO` (default seguro).
3. `GestorFormulario` crea un `DonacionFacade` con un `SegmentadorDonaciones` y ejecuta `segmentar`, que agrupa los bienes por clave (subcategoría + unidad + vencimiento + estado).
4. Por cada grupo, se crea una `Donacion` con el `estadoInicial` recibido y el `SubcategoriaBien` correspondiente. Si es web, nace en `PENDIENTE_INGRESO`; si es administrativa, en `EN_DEPOSITO`.
5. Se guarda el formulario, se asocia al donante y se devuelven las donaciones segmentadas.
6. Una donación `PENDIENTE_INGRESO` no entra al matchmaking ni a logística. El admin la confirma con la acción **“Confirmar ingreso”** de `/admin/donaciones` (o cambiando el estado a `EN_DEPOSITO`), y recién ahí pasa a `EN_DEPOSITO` y queda habilitada para el asignador. La fecha de entrega se completa recién al pasar a `ENTREGADO` (punto 62 de PENDIENTES.md).

### Flujo 2 — Matchmaking por lote

1. Job cada 2 días (cron `0 0 */2 * * ?`) o llamada a `POST /api/donaciones/matchmaking/ejecutar`.
2. `DonacionService.ejecutarMatchmakingADemanda` busca IDs de donaciones en `EN_DEPOSITO`. Las que están en `PENDIENTE_INGRESO` quedan afuera hasta que un admin confirme su ingreso.
3. Por cada donación candidata, se ejecuta en una transacción `REQUIRES_NEW`:
   - Se obtienen entidades activas y conteos de entregas por entidad/necesidad.
   - Se excluye la entidad propia del donante y se crea un `AsignadorDonaciones` con los algoritmos configurados.
   - Se ejecutan los algoritmos (`CompatibilidadSemantica` y `SubAtendidos` por defecto) y se calcula la intersección.
   - **Si hay intersección**: se usa la intersección como resultado final.
   - **Si no hay intersección pero hay propuestas**: se ordenan todas las propuestas por posición y se usa la lista completa como resultado final.
   - **Si el resultado final no está vacío**: se guarda `ResultadoMatchmaking` **primero** y recién después se cambia el estado a `PENDIENTE_ASIGNACION`.
   - **Si el resultado final está vacío** (ninguna entidad tiene una necesidad compatible): no se guarda resultado y la donación permanece en `EN_DEPOSITO`.
   - El matchmaking **no publica a logística**: la publicación ocurre recién al asignar una propuesta (Flujo 3).
4. Si falla una donación, se loguea y se continúa con la siguiente (el lote no se revierte).

### Flujo 3 — Asignación de propuesta y publicación a logística

1. Operador POST `POST /api/donaciones/asignar` con `donacionId` y `posicionPropuesta` (1-based).
2. `DonacionService.asignarPropuesta` obtiene la propuesta del `ResultadoMatchmaking`, valida la posición.
3. `GestorAsignaciones.asignarPropuesta` cambia la entidad, registra la donación en la necesidad y pasa por `ASIGNADO` → `LISTA_PARA_ENTREGAR`.
4. Se elimina el resultado de matchmaking para esa donación.
5. **Publicación a logística `afterCommit`**: se arma un `EntregaDTO` (ids de donación, bienes por unidad, dirección entidad) y se publica en el exchange `logistica.integracion.hash` con header `x-id-donacion` (menor UUID como partición).
6. Si falla la publicación, se loguea el error, pero la asignación ya está commiteada (at-least-once).

### Flujo 4 — Procesamiento de eventos de logística

1. `EventosListener` recibe mensajes del exchange `logistica.eventos.exchange` (topic).
2. Consume la cola durable `donaciones.eventos.queue` (binding `logistica.evento`) con deduplicación por id de evento.
3. `EventosLogisticaService.procesarEvento` orquesta el evento y delega el cambio de estado en `GestorEventosLogistica.procesarEvento`:
   - `INICIO_RUTA`: la donación pasa a `EN_TRASLADO` y se envía notificación de viaje.
   - `RECEPCION_CONFIRMADA`: la donación pasa a `ENTREGADO`; el servicio encola el impacto a incentivos y se cierra la necesidad si corresponde.
   - `ENTREGA_FALLIDA`: la donación pasa a `ENTREGA_FALLIDA` y se notifica a donante/entidad/admin.
   - `REINGRESO_DEPOSITO`: la donación vuelve a `EN_DEPOSITO`.
4. La deduplicación evita reprocesar el mismo evento; si falla, la transacción hace rollback y Rabbit reintenta.

---

## 5. Máquina de estados de la donación

| Desde | Hacia | Condición | Restricción |
|---|---|---|---|
| — | `PENDIENTE_INGRESO` | Alta web del donante (`origen` ausente/`DONANTE`) | La donación nace acá; no se asigna ni puede editar bienes todavía. |
| `PENDIENTE_INGRESO` | `EN_DEPOSITO` | Admin confirma el ingreso (botón “Confirmar ingreso” o cambio manual a `EN_DEPOSITO`) | Queda en `historialEstados`; habilita matchmaking y edición de bienes. |
| — | `EN_DEPOSITO` | Alta administrativa (`origen = ADMIN`) | La donación nace directamente en depósito. |
| `EN_DEPOSITO` | `PENDIENTE_ASIGNACION` | Matchmaking con propuestas | Se requiere resultado de matchmaking. |
| `PENDIENTE_ASIGNACION` | `ASIGNADO` | Admin elige propuesta | Se dispara `DONACION_ASIGNADA`. |
| `ASIGNADO` | `LISTA_PARA_ENTREGAR` | Misma transacción de asignación | Preparación para logística. |
| `LISTA_PARA_ENTREGAR` | `EN_TRASLADO` | Evento `INICIO_RUTA` desde logística | Controlado por logística, no por admin. |
| `EN_TRASLADO` | `ENTREGADO` | Evento `RECEPCION_CONFIRMADA` | Fecha de entrega se escribe una sola vez. |
| `EN_TRASLADO` | `ENTREGA_FALLIDA` | Evento `ENTREGA_FALLIDA` | Con justificación. |
| `ENTREGA_FALLIDA` | `EN_DEPOSITO` | Evento `REINGRESO_DEPOSITO` | Reingreso manual. |
| Cualquier estado | `VENCIDO` | PATCH `/vencer` (admin) | Admin puede forzar el vencimiento. |

**Restricciones clave:**

- `EN_TRASLADO`, `ENTREGADO` y `ENTREGA_FALLIDA` **no se pueden cambiar manualmente** desde el admin (validado en `validarCambioManualDeEstado`).
- `PENDIENTE_INGRESO` no participa del matchmaking ni puede pasar a logística hasta ser confirmada como `EN_DEPOSITO`; sus bienes no son editables.
- `ENTREGADO` setea `fechaEntrega` la primera vez y puede cerrar la necesidad si se alcanzó el objetivo.
- `VENCIDO` puede aplicarse sobre cualquier estado menos `ENTREGADO` y `VENCIDO`.

---

## 6. Integraciones y contratos

### RabbitMQ

| Dirección | Exchange | Routing key | Cola | Header |
|---|---|---|---|---|
| Salida (entrega) | `logistica.integracion.hash` (consistent-hash) | `donaciones.creada` | `logistica.integracion.queue` (la declara logística) | `x-id-donacion` (menor UUID) |
| Entrada (eventos) | `logistica.eventos.exchange` (topic) | `logistica.evento` | `donaciones.eventos.queue` (durable) | — |

- `spring.rabbitmq.listener.simple.default-requeue-rejected=false`: un rechazo no se reencola. La cola de eventos de donaciones no declara DLX propia; el mensaje rechazado se descarta.
- `prefetch=10`, `concurrency=1`, `max-concurrency=3`.
- El exchange de integración es **consistent-hash**: el binding usa un peso, no la routing key. La misma donación cae siempre en la misma instancia de logística, pero no hay un orden global entre donaciones distintas.

### REST (endpoints clave)

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/donaciones/formulario` | Alta de donación desde formulario. Acepta `origen` opcional: `ADMIN` → `EN_DEPOSITO`; ausente o cualquier otro valor → `PENDIENTE_INGRESO`. |
| `GET` | `/api/donaciones` | Listado paginado (para admin). |
| `GET` | `/api/donaciones/{id}` | Detalle de una donación. |
| `GET` | `/api/donaciones/pendientes` | Resultados de matchmaking pendientes de asignación. |
| `POST` | `/api/donaciones/matchmaking/ejecutar` | Ejecutar matchmaking a demanda. |
| `POST` | `/api/donaciones/asignar` | Asignar una propuesta a una donación. |
| `PATCH` | `/api/donaciones/{id}/estado` | Cambiar estado manual (rechaza estados logísticos). |
| `PATCH` | `/api/donaciones/{id}/vencer` | Marcar como vencido (admin). |
| `GET` | `/api/donaciones/donante/{id}` | Donaciones de un donante. |
| `GET` | `/api/admins` | Endpoints de admin. |

### gRPC

`grpc-contract/src/main/proto/donaciones.proto` y `logistica.proto`:
- `DonacionesService` expone métodos para consulta y manipulación de donaciones.
- `LogisticaService` es usado por `front-service` para confirmar estados de entrega de forma síncrona.
- Canal mTLS por defecto con certificados de `certs/grpc-dev`.

### Notificaciones a incentivos

- `GestorIncentivos.encolarImpacto` guarda en `notificacion_incentivos_pendiente` con tipo `IMPACTO_DONACION`.
- Job `procesarPendientes` (cada 30 s por defecto) reclama con lease 60 s, reintenta con backoff 30 s a 1 h, máximo 20 por ciclo.
- Tipos: `IMPACTO_DONACION`, `ACTUALIZACION_PERFIL`, `ELIMINAR_PERFIL`.
- Idempotente por `idDonacion`: si la donación ya fue procesada, devuelve el resultado guardado y no reprocesa.

---

## 7. Decisiones que conviene defender

**1. ¿Por qué no hay exactly-once?**
RabbitMQ entrega at-least-once y no se puede garantizar exactly-once de punta a punta sin una transacción distribuida. La solución es idempotencia: `ImpactoDonacion.idDonacion` como PK, y `eventos_logistica_procesados` para eventos. Un mensaje repetido no duplica nada.

**2. ¿Por qué se publica después del commit?**
Para no publicar eventos de operaciones que hicieron rollback. Si se publicara antes, donaciones podría marcar `EN_TRASLADO` una donación cuya transacción local falló. El `afterCommit` evita ese evento fantasma.

**3. ¿Qué pasa si Rabbit está caído cuando se quiere publicar?**
La transacción de negocio ya está commiteada, así que la donación no se pierde. Pero la publicación de la entrega a logística no tiene outbox: si el `convertAndSend` falla, el error se loguea y el mensaje **no se recupera automáticamente**. Es el precio de no acoplar la asignación al broker; la mejora pendiente es una outbox con reintentos. La outbox que sí existe es la de incentivos (`notificacion_incentivos_pendiente`): esa sí reintenta con lease y backoff hasta confirmar o quedar pendiente. La tabla `eventos_logistica_procesados` es del camino de **entrada** (deduplicación de eventos consumidos), no de la publicación.

**4. ¿Por qué se guarda el resultado de matchmaking antes de cambiar el estado?**
Si se cambia el estado primero y luego falla el guardado del resultado, la donación queda en `PENDIENTE_ASIGNACION` sin un `ResultadoMatchmaking` asociado. El scheduler `buscarIdsSinAsignar()` sólo trae `EN_DEPOSITO`, por lo que esa donación quedaría bloqueada para siempre. El orden actual (guardar resultado → cambiar estado) evita esto.

**5. ¿Por qué la fecha de entrega se escribe una sola vez en `actualizarEstado`?**
Punto 62 de PENDIENTES.md: antes se usaba la fecha del formulario, lo que falseaba `SubAtendidos` (contaba donaciones en depósito como entregadas) y anulaba la fecha de entrega real. Centralizar la escritura en `GestorEventosLogistica.manejarEntregaConfirmada` garantiza que `fechaEntrega` refleje la fecha real de recepción.

**6. ¿Por qué se excluye la entidad propia del donante antes de rankear?**
Para evitar que un donante proponga su propia entidad beneficiaria en el matchmaking, lo cual sería lógico pero antinatural para el modelo de donaciones (un donante dona, no se auto-asigna).

**7. ¿Por qué el matchmaking corre cada 2 días?**
Es configurable desde `ConfiguracionService` (`matchmaking_cron`, default `0 0 */2 * * ?`). Se hace fuera del horario operativo y permite corregir donaciones que quedaron sin asignar. También se puede disparar a demanda con `POST /api/donaciones/matchmaking/ejecutar`.

**8. ¿Por qué no se modifican los bienes de una donación que no está en `EN_DEPOSITO`?**
Los bienes que la lista deja afuera no se borran (la fila es compartida con `Formulario.donaciones`). Modificar bienes de una donación ya asignada/entregada dejaría los conteos de `Necesidad.cantidadRecibida()` sin correspondencia con lo realmente entregado. Por eso el PUT sólo se permite mientras la donación sigue en depósito; una donación `PENDIENTE_INGRESO` tampoco los permite hasta confirmar el ingreso.

**9. ¿Por qué el `ResultadoMatchmaking` tiene PK propia y no Composite?**
Porque Hibernate 6.4 con `CamelCaseToUnderscoresNamingStrategy` crea la PK como `id` auto-generada, y la tabla de proposiciones `resultado_matchmaking_propuestas` tiene PK compuesta `(resultado_id, orden)`. Cambiar esto requeriría migración DDL y readecuación de repositorios.

**10. ¿Qué pasa si el scheduler de matchmaking se ejecuta mientras otro proceso está en medio de una asignación?**
Cada donación se procesa en su propia transacción `REQUIRES_NEW`. Si una falla, se loguea y el lote continúa con la siguiente. El scheduler excluye donaciones en `EN_DEPOSITO` (`buscarIdsSinAsignar`), por lo que una donación que ya está en `PENDIENTE_ASIGNACION` no será tomada nuevamente hasta que retorne a `EN_DEPOSITO` (por evento `REINGRESO_DEPOSITO` o vencimiento).

**11. ¿Por qué una donación web nace en `PENDIENTE_INGRESO` y no en `EN_DEPOSITO`?**
Porque el donante carga el formulario online antes de llevar físicamente los bienes al depósito; marcarla `EN_DEPOSITO` hacía que el matchmaking la asignara como si ya estuviera disponible. El front fuerza `origen = "DONANTE"` en el alta web y `origen = "ADMIN"` en el alta administrativa; en el backend el default es `PENDIENTE_INGRESO` y solo `ADMIN` explícito crea la donación en `EN_DEPOSITO`. El admin confirma la llegada con el botón “Confirmar ingreso” y recién ahí entra al matchmaking. La `PENDIENTE_INGRESO` no se ve afectada por logística ni incentivos porque esos flujos se disparan recién con la asignación/entrega.

---

## 8. Cómo demostrarlo

```bash
# Arrancar el servicio
mvn spring-boot:run -pl donaciones-service

# Swagger
# http://localhost:8084/api-docs

# Ver donaciones pendientes de matchmaking
curl http://localhost:8084/api/donaciones/pendientes

# Ejecutar matchmaking a demanda
curl -X POST http://localhost:8084/api/donaciones/matchmaking/ejecutar

# Asignar una propuesta (necesita id de donación y posición 1-based)
curl -X POST http://localhost:8084/api/donaciones/asignar \
  -H "Content-Type: application/json" \
  -d '{"donacionId":"UUID","posicionPropuesta":1}'

# Publicar a logística (se hace auto después de la asignación)
# Ver eventos publicados en RabbitMQ management

# Flujo completo:
# 1. POST /api/donaciones/formulario con origen=ADMIN → donación en EN_DEPOSITO
#    (sin origen o con origen distinto de ADMIN nace en PENDIENTE_INGRESO; un admin la confirma a EN_DEPOSITO)
# 2. POST /api/donaciones/matchmaking/ejecutar → PENDIENTE_ASIGNACION (si hubo propuestas)
# 3. POST /api/donaciones/asignar → ASIGNADO → LISTA_PARA_ENTREGAR
# 4. Evento INICIO_RUTA desde logística → EN_TRASLADO
# 5. Evento RECEPCION_CONFIRMADA → ENTREGADO
```

Los diagramas Mermaid se encuentran en `docs/diagramas/`:
- `donaciones-arquitectura.mmd` / `.png` — Contexto, integraciones y jobs.
- `donaciones-estados.mmd` / `.png` — Máquina de estados de la donación.
- `donaciones-secuencia-outbox.mmd` / `.png` — Outbox de notificaciones a incentivos.
- `secuencia-registrar-donacion.mmd` / `.png` — Alta desde formulario.
- `secuencia-matchmaking.mmd` / `.png` — Matchmaking por lote.
- `secuencia-asignar-donacion.mmd` / `.png` — Asignación y publicación a logística.
- `secuencia-cambiar-estado.mmd` / `.png` — Cambio de estado manual.

Fuentes en el código:
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/services/DonacionService.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/gestores/GestorFormulario.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/gestores/GestorMatchmaking.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/gestores/GestorAsignaciones.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/entities/AsignadorDonaciones/AsignadorDonaciones.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/entities/AsignadorDonaciones/ResultadoMatchmaking.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/entities/Bienes/Bien.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/entities/Donaciones/Donacion.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/models/entities/Donaciones/Estado.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/config/RabbitMQConfig.java`
- `donaciones-service/src/main/java/ar/edu/utn/frba/ddsi/donaciones/messaging/ProductorLogistica.java`

---

## Parte 3 — Servicio de Incentivos

# Servicio de Incentivos — guía para el coloquio

`incentivos-service` gestiona los perfiles de los donantes, las misiones, las categorías, el ranking mensual y las notificaciones. Trabaja en conjunto con `donaciones-service` (impacto de donaciones) y `notificaciones-service`/`n8n` (envío de mails y insignias).

- **Puerto HTTP:** `8082`
- **Base de datos:** MySQL (`incentivos_db`)

---

## 1. Qué hace y qué no hace

**Hace:**

- Crear y mantener perfiles de donante (`Perfil`) con PK `idUsuario`, categoría, insignias y progreso de misiones.
- Aplicar el impacto de una donación al perfil de forma idempotente (por `idDonacion`).
- Progresar al donante a la siguiente misión o categoría cuando completa la actual.
- Generar el ranking mensual como snapshot (inmutable por período), paginado en bloques de 500 filas.
- Calcular la constancia diaria (recalcula a medianoche) y la racha de los perfiles.
- Gestionar la baja lógica de perfil (anonimiza datos, pero preserva `ImpactoDonacion` y snapshots de ranking).
- Encolar publicaciones a n8n para insignias y notificaciones a incentivos-client.
- Proporcionar endpoints públicos y privados para consulta de perfiles, misiones, categorías y ranking.

**No hace:**

- No decide el impacto de una donación si el donante no tiene perfil activo.
- No envía mails directamente: el envío lo hace `n8n` a través de la publicación de eventos; si n8n cae, las notificaciones quedan `PENDIENTE` en la base de datos.
- No garantiza exactly-once en el envío a n8n: la outbox usa lease y backoff. Si n8n confirma, la fila se borra; si falla, se reintenta hasta `MAX_INTENTOS=10` y después se marca `descartada=true` guardando `ultimoError`.
- No permite períodos futuros para el ranking: el scheduler rechaza fechas posteriores al mes en curso.
- No crea perfiles duplicados: chequea existencia por `idUsuario` antes de dar de alta.

---

## 2. Las piezas de la arquitectura

| Pieza | Rol |
|---|---|
| `PerfilService` | Alta de perfil, aplicación de impacto idempotente, progresión de misiones, Baja lógica. |
| `RankingService` | Generación y consulta del ranking mensual como snapshot; validación de período. |
| `Perfil` (entidad) | PK `idUsuario`, `@Version`, categoría, insignias, `ProgresoMision`. Lógica de cambio de misión/categoría. |
| `Mision` (entidad) | Nombre, descripción, insignia objetivo, regla de progreso (`COINCIDENCIAS`, `SUPERA_CANTIDAD`, `VALORES_DISTINTOS`). |
| `Categoria` (entidad) | Nombre, nivel, misiones asociadas. Secuencia: `Colaborador → Sostenedor → Transformador`. |
| `InicializadorCategorias` | Siembra categorías y misiones la primera vez que arranca el servicio. |
| `NotificacionClient` | Notifica misiones completadas con `@TransactionalEventListener(AFTER_COMMIT)`. |
| `N8nClient` | Encola insignias con `@EventListener(MisionCompletada)`; callback con URL de imagen. |
| `PublicacionesN8nService` | Gestiona la outbox de publicaciones a n8n: lease 300 s, callback 7200 s, reintentos con backoff. |
| `MetricasIncentivos` | Contadores de misiones completadas, asignadas, categorías alcanzadas. |

### Flujo de impacto idempotente

Cuando `donaciones-service` notifica una entrega confirmada, `PerfilService.actualizarPerfilImpacto`:
1. Intenta 3 veces ante `OptimisticLockingFailureException` (backoff 20-100 ms).
2. Si la donación ya fue procesada (`repositorioDonaciones.findById(idDonacion)` devuelve fila), devuelve el resultado guardado y no vuelve a aplicar.
3. Si es nueva, calcula el progreso de la misión actual, otorga insignia si se completó y pasa a la siguiente misión o categoría.
4. Guarda el perfil y la fila `ImpactoDonacion`; el `flush` ordena para detectar antes fallos de concurrencia.

---

## 3. Modelo de datos (elementos clave)

| Entidad / Tabla | Campos importantes | Notas |
|---|---|---|
| `perfil` | `id_usuario PK`, `version`, `categoria_id FK`, `activo`, `nombre_usuario` | `@Version` para concurrencia optimista. La baja es lógica (`activo = false`) y limpia nombre, categoría, misión e insignias. |
| `categoria` | `id_categoria PK`, `nombre`, `posicion_secuencia`, `id_admin`, `version` | Colaborador=1, Sostenedor=2, Transformador=3. La posición ordena la secuencia; no se guarda un "nivel" aparte. |
| `mision` | `id_mision PK`, `nombre_mision`, `descripcion`, `insignia_objetivo_id FK`, `regla_id FK` | Reglas: `COINCIDENCIAS`, `SUPERA_CANTIDAD`, `VALORES_DISTINTOS`. |
| `progreso_mision` | `id PK`, `mision_id FK`, `progreso` | Un perfil tiene a lo sumo un progreso actual (`@OneToOne` con `orphanRemoval`). |
| `valor_observado` | `progreso_mision_id FK`, `valor` | Set de valores ya vistos para las reglas de valores distintos; PK/unique por `(progreso_mision_id, valor)`. |
| `insignia_obtenida` | `id PK`, `id_usuario FK`, `id_insignia FK`, `fecha_obtencion` | Historial de insignias ganadas (sin duplicar). |
| `impacto_donacion` | `id_donacion PK`, `id_usuario`, `id_mision`, `entidad_beneficiaria`, `cantidad_bienes`, `categoria`, `sub_categoria`, `estado`, `fecha_entrega`, `hizo_progresar_mision`, `complet_mision` | Idempotente por `id_donacion`. Si ya existe, devuelve `complet_mision` sin reprocesar. |
| `ranking_mensual` | `id_ranking PK`, `periodo` (unique) | Cabecera del snapshot inmutable por período; generado el día 1 a las 00:05. |
| `ranking` | `id PK`, `ranking_mensual_id FK`, `id_usuario`, `nombre_usuario`, `puesto`, `misiones_cumplidas` | Una fila por donante y período; el nombre se desnormaliza para leer el podio sin cargar el perfil. |
| `notificacion_pendiente` | `id PK`, `id_solicitud`, `medio_de_contacto`, `direccion_de_contacto`, `asunto_mensaje`, `cuerpo_mensaje`, `fecha_creacion`, `proximo_intento`, `lease_hasta`, `intentos`, `ultimo_error`, `descartada` | Outbox de notificaciones a Rabbit (mail vía n8n). |
| `publicacion_pendiente_n8n` | `id PK`, `prompt`, `mensaje`, `red_social`, `nombre_usuario`, `id_usuario`, `id_insignia`, `fecha_creacion`, `proximo_intento`, `lease_hasta`, `intentos`, `ultimo_error`, `descartada` | Outbox para n8n (insignias). El callback de la imagen se registra en `POST /api/publicaciones/{id}/resultado`. |

**Operaciones de progreso de misión:**

- `CantidadCoincidencias`: cuenta coincidencias de una regla (ej. donaciones `ENTREGADA`).
- `SuperaCantidad`: umbral exclusivo (`supera 6` → 7 o más bienes).
- `ValoresDistintos`: cuenta valores distintos (ej. 5 categorías distintas).

**Secuencia de categorías y misiones (seed):**

| Categoría | Nivel | Misiones |
|---|---|---|
| `Colaborador` | 1 | `Primera donación` |
| `Sostenedor` | 2 | `Racha`, `Hábil Donador` |
| `Transformador` | 3 | `Racha`, `Completitud`, `Hábil Donador`, `Donaciones Exitosas` |

Algunas misiones se comparten entre categorías; el progreso se reinicia al cambiar de categoría.

---

## 4. Flujos principales

### Flujo 1 — Alta de perfil e impacto de donación

1. `donaciones-service` encola el impacto en su outbox y llama por HTTP `PATCH /api/perfiles/donacion/{idUsuario}` con los datos de la donación (`IncentivosDonacionDTO`, estado `ENTREGADA`).
2. `PerfilController.progresarPerfil` delega en `PerfilService.actualizarPerfilImpacto`.
3. Se verifica idempotencia: `repositorioDonaciones.findById(idDonacion)` → si fila existe, devuelve `completMision` guardado y termina.
4. Si es nueva, se carga el perfil activo y la misión actual.
5. `perfil.progresarMision(donacion, historial)` aplica la regla de la misión actual:
   - Ej. `COINCIDENCIAS`: cuenta cuántas donaciones `ENTREGADA` tiene el donante en la misión actual.
   - Si se completó la misión, se otorga la insignia (Set, sin duplicar) y se llama a `MisionCompletada` event.
6. Si la misión actual se completó y hay siguiente misión: `perfil.cambiarMision(siguienteMision, completada)`.
7. Si no hay siguiente misión en la categoría actual: se intenta `Categoria.siguienteCategoria`; si existe, cambiar de categoría y misión; si no, `perfil.finalizarSecuencia()`.
8. Se guarda el perfil y la fila `ImpactoDonacion`; el `flush` ordena para detectar fallos de concurrencia antes de insertar.
9. Si la misión se completó, se dispara `MisionCompletada` event.

### Flujo 2 — Generación del ranking mensual

1. Scheduler **mensual** el día 1 a las 00:05 (`0 5 0 1 * ?`) o llamado manual `POST /api/rankings`.
2. El job llama a `RankingService.crearRankingMensualActual`, que genera el **mes anterior** (`YearMonth.now().minusMonths(1)`); si ya existe, lo devuelve sin recalcular.
3. El endpoint manual `POST /api/rankings` recibe un `periodo` explícito (`YearMonth`, por ejemplo `2026-10`), valida que no sea futuro y crea ese período.
4. Si ya existe ranking para ese período, lanza `ConflictoException` (409).
5. `generarRankingMensual` itera por páginas de 500 filas (`TAMANO_BLOQUE_RANKING`):
   - `repoPerfiles.calcularRankingMensual(inicio, fin, pagina)`: consulta donaciones del período por misiones.
   - Por cada fila, se asigna el puesto: si el total de misiones cambia, el puesto pasa al índice general; si es igual, conserva el puesto anterior.
   - Se persiste cada fila `Ranking` en batches; `entityManager.flush()` y `clear()` entre páginas para no retener todo en memoria.
6. **No permite períodos futuros**: el mes en curso puede publicarse como snapshot parcial.
7. **Empates**: donantes con la misma cantidad de misiones comparten el mismo puesto.

### Flujo 3 — Baja lógica de perfil

1. Admin `DELETE /api/perfiles/{idUsuario}` (el rol ADMIN lo valida el front; el backend sólo acepta llamadas de la red interna).
2. `PerfilService.eliminarPerfil` valida que el perfil exista y esté activo.
3. `darDeBajaPerfil`:
   - Marca `activo = false`.
   - Limpia `nombre_usuario`, `categoria_actual`, `progreso_mision` actual e `insignias_obtenidas` (set a vacío).
   - **Preserva intacto** el historial en `impacto_donacion` para salvaguardar métricas contables y snapshots de ranking.
4. Se guarda el perfil modificado. La variante `DELETE /api/perfiles/sincronizacion/{idUsuario}` es idempotente y la usa donaciones-service en la baja en cascada del donante.

### Flujo 4 — Publicación a n8n (insignias)

1. El agregado `Perfil` registra el evento `MisionCompletada`; `NotificacionClient` lo escucha con `@TransactionalEventListener(AFTER_COMMIT)` para el mail, y `N8nClient` con `@EventListener` para la insignia.
2. `N8nClient.encolarInsignia` guarda en `publicacion_pendiente_n8n` y devuelve inmediatamente.
3. Job `procesarPendientes` (cada 30 s por defecto, `OUTBOX_N8N_INTERVALO`) procesa hasta 50 publicaciones por ciclo y reclama con lease 300 s.
4. `N8nClient` envía el webhook a n8n; si n8n responde el ACK, extiende el lease a 7200 s mientras espera el callback asíncrono con la imagen.
5. n8n procesa, llama a `POST /api/publicaciones/{id}/resultado` con la `urlImagen` y el servicio la guarda en la insignia; la fila se confirma y se borra.
6. Si n8n falla, se reintenta con backoff exponencial de 30 s a 3600 s. Al llegar a `MAX_INTENTOS=10`, la fila se marca `descartada=true` y se guarda `ultimoError`; no queda un `resultado="4xx_permanente"`.

---

## 5. Máquina de estados del perfil

La evolución del perfil sigue la secuencia de categorías y misiones:

```
[*]
 └── Primera: alta del perfil (categoría Colaborador, misión "Primera donación")

   estado "Colaborador · Primera donación" as Primera
   Primera --> Racha: insignia + siguiente categoría
   
   estado "Sostenedor · Racha" as Racha
   Racha --> Habil: insignia + siguiente misión
   
   estado "Sostenedor · Hábil Donador" as Habil
   Habil --> RachaT: insignia + siguiente categoría
   
   estado "Transformador · Racha" as RachaT
   RachaT --> Compl: insignia + siguiente misión
   
   estado "Transformador · Completitud" as Compl
   Compl --> HabilT: insignia + siguiente misión
   
   estado "Transformador · Hábil Donador" as HabilT
   HabilT --> Exitosas: insignia + siguiente misión
   
   estado "Transformador · Donaciones Exitosas" as Exitosas
   Exitosas --> Fin: insignia; no hay siguiente

   note right of Primera
       El seed crea Colaborador, Sostenedor y
       Transformador con misiones ordenadas.
       Algunas misiones se comparten entre
       categorías; el avance se reinicia al
       cambiar de categoría.
   end note

   note left of Fin
       La secuencia es administrable: si se
       agregan o reordenan misiones/categorías,
       el camino cambia sin tocar el dominio.
   end note
```

**Transiciones detalladas:**

- **Primera → Racha (Sostenedor):** Se completa "Primera donación" y se otorga la insignia **"Primer paso"**. Como `Colaborador` no tiene otra misión, se pasa a la categoría `Sostenedor`, cuya primera misión es "Racha".
- **Racha → Hábil Donador:** Se completa "Racha" (3 meses consecutivos) y se otorga **"Constancia solidaria"**. Se pasa a "Hábil Donador" dentro de `Sostenedor`.
- **Hábil Donador → Racha (Transformador):** Se completa "Hábil Donador" y se otorga **"Manos a la obra"**. `Sostenedor` no tiene más misiones, así que se pasa a `Transformador`, cuya primera misión vuelve a ser "Racha". El progreso se reinicia, pero las insignias ya obtenidas se conservan.
- **RachaT → Completitud:** Se completa "Racha" dentro de `Transformador`. La misión y la insignia ("Constancia solidaria") son las mismas que en `Sostenedor`; el avance continúa igual, pero no se guarda ni notifica una insignia duplicada.
- **Completitud → Hábil Donador (Transformador):** Se completa "Completitud" (5 donaciones de al menos 3 categorías) y se otorga **"Donador versátil"**. Se pasa a "Hábil Donador".
- **Hábil Donador (Transformador) → Donaciones Exitosas:** Se completa "Hábil Donador" (una donación de 7 bienes o más). La insignia "Manos a la obra" ya estaba obtenida, así que no se duplica.
- **Donaciones Exitosas → Fin:** Se completa con una donación `ENTREGADA` y se otorga **"Ayuda recibida"**. No hay más misiones ni categorías: el perfil queda sin misión activa (`FIN`).

**Reglas de progreso por misión:**

| Misión | Regla | Objetivo |
|---|---|---|
| `Primera donación` | `COINCIDENCIAS 1 · ESTADO=ENTREGADA` | 1 entrega confirmada. |
| `Racha` | `COINCIDENCIAS 3 · ESTADO=ENTREGADA` + constancia `1 MONTHS` | 1 donación en cada uno de 3 meses consecutivos. |
| `Hábil Donador` | `SUPERA_CANTIDAD 1 · 6` | 1 donación que supere 6 bienes (7 o más). |
| `Completitud` | `VALORES_DISTINTOS 5 · 3` | 5 donaciones de al menos 3 categorías distintas. |
| `Donaciones Exitosas` | `COINCIDENCIAS 1 · ESTADO=ENTREGADA` | 1 donación entregada a una entidad beneficiaria. |

> `donaciones-service` informa el estado `ENTREGADA` cuando confirma la entrega; por eso la misión usa ese
> valor y no `RECIBIDA`. El **InicializadorCategorias** siembra la regla con `ENTREGADA` y, al arrancar sobre
> una base ya creada, corrige la regla anterior que esperaba `RECIBIDA`.

---

## 6. Integraciones y contratos

### Eventos internos

| Evento | Productor | Consumidor | Descripción |
|---|---|---|---|
| `MisionCompletada` | `PerfilService` (`AFTER_COMMIT`) | `NotificacionClient`, `N8nClient` | Se dispara cuando una misión se completa. Se usa para notificar al donante y encolar insignia en n8n. |
| `MisionCambiada` | `PerfilService` | `NotificacionClient` | Se dispara cuando el donante cambia de misión o categoría; se notifica al donante. |
| `CategoriaNuevaPublicar` | `PerfilService` | `NotificacionClient` | Se dispara cuando el donante accede a una nueva categoría; se notifica al donante. |

### RabbitMQ (notificaciones)

- `notificaciones.exchange` (topic, durable): incentivos publica avisos de misión/categoría con routing key `notificaciones.incentivo`.
- La cola la declara `notificaciones-service`, no incentivos; `front.live.logistica.events` pertenece al front y no tiene relación con incentivos.
- La outbox `notificacion_pendiente` es el respaldo: si Rabbit falla, se guarda la notificación y `procesarNotificacionesPendientes` la republica cada 30 s (hasta 50 por ciclo).

### REST (endpoints clave)

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/perfiles` | Alta de perfil (falla con `PerfilExistenteException` si el `idUsuario` ya existe). |
| `POST` | `/api/perfiles/lote` | Alta en lote (importación CSV, hasta 500 por llamada). |
| `GET` | `/api/perfiles/{idUsuario}` | Consultar perfil completo. |
| `GET` | `/api/perfiles/{idUsuario}/publico` | Vista pública (solo nombre y categoría). |
| `GET` | `/api/perfiles/{idUsuario}/mision` | Misión vigente y progreso. |
| `GET` | `/api/perfiles/{idUsuario}/insignias` | Insignias obtenidas. |
| `PATCH` | `/api/perfiles/donacion/{idUsuario}` | Aplicar impacto de donación (idempotente por `idDonacion`). |
| `PUT` | `/api/perfiles/{idUsuario}` | Actualizar datos del perfil (nombre). |
| `GET` | `/api/rankings` | Listar rankings históricos. |
| `POST` | `/api/rankings` | Crear ranking de un período (header `Admin-Id`). |
| `GET` | `/api/rankings/actual` | Ranking del mes en curso / último snapshot. |
| `GET` | `/api/rankings/{id}/top` | Top N posiciones del ranking. |
| `GET` | `/api/misiones` | Listar misiones. |
| `POST` | `/api/misiones/admin` | Crear misión (header `Admin-Id`). |
| `POST` | `/api/publicaciones/{id}/resultado` | Callback de n8n con la imagen de la insignia. |
| `DELETE` | `/api/perfiles/{idUsuario}` | Baja lógica del perfil (admin). |

### gRPC

`incentivos-service` **no expone gRPC**: la integración con `front-service` y `donaciones-service` es por REST. Los únicos clientes gRPC del sistema son los del front hacia donaciones y logística.

---

## 7. Decisiones que conviene defender

**1. ¿Por qué la baja es lógica y no física?**
Para preservar el historial contable: `impacto_donacion` y los snapshots de ranking deben permanecer intactos para las métricas a largo plazo. Anonimizar datos (borrar nombre, email, categoría, progreso) permite que el donante se re-registre later con una cuenta nueva, mientras el historial contable no se pierde.

**2. ¿Por qué idempotente por `idDonacion`?**
Una donación puede ser notificada dos veces (reintento por fallo de red, reprocesamiento de eventos). Si no fuera idempotente, el donante recibiría doble impacto, doble avance de misión y doble insignia. La PK `idDonacion` en `impacto_donacion` garantiza que el mismo donante no cobre el mismo impacto dos veces.

**3. ¿Por qué 3 reintentos ante carrera optimista?**
Las carreras ocurren cuando dos hilos intentan aplicar impacto al mismo perfil simultáneamente. Con `@Version` y 3 intentos (backoff 20-100 ms con jitter), se logra convergencia en la práctica. Si se agotan los 3, se lanza `OptimisticLockingFailureException` y el handler traduce a respuesta 409 al cliente.

**4. ¿Por qué el ranking es un snapshot y no un cálculo en vivo?**
Un cálculo en vivo sobre tablas grandes (millones de perfiles) tendría latencia inaceptable. El snapshot se genera una vez por mes (día 1 a las 00:05), es inmutable y permite consultas rápidas con paginación. El período es fijo y no admite fechas futuras.

**5. ¿Por qué la outbox a n8n usa lease y backoff?**
Para garantizar que cada publicación a n8n se entrega al menos una vez, pero sin bloquear la base de datos indefinidamente. El lease de 300 s permite que si el proceso se cae, el trabajo quede disponible para ser reclamado por otra instancia (el callback de la imagen extiende el lease a 7200 s). El backoff exponencial de 30 s a 3600 s evita una tormenta de reintentos si n8n está caído; a los 10 intentos la fila se descarta con `descartada=true` y `ultimoError`.

**6. ¿Por qué el seed de categorías e misiones se corre solo la primera vez?**
`InicializadorCategorias` (`@Order(1)`, `CommandLineRunner`) chequea `repositorioCategorias.count() != 0` al arrancar. Si ya existen, apenas actualiza URLs de ejemplo de insignias. Si la base está vacía, crea las 3 categorías y 5 misiones base. En un entorno de producción el servicio ya habrá corrido este proceso al primer despliegue.

**7. ¿Por qué el ranking usa bloques de 500 filas?**
Para evitar `HeapMemoryError` al cargar millones de posiciones en memoria. La iteración por páginas de `500` filas permite generar el ranking completo sin saturar la JVM, y el `entityManager.clear()` entre bloques libera el contexto de persistencia.

**8. ¿Por qué el scheduler de constancia corre a las 00:00?**
`ConfiguracionJobsConfig` usa el cron `0 0 0 * * ?` (medianoche). La constancia se recomputea sobre los perfiles que tienen una misión activa y que fueron creados o actualizados en la ventana de tiempo considerada. Hacerlo a medianoche evita interferir con las operaciones diurnas.

**9. ¿Por qué no se crean perfiles duplicados?**
La PK de `perfil` es `idUsuario` (el id del donante en donaciones-service): un donante tiene un único perfil. `crearPerfil` falla con `PerfilExistenteException` si el id ya existe, y el alta en lote saltea los ids ya presentes (`buscarIdsExistentes`) para que reintentar una importación parcial sea idempotente. La unicidad de username/email es responsabilidad de Keycloak y del front, no de incentivos.

**10. ¿Por qué la constancia se recalcula a medianoche y el ranking el día 1?**
La constancia se reevalúa a diario (00:00) para los perfiles cuya misión activa tiene una regla de constancia (por ejemplo, "Racha": 1 donación por mes durante 3 meses). El ranking mensual es un acumulado del mes completo y se cierra el día 1 a las 00:05. Separar ambos horarios evita que una corrida afecte a la otra.

---

## 8. Cómo demostrarlo

```bash
# Arrancar el servicio
mvn spring-boot:run -pl incentivos-service

# Swagger
# http://localhost:8082/api-docs

# Crear un perfil (necesita un idUsuario de donaciones-service)
curl -X POST http://localhost:8082/api/perfiles \
  -H "Content-Type: application/json" \
  -d '{"idUsuario":"12345678-1234-5678-1234-567812345678","nombreUsuario":"Juan","role":"DONANTE"}'

# Aplicar impacto de una donación (idempotente por idDonacion)
curl -X PATCH http://localhost:8082/api/perfiles/donacion/12345678-1234-5678-1234-567812345678 \
  -H "Content-Type: application/json" \
  -d '{"idDonacion":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","fechaEntrega":"2024-05-20T10:00:00","cantidadBienes":3,"categoria":"Alimentos","subCategoria":"Frutas","entidadBeneficiaria":"Comedor Central","estado":"ENTREGADA"}'

# Consultar perfil
curl http://localhost:8082/api/perfiles/12345678-1234-5678-1234-567812345678

# Consultar misión vigente
curl http://localhost:8082/api/perfiles/12345678-1234-5678-1234-567812345678/mision

# Actualizar el nombre del perfil
curl -X PUT http://localhost:8082/api/perfiles/12345678-1234-5678-1234-567812345678 \
  -H "Content-Type: application/json" \
  -d '{"nombreUsuario":"Juan Pérez"}'

# Generar ranking manual (admin; el header es Admin-Id, no X-Admin-Id)
curl -X POST http://localhost:8082/api/rankings \
  -H "Content-Type: application/json" \
  -H "Admin-Id: 00000000-0000-0000-0000-000000000001" \
  -d '{"periodo":"2024-05"}'

# Consultar ranking actual (paginado con page/size)
curl "http://localhost:8082/api/rankings/actual?size=10"

# Baja lógica de perfil (el front valida ADMIN; el endpoint no recibe header)
curl -X DELETE http://localhost:8082/api/perfiles/12345678-1234-5678-1234-567812345678

# Flujo completo:
# 1. Donación confirmada → outbox de donaciones → PATCH /api/perfiles/donacion/{id}
# 2. Si misión completa → MisionCompletada → NotificacionClient (mail) + N8nClient (insignia)
# 3. Progresión a siguiente misión o categoría
# 4. Ranking mensual generado día 1 a las 00:05
# 5. Baja lógica preserva impacto histórico
```

Los diagramas Mermaid se encuentran en `docs/diagramas/`:
- `incentivos-arquitectura.mmd` / `.png` — Contexto e integraciones.
- `incentivos-progresion.mmd` / `.png` — Secuencia de categorías y misiones.
- `incentivos-secuencia-impacto.mmd` / `.png` — Aplicación de impacto e idempotencia.

Fuentes en el código:
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/services/PerfilService.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/services/RankingService.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/Perfil/Perfil.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/Mision/Mision.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/Mision/Operacion/Operacion.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/Mision/Operacion/Operaciones/CantidadCoincidencias.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/Mision/Operacion/Operaciones/SuperaCantidad.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/Mision/Operacion/Operaciones/ValoresDistintos.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/CategoriaPerfil/Categoria.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/entities/Perfil/ProgresoMision.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/ServiciosInternos/InicializadorCategorias.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/clients/NotificacionClient.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/clients/N8nClient.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/services/PublicacionesN8nService.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/events/MisionCompletada.java`
- `incentivos-service/src/main/java/ar/edu/utn/frba/ddsi/incentivos/models/events/MisionCambiada.java`

---

## Parte 4 — Frontend

# Frontend — guía para el coloquio

`front-service` es la capa de presentación del sistema: interfaz de usuario (Thymeleaf SSR), autenticación y autorización (Keycloak/OIDC), comunicación con los servicios backend (REST, gRPC) y actualizaciones en tiempo real (SSE). Se ejecuta en el puerto `8080`.

- **Puerto HTTP:** `8080` (SSR; detrás de Caddy)
- **gRPC:** es **cliente**, no servidor: no expone puerto gRPC. Consume el gRPC de donaciones (`:9091`) y logística (`:9090`) con mTLS. En local se conecta directo a `donaciones-service`/`logisticas-service`; en despliegue pasa por el contenedor `grpc-proxy` (Envoy), que escucha en `19091`/`19090` dentro de la red de compose. El front no tiene nada que ver con el `9093` (ese es el puerto de Alertmanager).
- **Cliente OAuth2:** `front-service` del realm `ddsi` en Keycloak

---

## 1. Qué hace y qué no hace

**Hace:**

- Renderizado SSR con Thymeleaf: páginas HTML con fragments reutilizables.
- Integración con Keycloak/OIDC: login, logout, verificación de email, roles y identidad estable (`sub`).
- Control de acceso por ruta (SecurityConfig): reglas por rol y por patrón de URL.
- Consumo de eventos de logística por RabbitMQ (cola no durable) y difusión por SSE a navegadores.
- Publicación de invalidaciones y heartbeat por SSE; fallback de polling cada 30 s en el JS.
- Gestión de perfil de usuario: `IdentidadService` resuelve roles desde `realm_access` y fallback por email.
- Cambio de rol activo desde el frontend: `RolController` actualiza el atributo de sesión.
- Endpoints públicos: landing, login, register, términos, verificar, seguimiento (`/seguimiento/{token}`).
- Endpoints autenticados: realizar donación, notificaciones, panel por rol.
- Clientes REST y gRPC para consumir donaciones, incentivos y logística.
- Rate limiting y request ID tracing en todas las respuestas.
- Fragmentos Thymeleaf (`app-shell`, `mapa`, `registro-campos`, `toast-region`) y design tokens (`css/tokens.css`).

**No hace:**

- No toma decisiones de negocio: la lógica queda en los servicios (`donaciones-service`, `incentivos-service`).
- No gestiona la base de datos directamente: usa los clientes de los servicios backend.
- No garantiza la consistencia de sesiones entre múltiples instancias del front sin Keycloak.
- No maneja el envío de mails: ese camino es `notificaciones-service → n8n → proveedor de correo`.
- No valida captcha ni anti-spam en el registro: eso depende de Keycloak y la política de reclamo.

---

## 2. Las piezas de la arquitectura

| Pieza | Rol |
|---|---|
| `SecurityConfig` | Cadena de filtros de seguridad, reglas por ruta, mapeo de roles Keycloak → roles de dominio. |
| `IdentidadService` | Resuelve el perfil del usuario autenticado (`sub` de Keycloak, fallback por email). |
| `ProfileRedirectHandler` | Redirige al login exitoso según el rol activo (donante → `/donante/mapa`, admin → `/admin`). |
| `SeguimientoTokenService` | Convierte el id interno de una ruta en token AES/GCM opaco y reutilizable (`/seguimiento/{token}`). |
| `FrontLiveUpdates` | Difunde invalidaciones por SSE (`/api/entidad/seguimiento/eventos` autenticado). |
| `LiveLogisticaListener` | Consume eventos de logística por Rabbit y publica `actualizacion` por SSE. |
| `SeguimientoController` | Renderiza la vista `/seguimiento/{token}`; valida acceso por vínculo con la ruta. |
| `EntidadApiController` | Endpoint SSE autenticado `/api/entidad/seguimiento/eventos`. |
| `RealizarDonacionController` | Flujo de formulario de donación desde el frontend; fuerza `origen = DONANTE` para que la donación nazca en `PENDIENTE_INGRESO`. |
| `CuentaRolesController` | Autoservicio para **agregar** los roles `DONANTE`/`ENTIDAD` a una cuenta ya autenticada (`/cuenta/roles`). |
| `RolController` | Cambia el **rol activo** de la sesión entre los roles que el usuario ya tiene (`POST /rol/{rol}`). |
| `VerificacionController` | Maneja el link de verificación de email (`/verificar`). |
| `KeycloakRegistrationClient` | Integración con Admin API de Keycloak (crear usuario, marcar email verificado). |
| `DonacionesClient / IncentivosClient / LogisticasClient` | Clientes REST para consumir los servicios backend. |
| `RateLimitFilter / RequestIdFilter` | Rate limit token bucket y enrichado de logs con `request_id`. |
| `LogCtx` | Tags de negocio en los logs (`servicio`, `nivel`, `donacion`, `entidad`, `accion`). |

### Flujo de login y OIDC

1. Usuario accede a `/login` o es redirigido a `/oauth2/authorization/keycloak`.
2. Keycloak autentica y devuelve un ID token con `realm_access.roles`.
3. `SecurityConfig.keycloakAuthoritiesMapper` mapea los roles del realm a `ROLE_ADMIN`, `ROLE_DONANTE`, `ROLE_ENTIDAD`, `ROLE_CHOFER` (uppercase).
4. El mismo mapper consulta `donaciones-service` por el `sub` (`GET /api/identidades/por-sub/{sub}`) y agrega los roles de dominio (ADMIN, DONANTE, ENTIDAD, CHOFER). `IdentidadService` hace esa misma resolución para los controllers.
5. Si el `sub` no tiene rol de dominio (perfil huérfano), se usa el fallback por `email` y `PoliticaDeReclamo.puedeReclamar`.
6. `ProfileRedirectHandler` redirige según el rol más específico encontrado: donante → `/donante/mapa`, entidad → `/entidad`, chofer → `/chofer`, admin → `/admin`.

### Aceptación de términos por rol

1. `ProfileRedirectHandler` manda al usuario autenticado al portal de su rol (`/donante/mapa`, `/entidad`, `/chofer` o `/admin`).
2. `TerminosAceptacionInterceptor` (registrado en `WebConfig` para los portales y páginas privadas, excepto `/aceptar-terminos`) obtiene los roles `ROLE_*` de la sesión y los traduce a `RolTerminos`. Si la sesión ya tiene cacheada la versión vigente de **todos** esos roles, deja pasar.
3. Si falta alguno, consulta una sola vez en Keycloak los atributos versionados de la cuenta (`sub`) con la Admin API y cachea en la sesión las versiones aceptadas. Los roles que no tienen la versión vigente quedan pendientes.
4. Si hay roles pendientes, guarda el destino original y redirige a `/aceptar-terminos`: una página con checkbox obligatorio, links a `/terminos` y a la política de privacidad, y la lista de roles que se van a aceptar.
5. `POST /aceptar-terminos` valida `aceptaTerminos=true` y llama a `KeycloakRegistrationClient.marcarTerminosAceptados(sub, rolesPendientes)`, que actualiza un atributo por rol con la Admin API, conservando el resto del perfil, y verifica que Keycloak los haya persistido. Si falla, muestra un error y no deja pasar.
6. Al aceptar, la sesión queda marcada para esos roles y se vuelve al destino original (o al portal del rol). La aceptación no viaja en el ID token ni se mezcla con los roles de la aplicación.

**Versión por rol:** cada valor del enum `RolTerminos` (`DONANTE`, `ENTIDAD`, `CHOFER`, `ADMIN`) tiene su propia versión vigente y sus propios atributos:

| Rol | Atributo de versión | Atributo de fecha |
|---|---|---|
| Donante | `terminosAceptadosDonante` | `terminosAceptadosEnDonante` |
| Entidad | `terminosAceptadosEntidad` | `terminosAceptadosEnEntidad` |
| Chofer | `terminosAceptadosChofer` | `terminosAceptadosEnChofer` |
| Admin | `terminosAceptadosAdmin` | `terminosAceptadosEnAdmin` |

Cambiar la versión de un rol en `RolTerminos` hace que solo esos usuarios vuelvan a aceptar. Las cuentas existentes que no tengan el atributo también son redirigidas en su próximo ingreso.

**Alta de usuarios:** el checkbox de `/register` sigue siendo obligatorio y validado en el servidor; al crear la cuenta se registra la aceptación del rol elegido. Los choferes creados por un administrador no pasan por `/register`: aceptan en su primer ingreso.

> **Requisito de despliegue:** el perfil de usuario del realm debe declarar los ocho atributos como administrables solo por admin. Están en `deploy/infra2-keycloak/user-profile.json`, embebidos en `deploy/local/keycloak/ddsi-realm.json` y en `deploy/infra2-keycloak/realm-ddsi.json`. En un Keycloak ya importado, `deploy/infra2-keycloak/post-import.sh` actualiza el perfil de forma idempotente. Si el perfil no está aplicado, el front no puede guardar la aceptación y el usuario queda bloqueado (falla cerrado).

### Flujo de SSE y actualizaciones en tiempo real

1. En las vistas de **entidad** (`entidad/dashboard` y `entidad/seguimiento`), el JS llama a `EventSource("/api/entidad/seguimiento/eventos")` (endpoint protegido con `ROLE_ENTIDAD`).
2. `FrontLiveUpdates.subscribe()` crea un `SseEmitter` y lo registra en una lista `CopyOnWriteArrayList`.
3. `LiveLogisticaListener.onLogisticaEvent` consume eventos de RabbitMQ (`front.live.logistica.events`) y llama a `liveUpdates.publish(tipo)`.
4. El SSE envía mensajes `actualizacion` con datos `{"tipo": "cambio"}`.
5. El JS recibe el evento y llama a `refresh()` para actualizar el mapa/estadísticas (solo si la pestaña no está oculta).
6. El polling de respaldo arranca desde el inicio y se detiene si el SSE abre; si el SSE falla, vuelve: `setInterval(refresh, 30000)` (`front.polling.seguimiento-ms=30000`).
7. Cada 20 s, `FrontLiveUpdates.heartbeat` envía un mensaje `heartbeat` para mantener la conexión viva.
8. La página `/seguimiento/{token}` (donante, chofer, entidad o admin) es estática: resuelve el token AES/GCM con `SeguimientoTokenService`, valida acceso y renderiza; no abre SSE.

---

## 3. Modelo de datos (elementos clave)

| Entidad / Componente | Campos importantes | Notas |
|---|---|---|
| `Usuario Keycloak` | `sub` (stable), `email`, `realm_access.roles` | La identidad estable es el `sub`: es inmutable aunque cambie email/username. |
| `Atributos de consentimiento` | `terminosAceptados<Rol> = v1`, `terminosAceptadosEn<Rol> = <ISO-8601>` | Marcan qué versión de los términos aceptó cada rol y cuándo. Se escriben por Admin API, son admin-only y no se mezclan con los roles. |
| `IdentidadDTO` | `idUsuario`, `roles`, `email`, `vinculada` | Armado por `IdentidadService` a partir del `sub` y el fallback por email. |
| `Rol activo (sesión)` | `String` guardado en `HttpSession` | Determina la redirección inicial después del login (`ProfileRedirectHandler`). |
| `Token de seguimiento` | AES/GCM, opaco, reutilizable | No se puede modificar sin la clave del servidor. Se genera a partir del `idRuta`. |
| `SseEmitter` | `id`, `finalización`, `timeout` | Por sesión de navegador; se limpia al completarse, timeout o error. |
| `LogCtx` | `servicio`, `nivel`, `request_id`, tags de negocio | Enriquecimiento de logs en todos los servicios; los tags los setean los controladores. |

**Roles por ruta (SecurityConfig):**

| Ruta | Roles permitidos |
|---|---|
| `/` / `/landing` / `/login` / `/register` / `/sin-acceso` / `/terminos` | Públicos (anonimato) |
| `/verificar`, `/seguimiento/**`, `/oauth2/**`, `/login/oauth2/**` | Públicos (token/email) |
| `GET /perfil/(donante|entidad)/{uuid}` | Público (perfil con id válido) |
| `/realizar-donacion`, `/notificaciones` | `authenticated` |
| `/donaciones/donantes` | `ADMIN` |
| `GET /donaciones` | `permitAll` |
| `GET /donaciones/{id}` | `permitAll` |
| `/panel`, `/admin/**`, `/donaciones/**`, `/donantes/**` | `ADMIN` |
| `/api/reconciliacion/**` | `ADMIN` |
| `/donante` / `/donante/**` | `DONANTE` |
| `/chofer` / `/chofer/**` | `CHOFER` |
| `/entidad/**` / `/api/entidad/**` | `ENTIDAD` |
| `/rol/**`, `/cuenta/**` | `authenticated` |
| cualquier otra ruta | `authenticated` |

---

## 4. Flujos principales

### Flujo 1 — Login, registro y verificación de email

1. Usuario visita `/login` o `/register`.
2. Si es login con error, se muestra mensaje; si es logout, mensaje de confirmación.
3. Registro POST `/register`:
   - Valida usuario/contraseña/email (mínimo 3/8 caracteres).
   - Exige tildar **“Acepto los términos y condiciones y la política de privacidad”** (`aceptaTerminos=true`). El checkbox es obligatorio en el formulario y el servidor rechaza el alta si no llega aceptado.
   - Chequea Keycloak: si el email o username ya existen, deriva a "inicia sesión y agregá rol".
   - Si no existen, crea usuario en Keycloak (password temporal) y perfil en `donaciones-service`.
   - Si la verificación está habilitada, envía mail de verificación (link `/verificar?token=`).
   - Si la verificación está desactivada, el email se marca verificado automáticamente.
4. Verificación GET `/verificar?token=`:
   - `VerificacionController` descifra el token con `VerificacionEmailTokenService` (AES/GCM; el token cifra el id de Keycloak y su vencimiento a 24 h).
   - Marca el email de la cuenta Keycloak como verificado vía Admin API.
   - Si quien abre el link es la misma persona logueada, guarda en sesión `emailVerificadoEnSesion`.
   - `POST /verificar/reenviar` permite reenviar el mail, con un límite de un envío por minuto por sesión.
5. Post-verificación, el usuario es redirigido a su panel según su rol.

### Flujo 2 — Seguimiento de ruta (público + autenticado)

1. Panel/admin genera un token con `SeguimientoTokenService.generar(idRuta)` y lo publica en la vista (la URL del evento usa el id crudo, la vista pública usa el token).
2. Usuario accede a `/seguimiento/{token}` (GET).
3. `SeguimientoController.seguimiento`:
   - Resuelve el token con `tokenService.resolver(token)` → `UUID idRuta`.
   - Si es inválido, redirige a `/`.
   - Consume la ruta por `LogisticasClient.obtenerRuta(idRuta)`.
   - **Valida acceso**: `puedeVer(ruta, authentication)`:
     - Admin: cualquier admin puede ver.
     - Chofer: debe ser el chofer asignado a la ruta (comparación de `idChofer`).
     - Entidad: debe ser la entidad que tiene paradas en la ruta.
     - Donante: debe haber donado a una donación que esté en la ruta (verificación por donaciones del donante).
   - Si no pasa alguna validación, redirige a `/sin-acceso`.
   - Renderiza la vista `seguimiento/ruta` con mapa, paradas, estado y estadísticas.
4. El usuario ve el mapa con el trazado y el estado de cada entrega.

### Flujo 3 — Consumo de eventos y SSE

1. La vista de entidad abre `EventSource("/api/entidad/seguimiento/eventos")` con sesión OAuth2 (`ROLE_ENTIDAD`).
2. `LiveLogisticaListener` recibe eventos de Rabbit (`front.live.logistica.events`) y publica `actualizacion` por SSE.
3. El JS en `live-updates.js`:
   - Arranca el polling de respaldo.
   - En `stream.onopen`, detiene el fallback de polling.
   - En `stream.addEventListener("actualizacion", ...)`, si el documento no está hidden, llama a `refresh()`.
   - En `stream.onerror`, reanuda el polling fallback.
4. Polling fallback: cada 30 segundos (`ENTIDAD_POLLING_MS`, default 30000).
5. Heartbeat cada 20 s desde `FrontLiveUpdates` mantiene la conexión SSE viva.

### Flujo 4 — Roles: agregar y cambiar el rol activo

1. Usuario logueado accede a `/cuenta/roles` (GET) para ver qué roles de autoservicio le faltan.
2. `POST /cuenta/roles/{rol}` (`DONANTE` o `ENTIDAD`): `CuentaRolesController` reutiliza el perfil si existe o lo crea en donaciones-service, asigna el rol en Keycloak y refresca las autoridades de la sesión. `CHOFER` y `ADMIN` quedan fuera del autoservicio.
3. Para alternar entre roles que el usuario **ya tiene**, el header usa `POST /rol/{rol}`: `RolController` valida que la cuenta tenga esa autoridad y guarda `rolActivo` en la sesión.
4. El usuario es redirigido al destino del rol (`/admin`, `/donante`, `/chofer`, `/entidad`) o a `next` si es una ruta interna válida.

### Flujo 5 — Alta de donación: donante web vs. admin

1. **Alta web del donante** (`/realizar-donacion`): `RealizarDonacionController` fuerza `origen = DONANTE` en el `FormularioDonacionDTO` (sin importar lo que venga por parámetro) y crea la donación en `PENDIENTE_INGRESO`. La pantalla de éxito y el mapa del donante le indican que debe llevar los bienes al depósito; el filtro y el chip del historial usan la etiqueta “Pendiente de ingreso”.
2. **Alta administrativa** (`/admin/donaciones/nuevo`): `AdminController` fuerza `origen = ADMIN`; la donación nace directamente en `EN_DEPOSITO`.
3. **Confirmación de ingreso** (`/admin/donaciones`): las donaciones en `PENDIENTE_INGRESO` muestran el botón **Confirmar ingreso**, que postea al endpoint existente `/admin/donaciones/{id}/estado` con `nuevoEstado=EN_DEPOSITO` y justificación automática. La pantalla de edición muestra los bienes como solo lectura mientras no se confirme el ingreso.

---

## 5. Máquina de estados (simplificada)

No hay una máquina de estados compleja en el frontend, pero el flujo de autenticación y roles se puede resumir:

```
[Sin sesión]
   │
   ├───> GET /login          (mostrar formulario)
   │
   ├───> GET /register        (mostrar formulario de registro)
   │
   └───> GET /oauth2/authorization/keycloak
           │
           └───> Keycloak auth
                   │
                   ├───> éxito: IdentidadService.resolver → ProfileRedirectHandler
                   │                           → redirigir según rol
                   │
                   └───> fallo: volver a /login con error
```

**Estados de la vista de seguimiento:**

| Estado | Significado | Acción en UI |
|---|---|---|
| `deposito` | Donación en depósito | Mostrar punto de partida en mapa. |
| `PENDIENTE` | Esperando asignación | No muestra mapa activo. |
| `EN_CAMINO` | Ruta iniciada, entregas en curso | Mostrar mapa con trazado actual. |
| `ENTREGADA` | Entrega completada | Marcar parada como completada, ocultar del mapa activo. |
| `ENTREGA_FALLIDA` | Entrega fallida | Mostrar justificación, ofrecer reingreso a depósito. |

---

## 6. Integraciones y contratos

### Keycloak (OIDC realm `ddsi`)

- **Cliente:** `front-service` con client-id `front-service`.
- **Client de registro:** `front-registration` (usado por `HomeController` para crear cuentas).
- **Urls configuradas:**
  - `authorization-uri`: `http://localhost:8180/realms/ddsi/protocol/openid-connect/auth`
  - `token-uri`: `http://localhost:8180/realms/ddsi/protocol/openid-connect/token`
  - `issuer-uri`: `http://localhost:8180/realms/ddsi`
  - `post-logout-redirect-uri`: `http://localhost:8080/`
  - `redirect-uri`: `http://localhost:8080/login/oauth2/code/keycloak`

### REST clientes (desde front-service)

| Servicio | Base URL | Endpoints importantes |
|---|---|---|
| `donaciones-service` | `:8084/api` | Formulario, donaciones, matchmaking, estados, entidades. |
| `incentivos-service` | `:8082/api` | Perfiles, misiones, ranking, categorías. |
| `logisticas-service` | `:8086/api` | Rutas, eventos, seguimiento. |
| `notificaciones-service` | `:8083/api` | Alertas, notificaciones. |

### gRPC (con mTLS)

- `front-service` usa `DonacionesGrpcClient` y `LogisticaGrpcClient`. En local apuntan directo a `donaciones-service:9091` y `logisticas-service:9090`; en despliegue el tráfico pasa por el `grpc-proxy` (Envoy) que vuelve a establecer mTLS hacia cada servidor.
- Los certificados viven en `certs/grpc-dev/`.
- Por defecto el canal es mTLS; en modo `plain` la seguridad queda a cargo de la red privada.
- Errores mapeados a `INVALID_ARGUMENT`, `NOT_FOUND`, `FAILED_PRECONDITION`, `INTERNAL`.

### RabbitMQ (eventos de logística para el frontend)

- Cola no durable: `front.live.logistica.events` (auto-delete).
- Consumido por `LiveLogisticaListener` → difunde por SSE.
- Los eventos que llegan son solo `tipoEvento` (cambian la UI), no los datos completos. Los datos se vuelven a leer por las APIs autenticadas.

### Rate limiting

- `RateLimitFilter` es un `@Component` de front-service (token bucket en memoria, por IP de origen) que se aplica a todas las rutas HTTP salvo `/actuator/health`.
- Defaults: `RATE_LIMIT_ENABLED=true`, `RATE_LIMIT_REQUESTS=120`, `RATE_LIMIT_WINDOW_SECONDS=60`.
- Counter `tpa.http.rate_limit.rejected` con tags `service` y `reason` (`limit` o `client_capacity`).
- Envoy también aplica `local_ratelimit` al tráfico gRPC.

---

## 7. Decisiones que conviene defender

**1. ¿Por qué el token de seguimiento es AES/GCM y no JWT?**
Porque el token es opaco y reutilizable: se genera a partir del `idRuta` con encriptación simétrica AES/GCM, con un IV de 12 bytes y tag de 128 bits. No contiene información legible, no vence por tiempo (solo si se revoca la clave) y puede reutilizarse en diferentes sesiones. Un JWT llevaría firma y claims que complicarían el diseño "solo id"; el AES/GCM es más simple y seguro para este caso de uso.

**2. ¿Por qué `/seguimiento/{token}` es `permitAll` pero el controller exige autenticación?**
En `SecurityConfig` la ruta figura como `permitAll` para que el link sea compartible (por ejemplo, en un mail) y llegue al controller en lugar de rebotar al login. Pero `SeguimientoController.puedeVer` exige una sesión autenticada y valida pertenencia: admin ve todo; chofer solo su ruta; entidad solo rutas con sus paradas; donante solo rutas con sus donaciones. Un anónimo o un usuario sin pertenencia se redirige a `/sin-acceso`; un token inválido o una ruta inexistente se redirige a `/`.

**3. ¿Por qué el SSE es autenticado (`/api/entidad/seguimiento/eventos`) y no público?**
Porque el SSE alimenta el dashboard de entidad y expone cambios de estado de rutas y entregas. Está bajo `/api/entidad/**`, que `SecurityConfig` restringe a `ROLE_ENTIDAD`. El seguimiento por token sigue siendo autenticado y se renderiza de forma estática; para donante/chofer no hay SSE, y el refresco se resuelve recargando o por polling cuando la vista lo habilita.

**4. ¿Por qué el fallback es polling de 30 s y no WebSockets?**
WebSockets requerirían una capa de mantenimiento de conexiones (STOMP, SockJS) y manejo de reconexiones en el cliente. El SSE ya provee conexión persistente con reconexión automática por el navegador, y el polling queda como respaldo si el SSE falla (corte de red, firewall, etc.). La combinación SSE + polling cubre el 99% de los casos sin la complejidad de un socket server.

**5. ¿Por qué los roles se resuelven desde `realm_access` y fallback por email?**
La identidad estable en Keycloak es el `sub`, que es inmutable. Pero los roles de dominio (DONANTE, ENTIDAD, CHOFER) se asocian al perfil en `donaciones-service`. Si el usuario es nuevo y aún no tiene perfil vinculado, el fallback por email permite que el sistema funcione hasta que un admin le asocie el perfil. `PoliticaDeReclamo.puedeReclamar` controla si el email puede reclamar un perfil huérfano (según verificación de email activa).

**6. ¿Por qué el registro crea usuario en Keycloak primero y luego perfil en donaciones?**
Si falla la creación en Keycloak, no se crea nada en donaciones (consistencia). Si Keycloak responde tarde o la conexión se corta, el código tiene un `catch` que busca la cuenta por email/username y continúa con el alta del perfil usando el `userId` ya existente. Esto hace el registro tolerante a fallos de red puntuales.

**7. ¿Por qué `/cuenta/roles` permite autoservicio solo de `DONANTE` y `ENTIDAD`?**
`CuentaRolesController` solo acepta roles de la lista `[DONANTE, ENTIDAD]`: son los que una persona puede agregarse sin validación administrativa, reutilizando su cuenta de Keycloak y su email. `CHOFER` y `ADMIN` quedan excluidos a propósito porque habilitan operaciones sensibles. Una vez que la cuenta tiene varios roles, `RolController` permite alternar el rol activo de la sesión, pero solo entre las autoridades que ya posee.

**8. ¿Por qué el login usa `/oauth2/authorization/keycloak` y no formulario clásico?**
Porque el sistema usa SSO contra Keycloak realm `ddsi`. El flujo OIDC/OpenID Connect es el estándar para auth moderna, permite login con cuentas sociales si se configura, y el mapper de roles (`keycloakAuthoritiesMapper`) carga los roles de dominio automáticamente. Un formulario clásico habría implicado guardar contraseñas y gestionar sesiones propias, lo cual ya resuelve Keycloak.

**9. ¿Por qué los fragments Thymeleaf (`app-shell`, `mapa`, etc.)?**
Para lograr una estructura de página consistente sin duplicar HTML. El fragment `app-shell` incluye el header, el contenido principal y el pie. Los fragments `mapa`, `registro-campos`, `toast-region` son reutilizables en múltiples páginas. Esto acelera el desarrollo y mantiene consistencia visual.

**10. ¿Por qué la verificación de email vence a las 24 horas?**
El link de verificación contiene un token AES/GCM que cifra el id de Keycloak y el instante de vencimiento (`VerificacionEmailTokenService`, vigencia `24 h`). El servidor descifra y compara el vencimiento; no hace falta guardar el token en la base. Esto evita que links viejos sigan siendo válidos y obliga a verificar el email de forma activa y reciente; `POST /verificar/reenviar` permite pedir uno nuevo (máximo uno por minuto por sesión).

---

## 8. Cómo demostrarlo

```bash
# Arrancar el servicio (usar el overlay con Caddy si se quiere gRPC)
mvn spring-boot:run -pl front-service

# No hay Swagger en el front (es SSR con controllers Thymeleaf); se prueba navegando.

# Probar login (usando Keycloak en localhost:8180)
# 1. Acceder a http://localhost:8080/login
# 2. Credenciales: user/admin (creados en Keycloak)
# 3. Después de login, ir a /donante/mapa o /entidad según el rol

# Registrar un nuevo usuario (si la verificación está apagada)
curl -X POST http://localhost:8080/register \
  -d "username=nuevo_user&password=12345678&email=nuevo@test.com&tipoRegistro=DONANTE&aceptaTerminos=true"

# Verificar email (usar el token que llega en el mail)
# El token lo genera VerificacionEmailTokenService (AES/GCM, vence a las 24 h) y se
# resuelve en GET /verificar?token=...

# Probar seguimiento por token
# 1. Obtener el token desde la vista/API que lo genera (SeguimientoTokenService.generar(idRuta)).
# 2. Acceder a http://localhost:8080/seguimiento/{token} con una sesión que tenga permiso:
#    admin, el chofer de la ruta, una entidad con paradas en la ruta o un donante con donaciones en la ruta.
# 3. El sistema resuelve el token, valida pertenencia y muestra la vista de la ruta.

# Ver SSE en la consola del navegador
# 1. Abrir el dashboard de entidad (/entidad) logueado con ROLE_ENTIDAD.
# 2. Abrir la consola F12 → Network → EventStream, o ver los eventos 'actualizacion'.
# 3. Probar cortando el SSE: el JS vuelve al polling de respaldo cada 30 s.

# Flujo completo:
# 1. GET /login → redirigir a Keycloak
# 2. Keycloak auth → callback con token
# 3. keycloakAuthoritiesMapper → roles de realm + roles de dominio por sub/email
# 4. ProfileRedirectHandler → redirigir según rol
# 5. Usuario en su panel (donante/mapa, entidad/, chofer/, admin/)
# 6. El dashboard de entidad usa SSE; el resto de las vistas, polling o recarga
# 7. Agregar rol: POST /cuenta/roles/{rol}; alternar rol activo: POST /rol/{rol}
```

Los diagramas Mermaid se encuentran en `docs/diagramas/`:
- No hay diagramas Mermaid específicos de frontend en este repositorio; los flujos de login/OIDC, SSE y seguimiento están descritos en las secciones 2 y 4 de esta guía.

Fuentes en el código:
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/config/SecurityConfig.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/services/IdentidadService.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/services/SeguimientoTokenService.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/controllers/SeguimientoController.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/config/ProfileRedirectHandler.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/controllers/RolController.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/controllers/CuentaRolesController.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/controllers/VerificacionController.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/controllers/HomeController.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/services/FrontLiveUpdates.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/messaging/LiveLogisticaListener.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/config/LiveLogisticaRabbitConfig.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/clients/DonacionesClient.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/clients/IncentivosClient.java`
- `front-service/src/main/resources/application.properties` (keycloak, polling, verification)
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/config/KeycloakClientConfig.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/config/RateLimitFilter.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/config/RequestIdFilter.java`
- `front-service/src/main/java/ar/edu/utn/frba/ddsi/front/config/RequestIdInterceptor.java`

---

## Parte 5 — Observabilidad y monitoreo

# Observabilidad y monitoreo — guía para el coloquio

Esta guía describe el stack de observabilidad self-hosted del TP: Prometheus, Alertmanager, Grafana, Loki, Tempo y node-exporter. También cubre las alertas, dashboards, provisioning y criterios operativos.

---

## 1. Qué hace y qué no hace

**Hace:**

- Levantar un stack completo con `docker compose --profile observability up -d --build`.
- Recolectar métricas de los 5 servicios Spring (`spring-services`), `envoy-grpc-proxy`, `node-exporter`, `n8n` y la VM `infra-2`.
- Exponer Prometheus en `127.0.0.1:9090`, Alertmanager en `127.0.0.1:9093`, Grafana en `127.0.0.1:3000`, Loki en `127.0.0.1:3100`, Tempo en `127.0.0.1:3200`.
- Provisionar datasources y dashboards en Grafana desde el repositorio (`deploy/observability/grafana/provisioning`).
- Recolectar logs de contenedores Docker mediante Alloy y empujarlos a Loki con labels (`host`, `container`, `servicio`, `nivel`) y `request_id` como structured metadata.
- Almacenar trazas Zipkin en Tempo (recibe en formato Zipkin) y visualizarlas en Grafana junto con exemplars de Prometheus.
- Definir reglas de alerta en `deploy/observability/prometheus/alerts.yml` y enrutarlas por Alertmanager a `notificaciones-service` (webhook) y a un servicio externo de heartbeats (Watchdog).
- Incluir dashboards "TPA - Vista general", "TPA - Métricas de negocio" y "TPA - Trazas".

**No hace:**

- No envía mails directamente: Alertmanager no tiene SMTP configurado; el mail lo envía `notificaciones-service → n8n → proveedor de correo`.
- No garantiza la entrega de alertas si `notificaciones-service` o `n8n` caen: es un punto ciego cubierto por el Watchdog (P1).
- No monitorea MySQL ni RabbitMQ self-hosted en el repo: MySQL está pendiente de `mysqld-exporter` y RabbitMQ usa un exporter externo en la VM de Oracle (CloudAMQP).
- No reemplaza el monitoreo humano: las alertas son una red de seguridad, no un sustituto de las revisiones periódicas.

---

## 2. Levantamiento y configuración

### Levantar el stack

```bash
docker compose --profile observability up -d --build
```

### Servicios y URLs locales

| Servicio | URL local | Notas |
|---|---|---|
| Grafana | http://localhost:3000 | SSO "DonaTrack" (OIDC Keycloak, solo `ADMIN`); queda el admin local `admin/admin` como fallback |
| Prometheus | http://localhost:9090 | Scrapeo de targets; solo loopback (127.0.0.1:9090) |
| Alertmanager | http://localhost:9093 | Recepción de alertas; webhook a notificaciones-service |
| Tempo | http://localhost:3200 | API de trazas; las vistas en Grafana |
| Loki | http://localhost:3100 | Query de logs por LokiQL |

### Variables de entorno relevantes (raíz `.env`)

- `WATCHDOG_URL`: URL de heartbeat para el circuito de seguridad (Healthchecks.io, Cronitor, o el `watchdog-sink` interno). Default: `http://127.0.0.1:9/heartbeat` (puerto cerrado, Alertmanager arranca pero el Watchdog no tiene a donde mandar).
- `LOKI_URL`: URL del push de Loki (`http://10.0.0.83:3100/loki/api/v1/push` para vm1, o `https://loki.144.33.2.80.nip.io/loki/api/v1/push` para Azure).
- `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_USER`, `MYSQL_PASSWORD`: para las datasources de MySQL en Grafana.
- `MYSQL_HOST_DONACIONES`, `MYSQL_DATABASE_DONACIONES`, `MYSQL_DATABASE_INCENTIVOS`: host de la base de donaciones y nombres de ambas bases; Grafana los recibe como variables de entorno del contenedor.

### Alloy (recolección de logs)

Dos perfiles de Alloy están versionados en el repo:

1. **`deploy/alloy/agent.alloy`**: para hosts que no tienen el stack de observabilidad (vm1, Azure). Recolecta logs de Docker y los empuja a Loki. Parametrizado por `LOKI_URL` y `HOST`.
2. **`deploy/observability/alloy/agent.alloy`**: el que se usa en el stack de observabilidad. Igual estructura, pero con `loki.write.default.endpoint.url = "http://loki:3100/loki/api/v1/push"` y labels `job=docker`, `host=infra1`.

Ambos relean contenedores Docker via `discovery.docker` y etiquetan los logs con `job`, `servicio` y `nivel`. El `request_id` viaja como `structured_metadata` (nunca como label por cardinalidad ilimitada).

---

## 3. Alertas

### Reglas en `deploy/observability/prometheus/alerts.yml`

Las reglas se dividen en 4 groups:

#### Group: `tpa-disponibilidad`

| Alert | Condición | For | Severidad | Equipo |
|---|---|---|---|---|
| `ServicioCaido` | `up{job="spring-services", application!=""} == 0` | 10m | critical | infra |
| `Errores5xx` | proporción de 5xx sobre el total de requests `> 0.05` (5%) | 5m | warning | app |
| `LatenciaP95Alta` | p95 de requests business > 2s (excluye /actuator) | 10m | warning | app |

#### Group: `tpa-aplicacion`

| Alert | Condición | For | Severidad | Equipo |
|---|---|---|---|---|
| `HeapJvmAlto` | heap usado > 85% durante 10m | 10m | warning | app |
| `HikariPoolAgotado` | conexiones pending > 0 o timeouts > 0 en 5m | 5m | warning | app |
| `SinMetricas` | absent up spring-services | 5m | critical | infra |

#### Group: `tpa-infra`

| Alert | Condición | For | Severidad | Equipo |
|---|---|---|---|---|
| `DiscoBajo` | espacio root < 15% durante 10m | 10m | critical | infra |

#### Group: `tpa-watchdog`

| Alert | Condición | For | Severidad | Equipo |
|---|---|---|---|---|
| `Watchdog` | `vector(1)` (siempre firing) | — | none | infra |

### Ruteo en Alertmanager (`deploy/observability/alertmanager/alertmanager.yml`)

- **Todas las alertas** (app e infra) → receiver `app-webhook`: `POST /api/notificaciones/alerta`.
  - Ese endpoint arma una notificación, la persiste y la publica en Rabbit; el envío real lo hace n8n.
  - Queda en historial y usa los reintentos/DLQ existentes.
- **Watchdog** → receiver `watchdog`: webhook con `url_file: /tmp/watchdog_url`. Va directo, **no pasa por notificaciones/n8n** (por diseño: si Prometheus/Alertmanager se caen, el heartbeat debe seguir llegando por su canal independiente).
- **Inhibición:** si `ServicioCaido` está activo, inhiben `Errores5xx`, `LatenciaP95Alta`, `HeapJvmAlto` y `HikariPoolAgotado` para el mismo `application` (evitan ruido cuando el servicio no responde).

### Punto ciego documentado

> Si `notificaciones-service` o `n8n` están caídos, las alertas de infraestructura tampoco salen.
> El Watchdog cubre que Prometheus y Alertmanager sigan vivos, pero no la caída de notificaciones/n8n.
> Para eso haría falta un segundo heartbeat que salga de ese canal, o monitorear el servicio por fuera.

### Destinatarios

- En `notificaciones-service/.env`: `ALERTAS_EMAILS=admin1@dominio.com,admin2@dominio.com`.
- Sin esa variable, el webhook responde 202 pero no encola nada (queda warning).
- El mail lo manda n8n, no el servicio.

### Deduplicación

- Clave de notificación: `alerta:<fingerprint>:<status>:<startsAt>`.
- Un mismo episodio genera un solo mail por admin aunque Alertmanager repita el webhook.
- Si la alerta se resuelve y vuelve a dispararse, `startsAt` cambia y se notifica de nuevo.

### Alertas creadas desde Grafana

- Las reglas creadas desde la UI de Grafana no pasan por Alertmanager: Grafana las evalúa y notifica por su propia cuenta.
- El provisioning del repo las cablea al **mismo circuito** que las de Prometheus (mismo webhook, mismo dedup, mismos destinatarios).
- **No usar** el contact point **Email** de Grafana: no hay SMTP configurado y no llega a nada.
- El provisioning de políticas **reemplaza el árbol editado a mano** en la UI: si se cambia la política desde Grafana, se pierde al reiniciar/reprovisionar.

---

## 4. Dashboards en Grafana

### Provisioning

Las datasources y dashboards se definen en `deploy/observability/grafana/provisioning/` y se cargan al iniciar Grafana (volumen ro `/etc/grafana/provisioning`).

**Datasources provisonadas:**

| UID | Nombre | Tipo | URL |
|---|---|---|---|
| `prometheus` | Prometheus | prometheus | http://10.0.0.83:9090 |
| `tempo` | Tempo | tempo | http://10.0.0.83:3200 |
| `loki` | Loki | loki | http://10.0.0.83:3100 |
| `alertmanager` | Alertmanager | alertmanager | http://10.0.0.83:9093 |
| `mysql-donaciones` | MySQL Donaciones | mysql | `${MYSQL_HOST_DONACIONES}:${MYSQL_PORT}` |
| `mysql-incentivos` | MySQL Incentivos | mysql | `${MYSQL_HOST}:${MYSQL_PORT}` |

**Dashboards provisonados:**

| Nombre | Descripción |
|---|---|
| `TPA - Vista general` | Servicios, requests, 5xx, latencia, logs y alertas activas. |
| `TPA - Métricas de negocio` | Contadores de dominio (donaciones creadas, entregas, notificaciones, outbox n8n, misiones/categorías) y totales SQL. |
| `TPA - Trazas` | Últimas trazas por servicio, p95 por hop, p95 servidor con exemplars. Los exemplars de las métricas abren la traza; el link `traceId` de los logs también abre en Tempo. |

### Dashboard "TPA - Métricas de negocio"

Combina métricas de Micrometer (Prometheus) con paneles SQL contra las datasources MySQL. Los paneles SQL versionados son:

- **Donaciones totales:** `SELECT COUNT(*) AS value FROM donacion`
- **Donantes registrados:** `SELECT COUNT(*) AS value FROM donante`
- **Perfiles de incentivos:** `SELECT COUNT(*) AS value FROM perfil`
- **Insignias otorgadas:** `SELECT COUNT(*) AS value FROM insignia_obtenida`
- **Personas por tipo:** `SELECT 'Humana' AS tipo, COUNT(*) AS total FROM humana UNION ALL SELECT 'Jurídica' AS tipo, COUNT(*) AS total FROM juridica`

El resto de los paneles (donaciones creadas, entregas, notificaciones, outbox n8n, misiones/categorías) sale de los contadores `tpa.*` de Prometheus. Las queries están en `deploy/observability/grafana/dashboards/metricas-negocio.json`; la conexión MySQL se configura en la datasource, no en cada panel.

---

## 5. Logs (Loki y Alloy)

### Formato de línea

```
INFO  [donaciones-service] [<request_id>] [ctx] [trace/span] mensaje clave=valor ...
```

- `servicio`: label que identifica el servicio Spring.
- `nivel`: ERROR, WARN, INFO, DEBUG, TRACE.
- `request_id`: structured metadata (no label, por cardinalidad ilimitada).
- `trace/span`: identificador de traza Zipkin/B3.

### Ejemplos en Grafana (Explore → Loki)

```logql
{servicio="donaciones"} |= "Recepción confirmada"
{servicio="logisticas"} |= "donacion=8f3c"
{host="vm1"} |= "Cuenta registrada"
{servicio="donaciones"} |= "Cambio de estado" |= "a=ENTREGADO"
```

### Consulta de traceId a Tempo

Los dashboards tienen un `derived field` en la datasource Loki que extrae el `traceId` del patrón `[traceId/spanId]` y lo convierte en link que abre la traza en Tempo:

```yaml
derivedFields:
  - name: traceId
    matcherRegex: '\[([0-9a-f]{32})/[0-9a-f]{16}\]'
    matcherType: regex
    url: "$${__value.raw}"
    datasourceUid: tempo
```

---

## 6. Trazas (Tempo y Zipkin)

- Los 5 servicios Spring y el frontend exponen trazas con `management.tracing.sampling.probability=1.0` y propagación `B3`.
- El endpoint de Zipkin es `http://tempo:9411/api/v2/spans` (configurado en `application.properties` como `management.zipkin.tracing.endpoint`).
- Tempo también sirve como API de trazas para Grafana (`http://localhost:3200`).
- Desde Grafana, se pueden abrir las últimas trazas por servicio, ver p95 por hop y linkear los exemplars de las métricas de Prometheus.

### Circuit breaker y resiliencia

- Si notificaciones-service o n8n caen, las alertas de infraestructura no salen (punto ciego).
- El Watchdog (vector(1)) es el heartbeat externo: si Prometheus o Alertmanager se caen, dejan de llegar heartbeats y el servicio externo avisa por su canal.
- No hay SMTP en Alertmanager: el único camino de mail es `notificaciones-service → n8n → proveedor de correo`.

---

## 7. Runbook de operaciones

### Reinicio de servicios Spring

```bash
# Desde la raíz del repo (overlay local)
./deploy/local/up.sh          # levanta todo el stack menos observability
# o por servicio individual:
mvn spring-boot:run -pl donaciones-service
```

### Reinicio de infraestructura (VM `infra-2`)

```bash
ssh infra-2
cd <directorio-del-compose-de-infra>
docker compose restart n8n       # o keycloak | mysql
```

**Blast radius:**

- **n8n**: dejan de salir mails de alertas y avisos. Alertmanager sigue firing y notificaciones-service responde 202: las notificaciones quedan `PENDIENTE` y el reintento las republica cuando n8n vuelve.
- **Keycloak**: nadie puede loguearse ni registrarse mientras esté caído; sesiones existentes del front siguen hasta expirar.
- **MySQL**: devuelven 500 y el front degrada (listados pueden quedar vacíos). Reiniciar en ventana sin demo.
- **RabbitMQ (CloudAMQP)**: si el broker externo falla, se frenan entregas y outboxes; al volver, los reintentos programados retoman lo pendiente.

### Reinicio del stack de observabilidad

```bash
docker compose --profile observability up -d --build
```

- Si se cambia `WATCHDOG_URL`, hay que recrear Alertmanager para que lea la nueva URL (el entrypoint escribe `/tmp/watchdog_url`).
- Grafana tarda unos minutos en cargar los dashboards y datasources provisonados.

### Verificar que está todo OK

```bash
# Health checks
curl http://localhost:8080/actuator/health/readiness   # front-service
curl http://localhost:8084/actuator/health/readiness   # donaciones-service
curl http://localhost:9090/api/v1/targets               # Prometheus targets
curl http://localhost:3000/api/user                     # Grafana (puede redirect a Keycloak)

# Alertas activas
# En Grafana → Alerting → "Alertas activas" (excluye Watchdog)

# Logs en Loki
# Explore → LokiQL: {servicio="donaciones"} |= "Inicio de ruta"

# Tracas en Tempo
# Grafana → Dashboards → TPA - Trazas → última traza por servicio
```

---

## 8. Decisiones que conviene defender

**1. ¿Por qué no hay SMTP en Alertmanager?**
Por diseño: el stack asume que el envío de mails lo hace `notificaciones-service → n8n`. Esto permite centralizar la lógica de reintentos, DLQ, dedup y historial en el servicio de notificaciones, y delegar el envío real a n8n (que puede usar el proveedor de correo de la organización). Si hubiera SMTP directo, perderíamos el historial y los reintentos consistentes.

**2. ¿Por qué el Watchdog no pasa por notificaciones/n8n?**
Porque si Prometheus o Alertmanager se caen, el canal de notificaciones también está caído. El Watchdog es una red de seguridad independiente: su heartbeat debe seguir llegando por un canal externo (Healthchecks.io, Cronitor, o el `watchdog-sink` interno) para que un servicio externo sepa que el sistema dejó de responder. Si pasaba por n8n, no cumpliría su función de detección de fallos graves.

**3. ¿Por qué las alertas de Grafana usan el mismo webhook que las de Prometheus?**
Para evitar doble notificación: las reglas de `prometheus/alerts.yml` van por Alertmanager → webhook, y las reglas creadas desde Grafana UI también van al mismo webhook. El dedup (`alerta:<fingerprint>:<status>:<startsAt>`) y los destinatarios (`ALERTAS_EMAILS`) son compartidos, así que un mismo episodio genera un solo mail a pesar de que vengan por caminos diferentes.

**4. ¿Por qué MySQL y RabbitMQ están "pendientes" en el repo?**
MySQL requiere levantar `mysqld-exporter` con un usuario de solo lectura (`exporter` con `PROCESS, REPLICATION CLIENT, SELECT`). RabbitMQ en el repo usa CloudAMQP (AMQPS 5671); el free shared no expone `/metrics` ni el plugin `rabbitmq_prometheus`. El exporter externo en la VM de Oracle (puerto `9419`) es la forma actual de exponer métricas de colas y consumers. Si en el futuro se self-hostea Rabbit, se podría habilitar el plugin nativo (`rabbitmq_plugins enable rabbitmq_prometheus`) y apuntar a `:15692`.

**5. ¿Por qué el perfil de Alloy en el stack usa `host=infra1` y no `vm1` o `azure`?**
El `HOST` label se pasa por variable de entorno (`HOST: ${HOST:-infra1}`) y distingue el origen de los logs. En el stack de observabilidad (local), el host es `infra1`. En vm1 se sobreescribe con `HOST=vm1`, y en Azure con `HOST=azure`. Esto permite filtrar logs por origen en los dashboards de Grafana.

**6. ¿Por qué el dashboard "TPA - Trazas" usa exemplars y no solo el traceId?**
Los exemplars de Prometheus son el enlace directo desde una métrica (p. ej. `http_server_requests_seconds_count`) a la traza asociada en Tempo. Esto permite al operador ir desde "está lento este endpoint" hasta la traza específica que causó la lentitud, sin necesidad de copiar y pegar IDs manuales.

**7. ¿Por qué el grupo de alertas `tpa-watchdog` tiene severidad `none`?**
Para que no aparezca como alerta activa en los paneles. El Watchdog siempre está firing (`vector(1)`) y su propósito es ser el heartbeat externo; su estado `none` indica que no es una alerta de error, sino un circuito de seguridad. El panel "Alertas activas" está configurado para excluirla.

**8. ¿Por qué el provisioning de Grafana "reemplaza el árbol editado a mano" en la UI?**
Los archivos en `deploy/observability/grafana/provisioning/` se montan sobre el contenedor Grafana con modo `ro`. Cuando Grafana se inicia o recarga, lee esa configuración y **sobreescribe** cualquier regla o política que se haya creado manualmente desde la interfaz. Para cambiar reglas, hay que modificar los archivos YAML del repo y recrear el contenedor.

**9. ¿Por qué el retention de Prometheus es 15 días y no más?**
Configurado con `--storage.tsdb.retention.time=15d` en `docker-compose.yml`. Es un compromiso entre cuánto historial conservar y el tamaño de la base de datos TSDB (2GB max con `--storage.tsdb.retention.size=2GB`). 15 días es suficiente para detectar patrones de fin de semana, picos de operación y correlacionar con eventos de despliegue.

**10. ¿Por qué el frontend consume eventos de logística por una cola no durable?**

Porque las invalidaciones de SSE son volátiles por diseño: si el navegador se cierra o la conexión se corta, el front recupera el estado con el polling de respaldo cada 30 s (o recargando la vista), que vuelve a leer las APIs autenticadas. No es crítico perder un par de avisos de "cambió algo". El modelo no durable + autoDelete evita que una cola sin consumidores acumule memoria. El registro durable de los eventos vive en logística (`evento_logistica`, MongoDB) y se puede consultar por `GET /api/eventos?desdeId=N` para reconstruir lo perdido; el front no depende de esa colección para dibujar la vista.

---

## 9. Cómo demostrarlo

```bash
# Levantar stack de observabilidad
docker compose --profile observability up -d --build

# Esperar a que los servicios levanten (1-2 minutos)

# Ver dashboards en Grafana
# 1. Ir a http://localhost:3000 (user: admin, password: admin)
# 2. Loguearse con Keycloak (SSO "DonaTrack", solo admin entra)
# 3. Ver los 3 dashboards: Vista general, Métricas de negocio, Trazas

# Ver alertas activas
# En Grafana → Alerting → "Alertas activas"
# Deberían verse Errores5xx, LatenciaP95Alta, HeapJvmAlto, etc.
# El Watchdog debería estar excluido (no contar como alerta activa)

# Consultar metrics en Prometheus
# http://localhost:9090/metrics
# Buscar: tpa.donaciones.creadas, tpa.misiones.completadas,
# tpa.http.rate_limit.rejected, up{job="spring-services"}

# Queryar logs en Loki
# http://localhost:3100/loki/api/v1/query?query={servicio="donaciones"}

# Ver trazas en Tempo
# En el dashboard "TPA - Trazas" de Grafana,
# o directamente en http://localhost:3200/api/traces?service=donaciones

# Ver configuración de alertas
# cat deploy/observability/prometheus/alerts.yml
# cat deploy/observability/alertmanager/alertmanager.yml

# Flujo completo:
# 1. docker compose --profile observability up -d --build
# 2. Abrir Grafana http://localhost:3000 y loguearse
# 3. Ver dashboards provisionados (3 dashboards)
# 4. Ver alertas y su ruteo (Alertmanager → webhook → notificaciones-service → n8n)
# 5. Ver logs con request_id y structured metadata (Loki)
# 6. Ver trazas con exemplars (Tempo + Grafana)
# 7. Probar alerta: generar tráfico, ver que dispara regla en Prometheus
# 8. Ver que la alerta sale por webhook (checkear logs de notificaciones-service)
```

Fuentes en el código y configuración:

- `deploy/observability/README.md` — Descripción completa del stack, URLs, dashboards, alertas.
- `deploy/observability/prometheus/prometheus.yml` — Scrape configs, jobs, relabeling.
- `deploy/observability/prometheus/alerts.yml` — Reglas de alerta (disponibilidad, aplicación, infra, watchdog).
- `deploy/observability/alertmanager/alertmanager.yml` — Ruteo, receivers, inhibit rules.
- `deploy/observability/grafana/provisioning/datasources/` — Datasources (prometheus, loki, tempo, alertmanager, mysql).
- `deploy/observability/grafana/provisioning/dashboards/` — Provider `tpa` que carga los JSON de `/var/lib/grafana/dashboards` (montado desde `deploy/observability/grafana/dashboards/`: `overview.json`, `metricas-negocio.json`, `trazas.json`).
- `deploy/observability/grafana/provisioning/alerting/` — Contact points y policies.
- `deploy/observability/alloy/agent.alloy` — Configuración de recolección de logs.
- `deploy/alloy/agent.alloy` — Perfil para hosts externos (vm1, Azure).
- `deploy/observability/loki/loki.yml` — Configuración de Loki.
- `deploy/observability/tempo/tempo.yml` — Configuración de Tempo.
- `docker-compose.yml` — Services de observability, perfiles, dependencias.
- `notificaciones-service/src/main/resources/application.properties` — `management.tracing.*`, `ALERTAS_EMAILS`.
- `deploy/infra1/README.md` — Notas sobre la VM infra-1 y exporters.
- `deploy/vm1/README.md` — Notas sobre la VM vm1 y stack completo.
