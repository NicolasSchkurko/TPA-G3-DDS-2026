// ============================================================================
// DonaTrack - Servicio de Logistica (MongoDB)
// Estructura: colecciones e indices que usa Spring Data MongoDB.
//
// Ejecucion:
//   mongosh "mongodb://localhost:27017/logistica" < docs/sql/logistica-estructura.js
//   docker compose --env-file .env.local -f docker-compose.yml -f docker-compose-local.yml exec -T mongodb \
//       mongosh --quiet logistica < docs/sql/logistica-estructura.js
//
// ADVERTENCIA: elimina la base `logistica`. Pensado para entornos de prueba.
//
// Los @Id de las entidades embebidas se guardan como `_id` (asi los mapea
// Spring Data), por eso los indices usan paradas.items._id y
// camionAsignado.chofer._id.
// ============================================================================

const db = db.getSiblingDB("logistica");

db.dropDatabase();

// Colecciones de agregados y catalogos
db.createCollection("camiones");
db.createCollection("choferes");
db.createCollection("entidad_destino");
db.createCollection("ruta");
db.createCollection("item_entrega");
db.createCollection("evento_logistica");
db.createCollection("secuencias");
db.createCollection("configuracion");
db.createCollection("unidad_medida");
db.createCollection("direccion");
db.createCollection("ciudad");
db.createCollection("provincia");
db.createCollection("pais");

// Indices declarados con @CompoundIndex / @Indexed en las entidades
db.ruta.createIndex(
  { "paradas.items._id": 1 },
  { name: "idx_ruta_paradas_items_id" }
);
db.ruta.createIndex(
  { "camionAsignado.chofer._id": 1, "estado": 1 },
  { name: "idx_ruta_chofer_estado" }
);
db.ruta.createIndex(
  { "estado": 1 },
  { name: "idx_ruta_estado" }
);

db.item_entrega.createIndex(
  { "estado": 1 },
  { name: "estado" }
);

// EventoLogistica: buffer de polling con TTL de 30 dias (2.592.000 s)
db.evento_logistica.createIndex(
  { "fecha": 1 },
  { name: "fecha", expireAfterSeconds: 2592000 }
);

print("Estructura de logistica creada.");
printjson(db.getCollectionNames().sort());
