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