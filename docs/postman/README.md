# Colecciones Postman

- `DonaTrack - Flujo demo con datos fijos.postman_collection.json`: smoke
  idempotente; crea lo mínimo si falta y recorre donación → asignación → ruta →
  ENTREGADO.
- `DonaTrack - Flujo demo.postman_collection.json`: el mismo flujo con datos
  random.
- `ciclo-completo.postman_collection.json`: flujo de punta a punta (requiere el
  CSV de donantes y los webhooks de n8n).
- `servicio *.postman_collection.json`: referencia de la API de cada servicio.
- `n8n-webhooks.postman_collection.json`: pruebas directas de los webhooks.

## Correr en local con las ACL

Las colecciones usan `localhost:808x`. Con el endurecimiento actual, los
servicios aceptan solo `127.0.0.1` y hostnames internos. En Docker Desktop, un
request desde el host al puerto publicado llega con la IP del gateway de Docker
y recibe **403**.

Opciones:

1. **Recomendada**: correr Newman dentro del namespace de red del front.
   - Adaptar las URLs a los nombres de servicio:
     `http://localhost:8084` → `http://donaciones-service:8084`, etc.
     (también los valores de las variables de la colección).
   - Ejemplo:
     ```bash
     docker run --rm --network container:tpa-g3-dds-2026-front-service-1 \
       -v "$PWD/.tmp-collection.json:/collection.json:ro" \
       postman/newman run /collection.json \
       --folder "01 Donacion y asignacion" \
       --folder "02 Entrega y progreso"
     ```
     Ajustá el nombre del contenedor del front si tu compose usa otro.
2. Ejecutar el request desde un contenedor de la red del compose (por ejemplo,
   `docker exec` al front).
3. **No** agregar el rango Docker a `IPS_INTERNAS` para "hacerlo andar": eso
   revierte el endurecimiento.

Los flujos demo ya incluyen los pasos `EN_CAMINO` → `RECIBIDA` → `ENTREGADA`,
el body dinámico del callback de rutas y la creación de admin idempotente
(acepta 400/409 si ya existe).

Las altas directas a `POST /api/donaciones/formulario` de las colecciones demo
mandan `"origen": "ADMIN"` para que la donación nazca en `EN_DEPOSITO` y el
matchmaking la tome. Sin `origen` (o con cualquier valor distinto de `ADMIN`)
la donación nace en `PENDIENTE_INGRESO` y requiere que un admin confirme el
ingreso.
