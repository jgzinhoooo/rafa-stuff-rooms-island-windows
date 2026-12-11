from functools import lru_cache
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import math
import re
import socket
from threading import Thread
from time import monotonic
from urllib.request import HTTPRedirectHandler, build_opener


PORT = 8765
PROTOCOL = 1
ANDROID_TIMEOUT = 5.0
MEDIA_PATH = f"/api/v{PROTOCOL}/media"
MEDIA_ACTIONS = {"playPause", "previous", "next", "seek", "repeat"}
CREST_PATH = re.compile(rf"/api/v{PROTOCOL}/football/crest\?id=([0-9]{{1,8}})")
MAX_CREST_SIZE = 1024 * 1024


class _NoCrestRedirects(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


@lru_cache(maxsize=32)
def _crest_png(directory, team_id):
    try:
        with (directory / f"{team_id}.png").open("rb") as file:
            data = file.read(MAX_CREST_SIZE + 1)
    except OSError:
        try:
            url = f"https://a.espncdn.com/i/teamlogos/soccer/500/{team_id}.png"
            with build_opener(_NoCrestRedirects()).open(url, timeout=3) as response:
                data = response.read(MAX_CREST_SIZE + 1)
        except (OSError, ValueError):
            return b""
    if len(data) <= MAX_CREST_SIZE and data.startswith(b"\x89PNG\r\n\x1a\n"):
        return data
    return b""


class PhoneServer(ThreadingHTTPServer):
    allow_reuse_address = not hasattr(socket, "SO_EXCLUSIVEADDRUSE")

    def __init__(self, page, on_media_command=None):
        self.page = page.read_bytes()
        self.crest_directory = page.with_name("crests")
        self.snapshot = b'{}'
        self.artwork = None
        self.on_media_command = on_media_command
        self.last_android_request = float('-inf')
        super().__init__(("127.0.0.1", PORT), PhoneHandler)

    def server_bind(self):
        if hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
            self.socket.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        super().server_bind()

    def start(self):
        self.worker = Thread(target=self.serve_forever, daemon=True)
        self.worker.start()

    def close(self):
        self.shutdown()
        self.server_close()

    def android_connected(self):
        return monotonic() - self.last_android_request < ANDROID_TIMEOUT


class PhoneHandler(BaseHTTPRequestHandler):
    timeout = 4

    def do_GET(self):
        if self.headers.get("Host") != f"127.0.0.1:{PORT}":
            self.send_error(403)
            return
        if self.path == "/":
            body, content_type = self.server.page, "text/html; charset=utf-8"
        elif self.path == f"/api/v{PROTOCOL}/state":
            body, content_type = self.server.snapshot, "application/json; charset=utf-8"
        elif self.path.startswith(f"{MEDIA_PATH}/art?track="):
            if self.headers.get("X-Island-Client") != "android":
                self.send_error(403)
                return
            artwork = self.server.artwork
            if artwork is None or self.path != f"{MEDIA_PATH}/art?track={artwork[0]}":
                self.send_error(404)
                return
            _, body, content_type = artwork
        elif crest := CREST_PATH.fullmatch(self.path):
            if self.headers.get("X-Island-Client") != "android":
                self.send_error(403)
                return
            team_id = crest[1]
            state = json.loads(self.server.snapshot)
            games = [*state.get("matches", []), state.get("event") or {}]
            if not any(str(game.get(side, {}).get("id", "")) == team_id
                       for game in games for side in ("home", "away")):
                self.send_error(404)
                return
            body = _crest_png(self.server.crest_directory, team_id)
            if not body:
                self.send_error(404)
                return
            content_type = "image/png"
        else:
            self.send_error(404)
            return
        self._respond(200, body, content_type)
        if self.path == f"/api/v{PROTOCOL}/state" and self.headers.get("X-Island-Client") == "android":
            self.server.last_android_request = monotonic()

    def do_POST(self):
        if self.headers.get("Host") != f"127.0.0.1:{PORT}" or self.headers.get("X-Island-Client") != "android":
            self.send_error(403)
            return
        if self.path != MEDIA_PATH or self.server.on_media_command is None:
            self.send_error(404)
            return
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= 1024 or self.headers.get_content_type() != "application/json":
                raise ValueError
            payload = json.loads(self.rfile.read(size))
            track = payload.get("track")
            action = payload.get("action")
            if not isinstance(track, str) or not isinstance(action, str) or action not in MEDIA_ACTIONS:
                raise ValueError
            position = payload.get("position", 0)
            if action == "seek" and (type(position) not in (int, float) or not 0 <= position <= 2**53 / 10_000_000):
                raise ValueError
        except (AttributeError, ValueError, TimeoutError):
            self.send_error(400)
            return
        music = json.loads(self.server.snapshot).get("music", {})
        if track != music.get("track") or not music.get("controls", {}).get(action):
            self.send_error(409)
            return
        if action == "seek":
            length = music.get("length")
            if not isinstance(length, (int, float)) or not math.isfinite(length) or position > length:
                self.send_error(409)
                return
        if not self.server.on_media_command(action, track, float(position) if action == "seek" else 0.0):
            self.send_error(429)
            return
        self._respond(202)

    def _respond(self, status, body=b'', content_type="application/json"):
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        if body:
            self.wfile.write(body)

    def log_message(self, *args):
        pass
