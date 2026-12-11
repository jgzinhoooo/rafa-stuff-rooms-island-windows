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
ASSISTANT_PATH = f"/api/v{PROTOCOL}/assistant"
ASSISTANT_SETTINGS = f"{ASSISTANT_PATH}/settings"
GAMING_PATH = f"/api/v{PROTOCOL}/gaming"
SHORTCUTS_PATH = f"/api/v{PROTOCOL}/shortcuts"
SHORTCUT_ICON = re.compile(rf"{SHORTCUTS_PATH}/icon\?id=([a-f0-9]{{24}})")
MAX_ASSISTANT_BODY = 192 * 1024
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

    def __init__(self, page, on_media_command=None, assistant=None, gaming=None, shortcuts=None):
        self.page = page.read_bytes()
        self.crest_directory = page.with_name("crests")
        self.snapshot = b'{}'
        self.artwork = None
        self.on_media_command = on_media_command
        self.assistant = assistant
        self.gaming = gaming
        self.shortcuts = shortcuts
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
        if self.path in (ASSISTANT_PATH, ASSISTANT_SETTINGS):
            self._assistant_request()
            return
        if self.path == GAMING_PATH:
            self._gaming_request()
            return
        if self.path == SHORTCUTS_PATH:
            self._shortcuts_request()
            return
        if shortcut_icon := SHORTCUT_ICON.fullmatch(self.path):
            self._shortcuts_request(icon_id=shortcut_icon[1])
            return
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
        if self.path in (ASSISTANT_PATH, ASSISTANT_SETTINGS):
            self._assistant_request()
            return
        if self.path == GAMING_PATH:
            self._gaming_request()
            return
        if self.path == SHORTCUTS_PATH:
            self._shortcuts_request()
            return
        if self.headers.get("Host") != f"127.0.0.1:{PORT}" or self.headers.get("X-Island-Client") != "android":
            self.send_error(403)
            return
        if self.path != MEDIA_PATH or self.server.on_media_command is None:
            self.send_error(404)
            return
        try:
            payload = self._read_json(1024)
            track = payload.get("track")
            action = payload.get("action")
            if not isinstance(track, str) or not isinstance(action, str) or action not in MEDIA_ACTIONS:
                raise ValueError
            position = payload.get("position", 0)
            if action == "seek" and (type(position) not in (int, float) or not 0 <= position <= 2**53 / 10_000_000):
                raise ValueError
        except (ValueError, TimeoutError, RecursionError):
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

    def _read_json(self, max_size):
        lengths = self.headers.get_all("Content-Length", [])
        if len(lengths) != 1 or self.headers.get("Transfer-Encoding") is not None:
            raise ValueError
        size = int(lengths[0])
        if not 0 < size <= max_size or self.headers.get_content_type() != "application/json":
            raise ValueError
        raw = self.rfile.read(size)
        if len(raw) != size:
            raise ValueError
        payload = json.loads(raw)
        if not isinstance(payload, dict):
            raise ValueError
        return payload

    def _assistant_request(self):
        assistant = self.server.assistant
        if self.headers.get("Host") != f"127.0.0.1:{PORT}" or self.headers.get("X-Island-Client") != "android":
            status, body = 403, {"error": "Abra o app Island para usar o assistente."}
        elif assistant is None:
            status, body = 503, {"error": "O assistente está indisponível no Windows."}
        elif self.command == "GET":
            if self.path == ASSISTANT_SETTINGS:
                status, body = assistant.settings()
            else:
                status, body = 405, {"error": "Envie uma mensagem pelo app Island."}
        else:
            try:
                payload = self._read_json(16_384 if self.path == ASSISTANT_SETTINGS else MAX_ASSISTANT_BODY)
            except (ValueError, TimeoutError, RecursionError):
                status, body = 400, {"error": "O conteúdo do pedido está inválido ou é grande demais."}
            else:
                status, body = (
                    assistant.configure(payload) if self.path == ASSISTANT_SETTINGS else assistant.chat(payload)
                )
        self._respond(status, json.dumps(body, ensure_ascii=True).encode("utf-8"), "application/json; charset=utf-8")

    def _gaming_request(self):
        gaming = self.server.gaming
        if self.headers.get("Host") != f"127.0.0.1:{PORT}" or self.headers.get("X-Island-Client") != "android":
            status, body = 403, {"error": "Abra o app Island para acessar os controles de jogo."}
        elif gaming is None:
            status, body = 503, {"error": "Os controles de jogo estão indisponíveis no Windows."}
        elif self.command == "GET":
            status, body = gaming.status()
        else:
            try:
                payload = self._read_json(1024)
            except (ValueError, TimeoutError, RecursionError):
                status, body = 400, {"error": "A ação de jogo está em um formato inválido."}
            else:
                status, body = gaming.action(payload)
        self._respond(status, json.dumps(body, ensure_ascii=True).encode("utf-8"), "application/json; charset=utf-8")

    def _shortcuts_request(self, icon_id=None):
        shortcuts = self.server.shortcuts
        if self.headers.get("Host") != f"127.0.0.1:{PORT}" or self.headers.get("X-Island-Client") != "android":
            status, body = 403, {"error": "Abra o app Island para acessar os atalhos."}
        elif shortcuts is None:
            status, body = 503, {"error": "Os atalhos estão indisponíveis no Windows."}
        elif icon_id is not None:
            icon = shortcuts.icon(icon_id)
            if icon is not None:
                self._respond(200, icon, "image/png")
                return
            status, body = 404, {"error": "Ícone indisponível."}
        elif self.command == "GET":
            status, body = 200, shortcuts.catalog()
        else:
            try:
                payload = self._read_json(1024)
            except (ValueError, TimeoutError, RecursionError):
                status, body = 400, {"error": "Atalho inválido."}
            else:
                status, body = shortcuts.launch(payload)
        self._respond(status, json.dumps(body, ensure_ascii=False).encode("utf-8"), "application/json; charset=utf-8")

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
