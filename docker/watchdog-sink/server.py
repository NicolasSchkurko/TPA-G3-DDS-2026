#!/usr/bin/env python3
"""
Sink minimo de heartbeats para probar el circuito del Watchdog sin depender de un
servicio externo. Responde 200 a cualquier GET/POST y loguea cada heartbeat en stdout.

Uso: WATCHDOG_URL=http://watchdog-sink:8080/heartbeat (ver observability/README.md).
No sirve para alertar de verdad: si la maquina muere, el sink muere con Alertmanager.
"""
import sys
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        self._responder()

    def do_POST(self):
        self._responder()

    def _responder(self):
        ahora = datetime.now(timezone.utc).isoformat()
        print(f"{ahora} heartbeat {self.command} {self.path}", flush=True)
        self.send_response(200)
        self.send_header("Content-Type", "text/plain")
        self.end_headers()
        self.wfile.write(b"OK\n")

    def log_message(self, *args):
        # Solo logueamos los heartbeats; silenciamos el log de acceso por request.
        pass


if __name__ == "__main__":
    puerto = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
    print(f"watchdog-sink escuchando en :{puerto}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", puerto), Handler).serve_forever()
