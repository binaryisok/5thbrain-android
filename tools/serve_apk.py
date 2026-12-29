"""Serve only the Android debug artifact on a trusted development network."""

import os
import shutil
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


class Handler(BaseHTTPRequestHandler):
    apk = Path(__file__).with_name("app-debug.apk")

    def log_request(self, code="-", size="-"):
        # Avoid recording query strings or client-supplied headers.
        self.log_message("response %s", code)

    def do_GET(self):
        if self.path not in ("/health", "/app-debug.apk"):
            self.send_error(404)
            return
        try:
            stream = self.apk.open("rb")
        except OSError:
            self.send_error(503)
            return

        with stream:
            size = os.fstat(stream.fileno()).st_size
            if size == 0:
                self.send_error(503)
                return
            if self.path == "/health":
                body = b'{"status":"ok"}\n'
                self.respond("application/json", len(body))
                self.wfile.write(body)
            else:
                self.respond("application/vnd.android.package-archive", size)
                shutil.copyfileobj(stream, self.wfile)

    def respond(self, mime_type, size):
        self.send_response(200)
        self.send_header("Content-Type", mime_type)
        self.send_header("Content-Length", str(size))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()


if __name__ == "__main__":
    with ThreadingHTTPServer(("0.0.0.0", int(os.getenv("PORT", "8080"))), Handler) as server:
        server.serve_forever()
