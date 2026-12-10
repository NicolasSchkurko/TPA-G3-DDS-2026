# Scripts de base de datos

Scripts de **estructura** y **datos de prueba** por servicio, para el modelo de
persistencia políglota del TP:

| Servicio | Motor | Estructura | Datos |
|---|---|---|---|
| Donaciones | MySQL | `donaciones-estructura.sql` | `donaciones-datos-prueba.sql` |
| Incentivos | MySQL | `incentivos-estructura.sql` | `incentivos-datos-prueba.sql` |
| Notificaciones | MySQL | `notificaciones-estructura.sql` | `notificaciones-datos-prueba.sql` |
| Logística | MongoDB | `logistica-estructura.js` | `logistica-datos-prueba.js` |

## Advertencia

En runtime el dueño del esquema sigue siendo **Hibernate** (`ddl-auto=update`) y
**Spring Data MongoDB** (creación implícita de colecciones e índices). Estos
scripts son material de documentación y entregable (Entrega 5): reproducen el
esquema esperado y permiten levantar datos de demostración sin pasar por la UI.

No los agregues a `docker-entrypoint-initdb.d`: si MySQL ejecuta el DDL antes de
que arranquen los servicios, Hibernate igualmente intentará actualizar el
esquema. Están pensados para ejecutarse a mano.

## Ejecución local

Con el stack de `docker-compose-local.yml` levantado:

```bash
# MySQL (root local: root / root)
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mysql \
    mysql -uroot -proot < docs/sql/donaciones-estructura.sql
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mysql \
    mysql -uroot -proot < docs/sql/donaciones-datos-prueba.sql

docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mysql \
    mysql -uroot -proot < docs/sql/incentivos-estructura.sql
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mysql \
    mysql -uroot -proot < docs/sql/incentivos-datos-prueba.sql

docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mysql \
    mysql -uroot -proot < docs/sql/notificaciones-estructura.sql
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mysql \
    mysql -uroot -proot < docs/sql/notificaciones-datos-prueba.sql

# MongoDB
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mongodb \
    mongosh --quiet logistica < docs/sql/logistica-estructura.js
docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mongodb \
    mongosh --quiet logistica < docs/sql/logistica-datos-prueba.js
```

Contra una instalación local de MySQL/Mongo, reemplazá el `docker compose ...`
por el cliente correspondiente (`mysql -uroot -p`, `mongosh ...`).

## Datos de prueba

Los ejemplos siguen el enunciado para que se reconozcan en la defensa:

- **Arcos Plateados S.A.** (persona jurídica) dona muebles usados de una mudanza
  y una carga de alimentos.
- **Escuela Rural N°10**: necesidad extraordinaria de 30 sillas y 30 bancos tras
  una inundación.
- **Comedor Escobar Sonrisas**: necesidades recurrentes de fideos y arroz.
- **Ana Pérez** (persona humana) dona arroz y tiene perfil, insignia y ranking.
- Donaciones en todos los estados relevantes (`EN_DEPOSITO`, `ASIGNADO`,
  `LISTA_PARA_ENTREGAR`, `EN_TRASLADO`, `ENTREGADO`, `ENTREGA_FALLIDA`,
  `VENCIDO`), una entrega fallida con la justificación “Tocamos timbre pero
  nadie respondió”, notificaciones en todos los estados y una ruta finalizada
  más una en curso.

Los UUID están fijados y se repiten entre bases para poder cruzar los datos:

| Entidad | UUID |
|---|---|
| Donante Ana Pérez | `d0000000-0000-4000-8000-000000000001` |
| Donante Arcos Plateados | `d0000000-0000-4000-8000-000000000002` |
| Entidad Escuela Rural N°10 | `e0000000-0000-4000-8000-000000000001` |
| Entidad Comedor Escobar | `e0000000-0000-4000-8000-000000000002` |
| Donación sillas entregada | `d2000000-0000-4000-8000-000000000001` |
| Donación fideos en traslado | `d2000000-0000-4000-8000-000000000003` |
| Donación arroz entregada | `d2000000-0000-4000-8000-000000000007` |

## Validación realizada

Los scripts se probaron contra MySQL 8.0 y MongoDB 7 reales:

- Los tres esquemas MySQL arrancan los servicios con
  `spring.jpa.hibernate.ddl-auto=validate` sin errores de validación.
- El seed de logística se leyó desde el servicio de logística levantado contra
  MongoDB: `GET /api/camiones`, `/api/entregas`, `/api/rutas`,
  `/api/rutas/activas` y `/api/eventos` devuelven los documentos sembrados.

## Detalles de mapeo que conviene conocer

- **UUID en MySQL:** Hibernate 6 los persiste como `BINARY(16)` big-endian.
  Los seeds usan `UUID_TO_BIN('...')`, que produce el mismo orden de bytes.
- **UUID en MongoDB:** Spring Boot usa por defecto
  `UuidRepresentation.JAVA_LEGACY` (BinData subtype 3). El seed de logística
  genera los bytes con `legacyUuid(...)` y los inserta con `HexData(3, ...)`.
  No usar `UUID()` de mongosh (crea subtype 4) ni `BinData(3, "hex")` (mongosh
  interpreta el segundo argumento como base64 y genera 24 bytes).
- **Enums en MySQL:** Hibernate 6 usa el `ENUM` nativo del dialecto MySQL para
  `@Enumerated(EnumType.STRING)`. La única excepción es `donacion.estado`,
  declarada con `columnDefinition = "varchar(32)"`.
- **`YearMonth` en incentivos:** Hibernate 6.4 no tiene un `JavaType` nativo
  para `java.time.YearMonth`. Lo trata como `Serializable` y lo guarda como
  `VARBINARY`. Por eso `ranking_mensual.periodo` es `VARBINARY(255)` y el seed
  inserta los bytes serializados de `YearMonth.of(2026, 11)`. Si en el futuro se
  agrega un `AttributeConverter` a `DATE`, hay que actualizar ambos scripts.
- **Herencia:** `persona` → `humana`/`juridica`, `medio_de_contacto` →
  `mail`/`telefono`/`whatsapp`, `bien` → `bien_con_estado`/`bien_perecedero`,
  `necesidad` → `necesidad_recurrente`/`necesidad_extraordinaria` usan
  `JOINED`; `operacion` usa `SINGLE_TABLE` con columna `dtype`.
- **Soft delete:** `donante.activo`, `entidad_beneficiaria.activa` y
  `perfil.activo` permiten dar de baja sin romper claves foráneas.
- **Outbox:** `publicacion_pendiente`, `notificacion_incentivos_pendiente`,
  `notificacion_pendiente` y `publicacion_pendiente_n8n` tienen índices sobre
  `(proximo_intento, lease_hasta)` para el job de reintentos.
