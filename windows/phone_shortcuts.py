import base64
import ctypes
from ctypes import wintypes
from dataclasses import dataclass
import hashlib
import os
from pathlib import Path
import re
import subprocess
from urllib.parse import urlsplit
from urllib.request import url2pathname
from uuid import UUID


SHORTCUT_PATH = "/api/v1/shortcuts"
ICON_LIMIT = 256 * 1024
_APPX = re.compile(r"shell:AppsFolder\\([a-z0-9][a-z0-9.-]{0,127})_[a-z0-9]{13}![a-z0-9][a-z0-9._-]{0,127}", re.I)
_ID = re.compile(r"[a-f0-9]{24}")
_BLOCKED_PACKAGES = {
    "microsoft.windowsterminal", "microsoft.windowsterminalpreview", "microsoft.powershell",
    "microsoftcorporationii.windowssubsystemforlinux",
}
_COMMAND_TOOLS = {
    "bash", "bitsadmin", "cmd", "conhost", "control", "cscript", "diskpart", "explorer",
    "mshta", "msiexec", "node", "powershell", "powershell_ise", "pwsh", "py", "python",
    "pythonw", "reg", "regedit", "regsvr32", "rundll32", "runas", "sc", "schtasks",
    "shutdown", "taskkill", "windows terminal", "windowsterminal", "wmic", "wscript",
    "wsl", "wt",
}
_UTILITY = re.compile(
    r"\b(?:command prompt|prompt de comando|desligar|reiniciar|reboot|shutdown|uninstall|desinstalar|remove|repair|setup)\b",
    re.I,
)
_SAFE_WINDOWS_APPS = {"calc.exe", "mspaint.exe", "notepad.exe", "snippingtool.exe", "write.exe"}
_STANDARD_BROWSERS = {
    "chrome.exe": ("google chrome", ("google", "chrome", "application")),
    "msedge.exe": ("microsoft edge", ("microsoft", "edge", "application")),
}
_ROBLOX_VERSION = re.compile(r"version-[a-f0-9]{16}", re.I)
_GAME_EXES = {
    "arma3.exe", "arma3_x64.exe", "cs2.exe", "dota2.exe", "epicgameslauncher.exe",
    "fivem.exe", "fortniteclient-win64-shipping.exe", "gamingapp.exe", "gta5.exe",
    "minecraft.exe", "minecraft.windows.exe", "minecraftlauncher.exe",
    "robloxplayerbeta.exe", "robloxplayerlauncher.exe", "steam.exe", "valorant.exe",
}
_GAME_NAMES = {"epic games launcher", "minecraft", "minecraft launcher", "roblox", "roblox player", "steam", "xbox"}
_FOLDERS = (
    ("desktop", "Área de Trabalho", "Desktop", "b4bfcc3a-db2c-424c-b029-7fe99a87c641"),
    ("documents", "Documentos", "Documents", "fdd39ad0-238f-46af-adb4-6c85480369c7"),
    ("downloads", "Downloads", "Downloads", "374de290-123f-4565-9164-39c4925e467b"),
    ("pictures", "Imagens", "Pictures", "33e28130-4e1e-4676-835a-98395c3bc3bb"),
    ("music", "Músicas", "Music", "4bd8d571-6d19-48d3-be97-422220080e43"),
    ("videos", "Vídeos", "Videos", "18989b1d-99b5-455b-841c-ab7c74e4ddfc"),
)


@dataclass(frozen=True)
class _Shortcut:
    name: str
    category: str
    kind: str
    target: str
    icon: Path | None = None


def _id(identity):
    return hashlib.sha256(identity.casefold().encode("utf-8")).hexdigest()[:24]


def _folder_path(folder_id, fallback):
    if os.name != "nt":
        return fallback
    shell = ctypes.WinDLL("shell32")
    ole = ctypes.WinDLL("ole32")
    get_path = shell.SHGetKnownFolderPath
    get_path.argtypes = (ctypes.c_void_p, wintypes.DWORD, wintypes.HANDLE, ctypes.POINTER(ctypes.c_void_p))
    get_path.restype = wintypes.LONG
    ole.CoTaskMemFree.argtypes = (ctypes.c_void_p,)
    ole.CoTaskMemFree.restype = None
    guid = (ctypes.c_ubyte * 16).from_buffer_copy(UUID(folder_id).bytes_le)
    path = ctypes.c_void_p()
    try:
        if get_path(ctypes.byref(guid), 0, None, ctypes.byref(path)) == 0 and path:
            return Path(ctypes.wstring_at(path))
        return fallback
    finally:
        if path:
            ole.CoTaskMemFree(path)


class PhoneShortcuts:
    def __init__(self):
        local = Path(os.environ.get("LOCALAPPDATA", Path.home() / "AppData" / "Local"))
        roaming = Path(os.environ.get("APPDATA", Path.home() / "AppData" / "Roaming"))
        self._icon_cache = (local / "Rafa Stuff Rooms" / "Island" / "app-icons").resolve()
        self._windows = Path(os.environ.get("SystemRoot", r"C:\Windows")).resolve()
        self._app_roots = {
            Path(os.environ.get(name, backup)).resolve()
            for name, backup in (("ProgramFiles", r"C:\Program Files"), ("ProgramFiles(x86)", r"C:\Program Files (x86)"))
        }
        self._app_roots.update(path.resolve() for path in (
            local / "Programs", local / "Roblox" / "Versions", local / "Discord", roaming / "Spotify",
            local / "Google" / "Chrome" / "Application", local / "Microsoft" / "Edge" / "Application",
        ))
        self._roblox_root = (local / "Roblox" / "Versions").resolve()
        self._folders = {}
        for key, label, default_name, folder_id in _FOLDERS:
            try:
                directory = _folder_path(folder_id, Path.home() / default_name).resolve(strict=True)
                if directory.is_dir():
                    self._folders[_id(f"folder:{key}")] = _Shortcut(label, "folders", "folder", str(directory))
            except (OSError, RuntimeError, ValueError):
                continue
        self._items = self._folders.copy()

    def refresh(self, apps):
        items = self._folders.copy()
        roblox = self._roblox_player()
        if roblox is not None:
            items[_id(self._exe_identity(roblox))] = _Shortcut(
                "Roblox Player", "games", "exe", str(roblox), self._cached_exe_icon(roblox),
            )
        for app in apps[:400]:
            try:
                shortcut = self._application(app)
                if shortcut is not None:
                    identity, entry = shortcut
                    identifier = _id(identity)
                    existing = items.get(identifier)
                    if existing is None and len(items) < len(self._folders) + 400:
                        items[identifier] = entry
                    elif existing and existing.target == entry.target and existing.icon is None and entry.icon is not None:
                        items[identifier] = entry
            except (OSError, RuntimeError, ValueError):
                continue
        self._items = items

    def _application(self, app):
        name = app["name"][:128].strip()
        command = app["command"]
        has_arguments = bool(app.get("arguments", "").strip())
        if not name or _UTILITY.search(name):
            return None
        appx = _APPX.fullmatch(command)
        if appx:
            package = appx[1].casefold()
            if has_arguments or package in _BLOCKED_PACKAGES:
                return None
            kind = "appx"
            category = "games" if name.casefold() in _GAME_NAMES or package.startswith(
                ("microsoft.minecraft", "robloxcorporation.roblox", "microsoft.gamingapp")
            ) else "apps"
            identity = command
        else:
            target = self._installed_exe(command)
            if target is None:
                return None
            if has_arguments and not self._standard_browser(name, target):
                return None
            kind = "exe"
            category = "games" if (
                name.casefold() in _GAME_NAMES or target.name.casefold() in _GAME_EXES
                or "steamapps" in {part.casefold() for part in target.parts}
            ) else "apps"
            command = str(target)
            identity = self._exe_identity(target)
        return identity, _Shortcut(name, category, kind, command, self._app_icon(app.get("icon", "")))

    def _standard_browser(self, name, target):
        browser = _STANDARD_BROWSERS.get(target.name.casefold())
        parents = tuple(part.casefold() for part in target.parent.parts[-3:])
        return browser == (name.casefold(), parents)

    def _exe_identity(self, target):
        if target.name.casefold() == "robloxplayerbeta.exe" and target.is_relative_to(self._roblox_root):
            return f"exe:{self._roblox_root / 'robloxplayerbeta.exe'}"
        return f"exe:{target}"

    def _roblox_player(self):
        versions = []
        try:
            folders = tuple(self._roblox_root.iterdir())
        except OSError:
            return None
        for folder in folders:
            if _ROBLOX_VERSION.fullmatch(folder.name) is None:
                continue
            try:
                candidate = folder / "RobloxPlayerBeta.exe"
                target = self._installed_exe(str(candidate))
                if target is None or target != candidate:
                    continue
                versions.append((target.stat().st_mtime_ns, target))
            except (OSError, RuntimeError, ValueError):
                continue
        return max(versions)[1] if versions else None

    def _cached_exe_icon(self, path):
        key = base64.urlsafe_b64encode(str(path).encode("utf-8")).decode("ascii").rstrip("=")
        return self._app_icon((self._icon_cache / f"{key}-128.png").as_uri())

    def _installed_exe(self, command):
        executable = Path(command)
        if not executable.is_absolute() or not re.fullmatch(r"[a-z]:", executable.drive, re.I):
            return None
        if executable.suffix.casefold() != ".exe" or executable.stem.casefold() in _COMMAND_TOOLS:
            return None
        target = executable.resolve(strict=True)
        if not re.fullmatch(r"[a-z]:", target.drive, re.I):
            return None
        if os.name == "nt" and ctypes.windll.kernel32.GetDriveTypeW(target.anchor) != 3:
            return None
        if target.suffix.casefold() != ".exe" or target.stem.casefold() in _COMMAND_TOOLS or not target.is_file():
            return None
        if target.is_relative_to(self._windows):
            return target if target.name.casefold() in _SAFE_WINDOWS_APPS else None
        return target if any(target.is_relative_to(root) for root in self._app_roots) else None

    def _app_icon(self, url):
        try:
            uri = urlsplit(url)
            if uri.scheme != "file" or uri.netloc or uri.query or uri.fragment:
                return None
            path = Path(url2pathname(uri.path)).resolve(strict=True)
            return path if path.parent == self._icon_cache and path.suffix.casefold() == ".png" else None
        except (OSError, RuntimeError, ValueError):
            return None

    def catalog(self):
        items = []
        for identifier, entry in sorted(self._items.items(), key=lambda pair: (pair[1].category, pair[1].name.casefold())):
            public = {"id": identifier, "name": entry.name, "category": entry.category}
            if entry.icon is not None:
                public["icon"] = f"{SHORTCUT_PATH}/icon?id={identifier}"
            items.append(public)
        return {"items": items}

    def icon(self, identifier):
        entry = self._items.get(identifier)
        if entry is None or entry.icon is None:
            return None
        try:
            path = entry.icon.resolve(strict=True)
            if path.parent != self._icon_cache:
                return None
            with path.open("rb") as file:
                data = file.read(ICON_LIMIT + 1)
            if len(data) <= ICON_LIMIT and data.startswith(b"\x89PNG\r\n\x1a\n"):
                return data
        except (OSError, RuntimeError, ValueError):
            pass
        return None

    def launch(self, payload):
        identifier = payload.get("id")
        if set(payload) != {"id"} or not isinstance(identifier, str) or _ID.fullmatch(identifier) is None:
            return 400, {"error": "Atalho inválido."}
        entry = self._items.get(identifier)
        if entry is None:
            return 404, {"error": "O atalho está indisponível. Atualize a lista no celular."}
        try:
            if entry.kind == "appx":
                subprocess.Popen(
                    [str(self._windows / "explorer.exe"), entry.target],
                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
                )
            elif entry.kind == "folder":
                directory = Path(entry.target)
                if directory.resolve(strict=True) != directory or not directory.is_dir():
                    raise OSError
                os.startfile(str(directory))
            else:
                target = self._installed_exe(entry.target)
                if target is None or str(target) != entry.target:
                    raise OSError
                subprocess.Popen([str(target)], cwd=str(target.parent))
        except (OSError, RuntimeError, ValueError):
            return 409, {"error": "O Windows não conseguiu abrir esse atalho."}
        return 200, {"message": f"Solicitação para abrir {entry.name} enviada ao PC."}
