from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from time import monotonic


PORT = 8765
PROTOCOL = 1
ANDROID_TIMEOUT = 5.0


class PhoneServer(ThreadingHTTPServer):
    def __init__(self, page):
        self.page = page.read_bytes()
        self.snapshot = b'{}'
        self.last_android_request = float('-inf')
        super().__init__(("127.0.0.1", PORT), PhoneHandler)

    def start(self):
        self.worker = Thread(target=self.serve_forever, daemon=True)
        self.worker.start()

    def close(self):
        self.shutdown()
        self.server_close()

    def android_connected(self):
        return monotonic() - self.last_android_request < ANDROID_TIMEOUT


class PhoneHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.headers.get("Host") != f"127.0.0.1:{PORT}":
            self.send_error(403)
            return
        if self.path == "/":
            body, content_type = self.server.page, "text/html; charset=utf-8"
        elif self.path == f"/api/v{PROTOCOL}/state":
            body, content_type = self.server.snapshot, "application/json; charset=utf-8"
        else:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        self.wfile.write(body)
        if self.path == f"/api/v{PROTOCOL}/state" and self.headers.get("X-Island-Client") == "android":
            self.server.last_android_request = monotonic()

    def log_message(self, *args):
        pass
