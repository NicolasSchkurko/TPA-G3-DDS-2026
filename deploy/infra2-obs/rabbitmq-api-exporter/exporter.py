#!/usr/bin/env python3
"""Exporter Prometheus para CloudAMQP via management HTTP API.

Solo usa stdlib. Consulta /api/overview y /api/queues/<vhost> y expone
metricas tpa_rabbitmq_* en :9419. Pensado para correr dentro de la red del
compose de observabilidad (sin puerto publicado).
"""
import base64
import json
import os
import ssl
import sys
import threading
import time
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

API = os.environ["CAMQP_API"].rstrip("/")
USER = os.environ["CAMQP_USER"]
PASS = os.environ["CAMQP_PASS"]
VHOST = os.environ["CAMQP_VHOST"]
POLL_SECONDS = int(os.environ.get("POLL_SECONDS", "30"))
PORT = int(os.environ.get("PORT", "9419"))

state = {"metrics": "# TYPE tpa_rabbitmq_up gauge\ntpa_rabbitmq_up 0\n"}
lock = threading.Lock()


def fetch(path):
    req = urllib.request.Request(API + path)
    token = base64.b64encode(f"{USER}:{PASS}".encode()).decode()
    req.add_header("Authorization", "Basic " + token)
    req.add_header("Accept", "application/json")
    ctx = ssl.create_default_context()
    with urllib.request.urlopen(req, timeout=20, context=ctx) as resp:
        return json.load(resp)


def esc(value):
    return str(value).replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n")


def sample(name, value, labels=None):
    if value is None:
        return None
    suffix = ""
    if labels:
        suffix = "{" + ",".join(f'{k}="{esc(v)}"' for k, v in labels.items()) + "}"
    return f"{name}{suffix} {value}"


def render(overview, queues):
    lines = ["# HELP tpa_rabbitmq_up 1 si la ultima consulta a CloudAMQP funciono",
             "# TYPE tpa_rabbitmq_up gauge", "tpa_rabbitmq_up 1"]
    totals = overview.get("object_totals", {})
    qtotals = overview.get("queue_totals", {})
    simple = [
        ("tpa_rabbitmq_connections", totals.get("connections")),
        ("tpa_rabbitmq_channels", totals.get("channels")),
        ("tpa_rabbitmq_queues_total", totals.get("queues")),
        ("tpa_rabbitmq_consumers_total", totals.get("consumers")),
        ("tpa_rabbitmq_messages_ready_total", qtotals.get("messages_ready")),
        ("tpa_rabbitmq_messages_unacked_total", qtotals.get("messages_unacknowledged")),
    ]
    for name, value in simple:
        lines += [f"# TYPE {name} gauge", sample(name, value)]

    families = [
        ("tpa_rabbitmq_queue_messages_ready", "messages_ready"),
        ("tpa_rabbitmq_queue_messages_unacked", "messages_unacknowledged"),
        ("tpa_rabbitmq_queue_consumers", "consumers"),
    ]
    for name, key in families:
        lines.append(f"# TYPE {name} gauge")
        for q in queues:
            lines.append(sample(name, q.get(key, 0), {"queue": q.get("name", ""), "vhost": VHOST}))
    return "\n".join(line for line in lines if line) + "\n"


def poll_loop():
    global state
    while True:
        try:
            overview = fetch("/api/overview")
            queues = fetch("/api/queues/" + urllib.parse.quote(VHOST, safe=""))
            body = render(overview, queues)
            with lock:
                state["metrics"] = body
        except Exception as exc:  # noqa: BLE001
            print(f"poll error: {exc}", file=sys.stderr, flush=True)
            with lock:
                state["metrics"] = "# TYPE tpa_rabbitmq_up gauge\ntpa_rabbitmq_up 0\n"
        time.sleep(POLL_SECONDS)


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):  # noqa: N802
        if self.path.split("?")[0] not in ("/metrics", "/"):
            self.send_error(404)
            return
        with lock:
            body = state["metrics"].encode()
        self.send_response(200)
        self.send_header("Content-Type", "text/plain; version=0.0.4; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *_args):
        return


if __name__ == "__main__":
    threading.Thread(target=poll_loop, daemon=True).start()
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
