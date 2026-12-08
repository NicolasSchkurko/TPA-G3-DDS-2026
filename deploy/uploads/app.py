"""Uploader mínimo compatible con la API de catbox (fileToUpload -> URL en texto).

Motivo: catbox.moe y sus clones bloquean las IPs de datacenter ("Invalid uploader",
HTTP 412) y el front sube las fotos de evidencia desde la VM. Este servicio mantiene
el MISMO contrato que la app ya implementa (FileStorageService): POST multipart con
los campos reqtype=fileupload y fileToUpload=<archivo>, respuesta text/plain con la
URL pública. No requiere cambios de código en los servicios.
"""
import email
import mimetypes
import os
import re
import uuid
from email import policy
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DATA_DIR = os.environ.get("DATA_DIR", "/data")
PUBLIC_BASE = os.environ.get("PUBLIC_BASE", "https://img.134.65.30.226.nip.io").rstrip("/")
MAX_BYTES = 10 * 1024 * 1024
ALLOWED_EXT = {"jpg", "jpeg", "png", "webp"}
EXT_BY_TYPE = {"image/jpeg": "jpg", "image/png": "png", "image/webp": "webp"}

os.makedirs(DATA_DIR, exist_ok=True)


class Handler(BaseHTTPRequestHandler):
    server_version = "tpa-uploads/1.0"

    def _text(self, status, body):
        data = body.encode()
        self.send_response(status)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def _leer_cuerpo(self):
        te = (self.headers.get("Transfer-Encoding") or "").lower()
        if "chunked" in te:
            partes = []
            while True:
                linea = self.rfile.readline().strip()
                if not linea:
                    break
                tam = int(linea.split(b";")[0], 16)
                if tam == 0:
                    while True:
                        fin = self.rfile.readline()
                        if fin in (b"\r\n", b"\n", b""):
                            break
                    break
                partes.append(self.rfile.read(tam))
                self.rfile.read(2)  # CRLF del chunk
                if sum(len(p) for p in partes) > MAX_BYTES + 64 * 1024:
                    return b""
            return b"".join(partes)
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return b""
        return self.rfile.read(length)

    def do_POST(self):
        if self.path.rstrip("/") != "/upload":
            return self._text(404, "not found")
        raw = self._leer_cuerpo()
        if not raw:
            return self._text(400, "empty body")
        if len(raw) > MAX_BYTES + 64 * 1024:
            return self._text(413, "file too large")
        ctype = self.headers.get("Content-Type", "")
        msg = email.message_from_bytes(
            b"Content-Type: " + ctype.encode() + b"\r\nMIME-Version: 1.0\r\n\r\n" + raw,
            policy=policy.default,
        )
        part = None
        for candidate in msg.walk():
            if candidate.get_content_maintype() == "multipart":
                continue
            nombre = candidate.get_param("name", header="content-disposition")
            if nombre == "fileToUpload" or candidate.get_filename():
                part = candidate
                break
        if part is None:
            print(f"upload: sin part (ctype={ctype[:90]}, bytes={len(raw)})", flush=True)
            return self._text(400, "missing fileToUpload")
        contenido = part.get_payload(decode=True) or b""
        if not contenido:
            return self._text(400, "empty file")
        if len(contenido) > MAX_BYTES:
            return self._text(413, "file too large")
        tipo = (part.get_content_type() or "").lower()
        nombre_original = (part.get_filename() or "").lower()
        ext = nombre_original.rsplit(".", 1)[-1] if "." in nombre_original else ""
        if tipo in EXT_BY_TYPE:
            ext = EXT_BY_TYPE[tipo]
        if ext not in ALLOWED_EXT:
            if not tipo.startswith("image/"):
                return self._text(415, "not an image")
            ext = "png"
        nombre = f"{uuid.uuid4().hex}.{ext}"
        with open(os.path.join(DATA_DIR, nombre), "wb") as fh:
            fh.write(contenido)
        self._text(200, f"{PUBLIC_BASE}/{nombre}")

    def do_GET(self):
        limpio = self.path.lstrip("/").split("?")[0]
        if not re.fullmatch(r"[a-f0-9]{32}\.(jpg|jpeg|png|webp)", limpio):
            return self._text(404, "not found")
        ruta = os.path.join(DATA_DIR, limpio)
        if not os.path.isfile(ruta):
            return self._text(404, "not found")
        data = open(ruta, "rb").read()
        tipo = mimetypes.guess_type(limpio)[0] or "application/octet-stream"
        self.send_response(200)
        self.send_header("Content-Type", tipo)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "public, max-age=86400")
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, fmt, *args):
        print("%s - %s" % (self.address_string(), fmt % args), flush=True)


if __name__ == "__main__":
    puerto = int(os.environ.get("PORT", "8000"))
    print(f"tpa-uploads escuchando en :{puerto}, público en {PUBLIC_BASE}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", puerto), Handler).serve_forever()
