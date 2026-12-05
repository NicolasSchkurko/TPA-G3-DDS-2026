# Keycloak en desarrollo

El Compose raÃ­z levanta Keycloak en `http://localhost:8180` y crea el realm `ddsi` a partir de `deploy/docker/keycloak/realm-ddsi.json`. El realm tiene roles `ADMIN`, `DONANTE`, `CHOFER` y `ENTIDAD`; esos roles se incluyen en el ID token para que Spring Security los convierta en autoridades `ROLE_*`.

## Inicio

Desde la raÃ­z del repositorio:

```powershell
docker compose up -d --build
```

Abrir `https://localhost` y seleccionar **Ingresar** para pasar por Caddy y su rate limiting. `http://localhost:8080` queda disponible solo en loopback para diagnostico y omite el limite del proxy. La autenticaciÃ³n continÃºa en Keycloak. La consola de administraciÃ³n estÃ¡ en `http://localhost:8180/admin`.

## Cuentas locales de demostraciÃ³n

| Usuario | ContraseÃ±a | Rol |
|---|---|---|
| `admin` | `admin123` | `ADMIN` |
| `donante` | `donante123` | `DONANTE` |
| `chofer` | `chofer123` | `CHOFER` |
| `entidad` | `entidad123` | `ENTIDAD` |

La cuenta de consola inicial es `admin` / `admin-local-only`. Son credenciales locales de demostraciÃ³n; cambiarlas antes de cualquier entorno compartido. El realm y sus cuentas persisten en el volumen `keycloak-data`; el archivo de importaciÃ³n se aplica cuando ese realm todavÃ­a no existe.

## Alcance actual

- El front inicia y cierra sesiÃ³n con OpenID Connect usando Keycloak.
- Spring Security convierte roles del realm en `ROLE_ADMIN`, `ROLE_DONANTE`, `ROLE_CHOFER` y `ROLE_ENTIDAD`, redirige al inicio del perfil y protege las rutas del front.
- Las pantallas de donante, chofer y entidad son el punto de entrada visual. Las cuentas de demostraciÃ³n todavÃ­a no estÃ¡n asociadas a registros concretos de las bases de Donaciones o LogÃ­stica.
- El front es el Ãºnico que valida roles con Keycloak. Incentivos, Donaciones, LogÃ­stica y Notificaciones no dependen de Keycloak: reciben llamadas del front o de otros servicios y las limitan con ACL de red (`IPS_INTERNAS` + `SERVICIOS_INTERNOS`).

## Registro web

El formulario crea la cuenta y asigna el rol en Keycloak, y luego crea el perfil en Donaciones. El cliente confidencial `front-registration` se usa solo desde `front-service`; su cuenta de servicio necesita los roles `manage-users` y `view-realm` del cliente `realm-management`.

Keycloak 26.8 requiere ademÃ¡s incluir la audiencia del Admin API en el token. Por eso `front-registration` tiene el client scope `kc-admin-api` como scope predeterminado. La configuraciÃ³n inicial estÃ¡ en `deploy/docker/keycloak/realm-ddsi.json`.

> Keycloak importa el archivo solo cuando todavÃ­a no existe el realm `ddsi`. En un volumen existente, los cambios del JSON no se aplican al reiniciar. En ese caso, configurar `front-registration` en la consola del realm: habilitar autenticaciÃ³n de cliente y Service Accounts, asignar `manage-users` y `view-realm` desde Service account roles â†’ `realm-management`, y agregar `kc-admin-api` como client scope predeterminado. `front-service` necesita `roles` entre sus client scopes predeterminados para que el ID token traiga los roles que usa el propio front.

El formulario pÃºblico permite registrarse como donante o entidad beneficiaria. La opciÃ³n de administrador solo aparece para una sesiÃ³n con `ROLE_ADMIN`; el front es quien exige ese rol y usa el `sub` de Keycloak como `id` del `Administrador`. El primer administrador es la cuenta `admin` del realm; a partir de ahÃ­, un administrador autenticado puede crear otros desde el formulario o desde `POST /api/admins` enviando el `sub` de Keycloak en `id`. Las cuentas de chofer deben ser creadas por una persona administradora.

## Theme DonaTrack

El theme propio estÃ¡ en `deploy/docker/keycloak/themes/donatrack/` y se monta read-only en el contenedor:

- `login/`: login, registro, recuperaciÃ³n, OTP y errores.
- `account/`: account console.
- `admin/`: branding del admin console.
- `email/`: wrapper HTML de emails transaccionales.

Keycloak 26 lo carga por los defaults `KC_SPI_THEME_DEFAULT_LOGIN`, `KC_SPI_THEME_DEFAULT_ACCOUNT`, `KC_SPI_THEME_DEFAULT_EMAIL` y `KC_SPI_THEME_DEFAULT_ADMIN` definidos en `docker-compose.yml`.

En un volumen `keycloak-data` ya existente, el `loginTheme`/`displayName` del JSON no se reimporta. El tema por defecto se aplica al reiniciar Keycloak; si el realm tiene un theme explÃ­cito, hay que cambiarlo desde la consola de administraciÃ³n. No hace falta borrar el volumen.


## Front detras de Caddy en local

Para probar el callback OAuth por HTTPS, iniciar el stack con los archivos base y local. Caddy ya forma parte de `docker-compose.yml` y publica `https://localhost`; el realm importado incluye callbacks local HTTP y HTTPS.

Si el volumen keycloak-data ya existia, el importador no vuelve a aplicar el JSON. En ese caso, agregar https://localhost/login/oauth2/code/keycloak y https://localhost/* a Valid Redirect URIs, https://localhost a Web Origins, y https://localhost/ a Valid Post Logout Redirect URIs del cliente front-service en la consola del realm.
