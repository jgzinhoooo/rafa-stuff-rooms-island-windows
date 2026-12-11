import base64
import ctypes
from ctypes import wintypes
import hashlib
from http.client import HTTPException
import json
import os
import tempfile
from threading import BoundedSemaphore, Lock
from time import monotonic
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener


MAX_MESSAGES = 20
MAX_MESSAGE_CHARS = 4000
MAX_HISTORY_CHARS = 16_000
MAX_REPLY_BYTES = 256 * 1024
REQUEST_SECONDS = 25


class _Blob(ctypes.Structure):
    _fields_ = [("size", wintypes.DWORD), ("data", ctypes.POINTER(ctypes.c_ubyte))]


def _dpapi(data, endpoint, encrypt):
    if os.name != "nt":
        raise OSError("DPAPI requires Windows")
    crypt = ctypes.WinDLL("crypt32", use_last_error=True)
    kernel = ctypes.WinDLL("kernel32", use_last_error=True)
    change = crypt.CryptProtectData if encrypt else crypt.CryptUnprotectData
    change.argtypes = (
        ctypes.POINTER(_Blob), ctypes.c_void_p, ctypes.POINTER(_Blob),
        ctypes.c_void_p, ctypes.c_void_p, wintypes.DWORD, ctypes.POINTER(_Blob),
    )
    change.restype = wintypes.BOOL
    kernel.LocalFree.argtypes = (ctypes.c_void_p,)
    kernel.LocalFree.restype = ctypes.c_void_p
    buffer = (ctypes.c_ubyte * len(data)).from_buffer_copy(data)
    source = _Blob(len(data), buffer)
    binding = hashlib.sha256(endpoint.encode("ascii")).digest()
    entropy_buffer = (ctypes.c_ubyte * len(binding)).from_buffer_copy(binding)
    entropy = _Blob(len(binding), entropy_buffer)
    result = _Blob()
    # CRYPTPROTECT_UI_FORBIDDEN. Omitting LOCAL_MACHINE binds to the current Windows user.
    if not change(ctypes.byref(source), None, ctypes.byref(entropy), None, None, 1, ctypes.byref(result)):
        raise ctypes.WinError(ctypes.get_last_error())
    try:
        return ctypes.string_at(result.data, result.size)
    finally:
        kernel.LocalFree(result.data)


class _NoRedirects(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def _failure(status, message):
    return status, {"error": message}


def _valid_endpoint(endpoint):
    if (
        not 0 < len(endpoint) <= 2048
        or not endpoint.isascii()
        or any(ord(ch) <= 32 or ord(ch) == 127 for ch in endpoint)
        or any(ch in endpoint for ch in ("\\", "?", "#"))
    ):
        return False
    try:
        url = urlsplit(endpoint)
        return (
            url.scheme == "https" and bool(url.hostname) and bool(url.path)
            and url.username is None and url.password is None and url.port != 0
        )
    except ValueError:
        return False


def _messages(payload):
    raw = payload.get("messages")
    if (
        not isinstance(raw, list) or not 0 < len(raw) <= MAX_MESSAGES
        or not isinstance(raw[-1], dict) or raw[-1].get("role") != "user"
    ):
        return None
    messages = []
    total = 0
    for item in raw:
        if not isinstance(item, dict) or item.get("role") not in ("user", "assistant"):
            return None
        content = item.get("content")
        if not isinstance(content, str) or len(content) > MAX_MESSAGE_CHARS or not content.strip():
            return None
        total += len(content)
        if total > MAX_HISTORY_CHARS:
            return None
        messages.append({"role": item["role"], "content": content})
    return messages


class Assistant:
    def __init__(self, directory):
        self.path = directory / "assistant.json"
        self._settings_lock = Lock()
        self._request_slot = BoundedSemaphore(1)
        self._opener = build_opener(_NoRedirects())

    def _load(self):
        try:
            with self.path.open("rb") as file:
                data = json.loads(file.read(16_384))
            if isinstance(data, dict) and all(isinstance(data.get(key), str) for key in ("endpoint", "model", "key")):
                return data
        except (OSError, ValueError, RecursionError):
            pass
        return {"endpoint": "", "model": "", "key": ""}

    def _save(self, settings):
        self.path.parent.mkdir(parents=True, exist_ok=True)
        fd, temporary = tempfile.mkstemp(prefix="island-assistant-", dir=self.path.parent)
        try:
            with os.fdopen(fd, "w", encoding="utf-8") as file:
                json.dump(settings, file, ensure_ascii=False)
                file.flush()
                os.fsync(file.fileno())
            os.replace(temporary, self.path)
        finally:
            if os.path.exists(temporary):
                os.unlink(temporary)

    @staticmethod
    def _public(settings):
        return {
            "endpoint": settings["endpoint"],
            "model": settings["model"],
            "hasKey": bool(settings["key"]),
        }

    def settings(self):
        with self._settings_lock:
            return 200, self._public(self._load())

    def configure(self, payload):
        endpoint, model, api_key = (payload.get(field, "") for field in ("endpoint", "model", "apiKey"))
        clear = payload.get("clearKey", False)
        if not all(isinstance(field, str) for field in (endpoint, model, api_key)) or type(clear) is not bool:
            return _failure(400, "Configuração inválida.")
        endpoint, model, api_key = (field.strip() for field in (endpoint, model, api_key))
        if not _valid_endpoint(endpoint):
            return _failure(400, "Informe a URL HTTPS completa do provedor, sem credenciais nem parâmetros.")
        if not 0 < len(model) <= 128 or not model.isprintable():
            return _failure(400, "Informe o nome do modelo, com até 128 caracteres.")
        if len(api_key) > 2048 or any(not 33 <= ord(ch) <= 126 for ch in api_key) or (clear and api_key):
            return _failure(400, "A chave da API está em um formato inválido.")
        with self._settings_lock:
            saved = self._load()
            if saved["key"] and not (api_key or clear) and endpoint != saved["endpoint"]:
                return _failure(400, "Para trocar a URL, informe uma nova chave ou remova a chave atual.")
            try:
                if clear:
                    key = ""
                elif api_key:
                    key = base64.b64encode(_dpapi(api_key.encode("ascii"), endpoint, encrypt=True)).decode("ascii")
                else:
                    key = saved["key"]
                updated = {"endpoint": endpoint, "model": model, "key": key}
                self._save(updated)
            except OSError:
                return _failure(500, "Não foi possível proteger e salvar a configuração no Windows.")
        return 200, self._public(updated)

    def chat(self, payload):
        messages = _messages(payload)
        if messages is None:
            return _failure(400, "Envie uma mensagem válida. O histórico aceita até 20 mensagens e 16.000 caracteres.")
        with self._settings_lock:
            saved = self._load()
        if not (saved["key"] and saved["model"] and _valid_endpoint(saved["endpoint"])):
            return _failure(409, "Configure o provedor, o modelo e a chave da API no Island.")
        if not self._request_slot.acquire(blocking=False):
            return _failure(429, "Já há uma resposta em andamento. Aguarde para enviar outra.")
        try:
            try:
                protected = base64.b64decode(saved["key"], validate=True)
                api_key = _dpapi(protected, saved["endpoint"], encrypt=False).decode("ascii")
            except (OSError, ValueError):
                return _failure(500, "Não foi possível ler a chave. Insira a chave novamente.")
            return self._ask(saved["endpoint"], saved["model"], api_key, messages)
        finally:
            self._request_slot.release()

    def _ask(self, endpoint, model, api_key, messages):
        token_field = "max_completion_tokens" if urlsplit(endpoint).hostname == "api.openai.com" else "max_tokens"
        payload = {"model": model, "messages": messages, token_field: 1024}
        request = Request(
            endpoint, method="POST", data=json.dumps(payload).encode("utf-8"),
            headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        )
        try:
            deadline = monotonic() + REQUEST_SECONDS
            with self._opener.open(request, timeout=REQUEST_SECONDS) as response:
                body = bytearray()
                for chunk in iter(lambda: response.read1(16_384), b""):
                    if monotonic() >= deadline:
                        return _failure(504, "O provedor demorou para responder.")
                    body.extend(chunk)
                    if len(body) > MAX_REPLY_BYTES:
                        return _failure(502, "A resposta do provedor é grande demais.")
            if monotonic() >= deadline:
                return _failure(504, "O provedor demorou para responder.")
            reply = json.loads(body)["choices"][0]["message"]["content"]
            if not isinstance(reply, str) or not reply.strip():
                raise ValueError
            return 200, {"reply": reply}
        except HTTPError as error:
            status = error.code
            error.close()
            if status in (401, 403):
                return _failure(502, "O provedor recusou a chave ou a permissão da conta.")
            if status == 429:
                return _failure(429, "O provedor atingiu o limite de uso. Tente novamente depois.")
            if status in (400, 404, 422):
                return _failure(502, "O provedor recusou a configuração. Confira o modelo e a URL.")
            return _failure(502, "O provedor não conseguiu responder.")
        except TimeoutError:
            return _failure(504, "O provedor demorou para responder.")
        except URLError as error:
            if isinstance(error.reason, TimeoutError):
                return _failure(504, "O provedor demorou para responder.")
            return _failure(502, "Não foi possível conectar ao provedor por HTTPS.")
        except (KeyError, IndexError, TypeError, ValueError, RecursionError):
            return _failure(502, "O provedor retornou uma resposta inválida.")
        except (OSError, HTTPException):
            return _failure(502, "A conexão com o provedor foi interrompida.")
