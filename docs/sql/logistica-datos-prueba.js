// ============================================================================
// DonaTrack - Servicio de Logistica (MongoDB)
// Datos de prueba: flota, entidades destino, entregas, rutas y trazabilidad.
//
// Ejecutar DESPUES de logistica-estructura.js.
//
//   mongosh "mongodb://localhost:27017/logistica" < docs/sql/logistica-datos-prueba.js
//
// Los UUID se guardan como BinData subtype 3 (JAVA_LEGACY), que es el formato
// por defecto de Spring Boot (spring.data.mongodb.uuid-representation).
// Los _id de las donaciones coinciden con donaciones_db.
// ============================================================================

const db = db.getSiblingDB("logistica");
const L = (n) => NumberLong(n);

// UUID de Java (string) -> BinData subtype 3 (JAVA_LEGACY: cada mitad en LE)
function legacyUuid(s) {
  const hex = s.replace(/-/g, "");
  const bytes = [];
  for (let i = 0; i < 16; i++) {
    bytes.push(hex.substring(i * 2, i * 2 + 2));
  }
  const out = bytes.slice(0, 8).reverse()
    .concat(bytes.slice(8, 16).reverse())
    .join("");
  return HexData(3, out);
}
const U = legacyUuid;

// ----------------------------------------------------------------------------
// Catalogos
// ----------------------------------------------------------------------------
const unidadUnidades = {
  _id: U("69632097-7293-3240-9480-cfe1a77006c8"), version: L(0),
  nombre: "Unidades", factor_peso_kg_por_unidad: 1.0,
  factor_volumen_m3_por_unidad: 0.01
};
const unidadKilogramos = {
  _id: U("09e4998d-1cce-3b9a-a0d0-a4e6f8cfe68e"), version: L(0),
  nombre: "Kilogramos", factor_peso_kg_por_unidad: 1.0,
  factor_volumen_m3_por_unidad: 0.001
};
const unidadLitros = {
  _id: U("691cfdb7-2fdd-39a2-9c74-37afb2428754"), version: L(0),
  nombre: "Litros", factor_peso_kg_por_unidad: 1.0,
  factor_volumen_m3_por_unidad: 0.001
};

db.unidad_medida.insertMany([unidadUnidades, unidadKilogramos, unidadLitros]);

const paisAr = { _id: "ar", version: L(0), nombre: "Argentina" };
const provBa = { _id: "ba", version: L(0), nombre: "Buenos Aires", pais: paisAr };
const ciudadCaba = {
  _id: "caba", version: L(0), nombre: "Ciudad Autónoma de Buenos Aires",
  provincia: provBa
};
const ciudadPilar = {
  _id: "pilar", version: L(0), nombre: "Pilar", provincia: provBa
};
const ciudadEscobar = {
  _id: "escobar", version: L(0), nombre: "Escobar", provincia: provBa
};

db.pais.insertOne(paisAr);
db.provincia.insertOne(provBa);
db.ciudad.insertMany([ciudadCaba, ciudadPilar, ciudadEscobar]);

const dirArcos = {
  _id: U("d1000000-0000-4000-8000-000000000001"), version: L(0),
  calle_1: "Av. Corrientes", calle_2: "Esmeralda", altura: 1234,
  sin_altura: false, piso: 0, departamento: null, ciudad: ciudadCaba,
  latitud: -34.6037, longitud: -58.3816
};
const dirEscuela = {
  _id: U("d1000000-0000-4000-8000-000000000002"), version: L(0),
  calle_1: "Ruta 8", calle_2: "Km 45", altura: null,
  sin_altura: true, piso: 0, departamento: null, ciudad: ciudadPilar,
  latitud: -34.4580, longitud: -58.9140
};
const dirComedor = {
  _id: U("d1000000-0000-4000-8000-000000000003"), version: L(0),
  calle_1: "Av. Escobar", calle_2: "Belgrano", altura: 500,
  sin_altura: false, piso: 0, departamento: null, ciudad: ciudadEscobar,
  latitud: -34.3480, longitud: -58.7930
};
const dirDeposito = {
  _id: U("d1000000-0000-4000-8000-000000000004"), version: L(0),
  calle_1: "Av. Medrano", calle_2: "Billinghurst", altura: 951,
  sin_altura: false, piso: 0, departamento: null, ciudad: ciudadCaba,
  latitud: -34.5980, longitud: -58.4200
};

db.direccion.insertMany([dirArcos, dirEscuela, dirComedor, dirDeposito]);

// ----------------------------------------------------------------------------
// Choferes y camiones
// ----------------------------------------------------------------------------
const choferJuan = {
  _id: U("c0000000-0000-4000-8000-000000000001"), version: L(0),
  nombre: "Juan Pérez", email: "juan.perez@donatrack.org",
  disponible: true, activo: true, fecha_baja: null
};
const choferMaria = {
  _id: U("c0000000-0000-4000-8000-000000000002"), version: L(0),
  nombre: "María López", email: "maria.lopez@donatrack.org",
  disponible: false, activo: true, fecha_baja: null
};

db.choferes.insertMany([choferJuan, choferMaria]);

const camionAB = {
  _id: "AB123CD", version: L(0),
  capacidad_volumen_m3: 12.0, altura_m: 2.2, capacidad_carga_kg: 1500.0,
  disponible: true, peso_ocupado_kg: 2.0, volumen_ocupado_m3: 0.02,
  ciudad_destino_actual: "Escobar", chofer: choferJuan
};
const camionAC = {
  _id: "AC456EF", version: L(0),
  capacidad_volumen_m3: 8.0, altura_m: 2.0, capacidad_carga_kg: 1000.0,
  disponible: false, peso_ocupado_kg: 130.0, volumen_ocupado_m3: 1.3,
  ciudad_destino_actual: "Escobar", chofer: choferMaria
};

db.camiones.insertMany([camionAB, camionAC]);

// ----------------------------------------------------------------------------
// Entidades beneficiarias (espejo de donaciones_db)
// ----------------------------------------------------------------------------
const entidadEscuela = {
  _id: U("e0000000-0000-4000-8000-000000000001"), version: L(0),
  direccionDestino: dirEscuela
};
const entidadComedor = {
  _id: U("e0000000-0000-4000-8000-000000000002"), version: L(0),
  direccionDestino: dirComedor
};

db.entidad_destino.insertMany([entidadEscuela, entidadComedor]);

// ----------------------------------------------------------------------------
// Entregas (una por donacion segmentada asignada)
// ----------------------------------------------------------------------------
const evento1002 = {
  _id: L(1002), version: L(0), tipo_evento: "RECEPCION_CONFIRMADA",
  fecha: ISODate("2026-11-15T10:30:00Z"),
  referencia_id: "d2000000-0000-4000-8000-000000000001",
  justificacion: "Recepción confirmada por la escuela", payload_json: null
};
const evento1003 = {
  _id: L(1003), version: L(0), tipo_evento: "ENTREGA_CONFIRMADA",
  fecha: ISODate("2026-11-20T12:00:00Z"),
  referencia_id: "d2000000-0000-4000-8000-000000000007",
  justificacion: "Recepción confirmada por el comedor", payload_json: null
};
const evento1004 = {
  _id: L(1004), version: L(0), tipo_evento: "ENTREGA_FALLIDA",
  fecha: ISODate("2026-12-09T09:30:00Z"),
  referencia_id: "d2000000-0000-4000-8000-000000000006",
  justificacion: "Tocamos timbre pero nadie respondió", payload_json: null
};

const item1 = {
  _id: U("d2000000-0000-4000-8000-000000000001"), version: L(0),
  cantidad: 30, unidad: unidadUnidades, estado: "ENTREGADA",
  fecha_cambio_estado: ISODate("2026-11-15T10:30:00Z"),
  foto_comprobante: null,
  foto_recepcion: "https://donatrack.local/uploads/sillas-escuela.jpg",
  entidadDestino: entidadEscuela, eventos: [evento1002]
};
const item2 = {
  _id: U("d2000000-0000-4000-8000-000000000002"), version: L(0),
  cantidad: 30, unidad: unidadUnidades, estado: "PENDIENTE",
  fecha_cambio_estado: ISODate("2026-12-10T06:00:00Z"),
  foto_comprobante: null, foto_recepcion: null,
  entidadDestino: entidadEscuela, eventos: []
};
const item3 = {
  _id: U("d2000000-0000-4000-8000-000000000003"), version: L(0),
  cantidad: 100, unidad: unidadUnidades, estado: "EN_CAMINO",
  fecha_cambio_estado: ISODate("2026-12-10T08:10:00Z"),
  foto_comprobante: null, foto_recepcion: null,
  entidadDestino: entidadComedor, eventos: []
};
const item6 = {
  _id: U("d2000000-0000-4000-8000-000000000006"), version: L(0),
  cantidad: 2, unidad: unidadUnidades, estado: "NO_RECIBIDA",
  fecha_cambio_estado: ISODate("2026-12-09T09:30:00Z"),
  foto_comprobante: null, foto_recepcion: null,
  entidadDestino: entidadComedor, eventos: [evento1004]
};
const item7 = {
  _id: U("d2000000-0000-4000-8000-000000000007"), version: L(0),
  cantidad: 10, unidad: unidadUnidades, estado: "ENTREGADA",
  fecha_cambio_estado: ISODate("2026-11-20T12:00:00Z"),
  foto_comprobante: null,
  foto_recepcion: "https://donatrack.local/uploads/arroz-comedor.jpg",
  entidadDestino: entidadComedor, eventos: [evento1003]
};

db.item_entrega.insertMany([item1, item2, item3, item6, item7]);

// ----------------------------------------------------------------------------
// Rutas
// ----------------------------------------------------------------------------
const ruta1 = {
  _id: U("1b000000-0000-4000-8000-000000000001"), version: L(0),
  camionAsignado: camionAB,
  fecha_programada: ISODate("2026-11-15T12:00:00Z"),
  estado: "FINALIZADA",
  url_seguimiento: "https://donatrack.local/seguimiento/ruta-1",
  paradas: [
    {
      _id: U("1c000000-0000-4000-8000-000000000001"), version: L(0),
      direccion: dirEscuela, entidadDestino: entidadEscuela,
      items: [item1]
    }
  ]
};

const ruta2 = {
  _id: U("1b000000-0000-4000-8000-000000000002"), version: L(0),
  camionAsignado: camionAC,
  fecha_programada: ISODate("2026-11-20T12:00:00Z"),
  estado: "FINALIZADA",
  url_seguimiento: "https://donatrack.local/seguimiento/ruta-2",
  paradas: [
    {
      _id: U("1c000000-0000-4000-8000-000000000002"), version: L(0),
      direccion: dirComedor, entidadDestino: entidadComedor,
      items: [item7]
    }
  ]
};

const ruta3 = {
  _id: U("1b000000-0000-4000-8000-000000000003"), version: L(0),
  camionAsignado: camionAB,
  fecha_programada: ISODate("2026-12-09T12:00:00Z"),
  estado: "FINALIZADA",
  url_seguimiento: "https://donatrack.local/seguimiento/ruta-3",
  paradas: [
    {
      _id: U("1c000000-0000-4000-8000-000000000003"), version: L(0),
      direccion: dirComedor, entidadDestino: entidadComedor,
      items: [item6]
    }
  ]
};

const ruta4 = {
  _id: U("1b000000-0000-4000-8000-000000000004"), version: L(0),
  camionAsignado: camionAC,
  fecha_programada: ISODate("2026-12-10T12:00:00Z"),
  estado: "EN_CURSO",
  url_seguimiento: "https://donatrack.local/seguimiento/ruta-4",
  paradas: [
    {
      _id: U("1c000000-0000-4000-8000-000000000004"), version: L(0),
      direccion: dirEscuela, entidadDestino: entidadEscuela,
      items: [item2]
    },
    {
      _id: U("1c000000-0000-4000-8000-000000000005"), version: L(0),
      direccion: dirComedor, entidadDestino: entidadComedor,
      items: [item3]
    }
  ]
};

db.ruta.insertMany([ruta1, ruta2, ruta3, ruta4]);

// ----------------------------------------------------------------------------
// Eventos de trazabilidad (buffer de polling con TTL)
// ----------------------------------------------------------------------------
db.evento_logistica.insertMany([
  {
    _id: L(1001), version: L(0), tipo_evento: "INICIO_RUTA",
    fecha: ISODate("2026-11-15T08:00:00Z"),
    referencia_id: "1b000000-0000-4000-8000-000000000001",
    justificacion: "El chofer inició la ruta", payload_json: null
  },
  {
    _id: L(1002), version: L(0), tipo_evento: "RECEPCION_CONFIRMADA",
    fecha: ISODate("2026-11-15T10:30:00Z"),
    referencia_id: "d2000000-0000-4000-8000-000000000001",
    justificacion: "Recepción confirmada por la escuela", payload_json: null
  },
  {
    _id: L(1003), version: L(0), tipo_evento: "ENTREGA_CONFIRMADA",
    fecha: ISODate("2026-11-20T12:00:00Z"),
    referencia_id: "d2000000-0000-4000-8000-000000000007",
    justificacion: "Recepción confirmada por el comedor", payload_json: null
  },
  {
    _id: L(1004), version: L(0), tipo_evento: "ENTREGA_FALLIDA",
    fecha: ISODate("2026-12-09T09:30:00Z"),
    referencia_id: "d2000000-0000-4000-8000-000000000006",
    justificacion: "Tocamos timbre pero nadie respondió", payload_json: null
  },
  {
    _id: L(1005), version: L(0), tipo_evento: "INICIO_RUTA",
    fecha: ISODate("2026-12-10T08:00:00Z"),
    referencia_id: "1b000000-0000-4000-8000-000000000004",
    justificacion: "El chofer inició la ruta", payload_json: null
  },
  {
    _id: L(1006), version: L(0), tipo_evento: "INICIO_RUTA",
    fecha: ISODate("2026-11-20T08:00:00Z"),
    referencia_id: "1b000000-0000-4000-8000-000000000002",
    justificacion: "El chofer inició la ruta", payload_json: null
  },
  {
    _id: L(1007), version: L(0), tipo_evento: "INICIO_RUTA",
    fecha: ISODate("2026-12-09T08:00:00Z"),
    referencia_id: "1b000000-0000-4000-8000-000000000003",
    justificacion: "El chofer inició la ruta", payload_json: null
  }
]);

// ----------------------------------------------------------------------------
// Secuencia y configuracion
// ----------------------------------------------------------------------------
db.secuencias.insertOne({
  _id: "evento_logistica", valor: L(1007)
});

db.configuracion.insertMany([
  { _id: "logistica.deposito.latitud", valor: "-34.598", actualizadoEn: ISODate("2026-12-01T00:00:00Z") },
  { _id: "logistica.deposito.longitud", valor: "-58.420", actualizadoEn: ISODate("2026-12-01T00:00:00Z") },
  { _id: "logistica.deposito.etiqueta", valor: "Depósito UTN Medrano", actualizadoEn: ISODate("2026-12-01T00:00:00Z") }
]);

// ----------------------------------------------------------------------------
// Verificacion rapida
// ----------------------------------------------------------------------------
print("Datos de logistica insertados.");
print("camiones=" + db.camiones.countDocuments({}));
print("rutas=" + db.ruta.countDocuments({}));
print("items=" + db.item_entrega.countDocuments({}));
print("eventos=" + db.evento_logistica.countDocuments({}));
printjson(db.ruta.findOne({ _id: U("1b000000-0000-4000-8000-000000000004") }, { _id: 1, estado: 1, "paradas.entidadDestino._id": 1 }));
