"""Convierte el workflow de incentivos de n8n al modo asíncrono (P6).

Problema: el webhook `/webhook/incentivos` respondía recién al final del
workflow (AI Horde puede tardar minutos), e incentivos esperaba la URL de la
imagen de forma sincrónica con un timeout de 180 s.

Solución:
- Webhook2 pasa a `responseMode: onReceived`: n8n responde 200 al instante y
  sigue procesando en segundo plano.
- El nodo final deja de responder y pasa a llamar al callback de incentivos:
  POST http://incentivos-service:8082/api/publicaciones/{outboxId}/resultado
  con {"exito": true, "urlImagen": ...}. Si falla, incentivos reintenta.

Uso (con el contenedor de n8n detenido):

    ssh ubuntu@191.232.55.109
    sudo docker stop tpa-n8n
    MP=$(sudo docker volume inspect tpa-n8n-data -f '{{ .Mountpoint }}')
    sudo cp "$MP/database.sqlite" /tmp/n8n.sqlite
    python3 patch-workflow-async.py /tmp/n8n.sqlite
    sudo cp /tmp/n8n.sqlite "$MP/database.sqlite"
    sudo rm -f "$MP/database.sqlite-wal" "$MP/database.sqlite-shm"
    sudo chown 1000:1000 "$MP/database.sqlite"
    sudo docker start tpa-n8n

Requiere que incentivos permita al servicio `n8n` en su ACL
(`SERVICIOS_INTERNOS` de docker-compose.yml) para que el callback no dé 403.
"""
import json
import sqlite3
import sys
import uuid
from datetime import datetime, timezone

DB = sys.argv[1]

db = sqlite3.connect(DB)
wid, nodes_json, conns_json, settings = db.execute(
    "SELECT id, nodes, connections, settings FROM workflow_entity"
).fetchone()
nodes = json.loads(nodes_json)
conns = json.loads(conns_json)

webhook = next(n for n in nodes if n["name"] == "Webhook2")
webhook["parameters"]["responseMode"] = "onReceived"

nodes = [n for n in nodes if n["name"] != "Respond ACK"]
conns["Webhook2"]["main"][0] = [
    {"node": "Edit Fields", "type": "main", "index": 0},
]

new_nodes = json.dumps(nodes, ensure_ascii=False)
new_conns = json.dumps(conns, ensure_ascii=False)
nueva_version = str(uuid.uuid4())
ahora = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S.%f")[:-3]
nombre = db.execute("SELECT name FROM workflow_entity").fetchone()[0]

db.execute(
    "INSERT INTO workflow_history "
    "(versionId, workflowId, authors, createdAt, updatedAt, nodes, connections, "
    " name, autosaved, description, nodeGroups, settings) "
    "VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
    (nueva_version, wid, "deploy-p6", ahora, ahora, new_nodes, new_conns,
     nombre, 0, "", "[]", settings),
)
db.execute(
    "UPDATE workflow_entity SET nodes=?, connections=?, versionId=?, "
    "activeVersionId=?, versionCounter=versionCounter+1, updatedAt=? WHERE id=?",
    (new_nodes, new_conns, nueva_version, nueva_version, ahora, wid),
)
db.commit()

print("workflow:", wid)
print("version nueva:", nueva_version)
print("responseMode:", webhook["parameters"]["responseMode"])
print("Callback:", conns.get("Edit Fields5", {}).get("main"))
