import asyncio
import base64
import ctypes
from ctypes import wintypes
import difflib
import gc
import hashlib
import unicodedata
import json
import os
from pathlib import Path
from queue import Empty, Full, Queue
import shutil
import shlex
import subprocess
import sys
import tempfile
import threading
from time import monotonic

from PySide6.QtCore import QEvent, QObject, Qt, QTimer, QUrl, Signal, Slot
from PySide6.QtGui import QColor, QDesktopServices, QFont, QFontDatabase, QIcon, QSurfaceFormat
from PySide6.QtQuick import QQuickView
from PySide6.QtQuickControls2 import QQuickStyle
from PySide6.QtWidgets import QApplication, QMenu, QSystemTrayIcon
from shiboken6 import delete as delete_qt

from apps import discover_apps
from assistant import Assistant
from assistant_ui import AssistantDialog
from gaming_windows import GamingControls
from phone import PhoneServer
from phone_shortcuts import PhoneShortcuts
from screenshot import DesktopScreenshot
from telemetry import GpuSampler, sample_gaming
from utility_controller import UtilityController
from utility_data import DownloadSampler, HardwareSampler, downloads_folder, privacy_activity, weather_worker
from config import (
    APP_DIR,
    CONFIG_PATH,
    get_installed_version,
    install_cli_cmds,
    is_startup_enabled,
    load_config,
    save_config,
    set_startup_enabled,
)
from update_ui import UpdateCenter

if getattr(sys, "frozen", False):
    RESOURCE_ROOT = Path(getattr(sys, "_MEIPASS", Path(sys.executable).parent))
    HERE = RESOURCE_ROOT / "windows"
else:
    HERE = Path(__file__).resolve().parent
    RESOURCE_ROOT = HERE.parent


class _LastInputInfo(ctypes.Structure):
    _fields_ = [("size", wintypes.UINT), ("tick", wintypes.DWORD)]


def _idle_from_ticks(now_ms, input_ms):
    elapsed_ms = (now_ms - input_ms) & 0xFFFFFFFF
    # A future injected event looks like a nearly full cycle after DWORD wrap.
    return elapsed_ms / 1000 if elapsed_ms < 0x80000000 else None


def _windows_idle_seconds():
    if os.name != "nt":
        return None
    try:
        last_input = ctypes.windll.user32.GetLastInputInfo
        last_input.argtypes = (ctypes.POINTER(_LastInputInfo),)
        last_input.restype = wintypes.BOOL
        ticks = ctypes.windll.kernel32.GetTickCount64
        ticks.argtypes = ()
        ticks.restype = ctypes.c_uint64
        info = _LastInputInfo(ctypes.sizeof(_LastInputInfo), 0)
        if last_input(ctypes.byref(info)):
            return _idle_from_ticks(ticks(), info.tick)
    except (AttributeError, OSError):
        pass
    return None


class Bridge(QObject):
    # The QML layer listens for this signal when refreshing the app launcher.
    # Without declaring it, QQuickView fails while loading Dot.qml on Windows.
    appsChanged = Signal("QVariantList")
    filesFound = Signal("QVariantList")
    updated = Signal("QVariantMap")
    utilityUpdated = Signal("QVariantMap")
    utilityWeather = Signal("QVariantMap")
    utilityRequested = Signal()
    configChanged = Signal("QVariantMap")
    launcherTriggered = Signal(str)
    updateAvailable = Signal(str)
    updateProgress = Signal("QVariantMap")
    updateFinished = Signal()
    focused = Signal(bool)
    storm = Signal(str)
    preview = Signal()
    unlocked = Signal()
    on_apply_update = None
    on_set_launcher_focus = None
    on_set_pinned_team = None

    def __init__(self):
        super().__init__()
        self.phone_media_commands = Queue(maxsize=8)
        self.phone_artwork = None
        self.phone_shortcuts = None
        self._app_refresh_lock = threading.Lock()

    def queue_phone_media(self, action, track, position):
        try:
            self.phone_media_commands.put_nowait((action, track, position, monotonic()))
            return True
        except Full:
            return False

    @Slot(str, str)
    def act(self, command, player):
        urls = {"discord": "discord://", "steam": "steam://open/main",
                "music": "https://music.youtube.com",
                "playlists": "https://music.youtube.com/library/playlists"}
        if command in urls:
            QDesktopServices.openUrl(QUrl(urls[command]))
        elif command == "files":
            subprocess.Popen(["explorer.exe", str(Path.home())])
        elif command == "config":
            if getattr(sys, "frozen", False):
                subprocess.Popen([str(Path(sys.executable).with_name("Island Config.exe"))])
            else:
                subprocess.Popen([sys.executable, str(HERE / "config_app.py")])
        elif command == "lock_screen":
            if os.name == "nt":
                ctypes.windll.user32.LockWorkStation()
        elif command == "open_downloads":
            dl = Path.home() / "Downloads"
            if dl.exists():
                os.startfile(str(dl))
        elif command == "open_documents":
            docs = Path.home() / "Documents"
            if docs.exists():
                os.startfile(str(docs))
        elif command == "logs":
            if getattr(sys, "frozen", False):
                subprocess.Popen([str(Path(sys.executable).with_name("Island Config.exe")), "--logs"])
            else:
                subprocess.Popen([sys.executable, str(HERE / "config_app.py"), "--logs"])
        elif command == "apply_update":
            if self.on_apply_update:
                self.on_apply_update()
        elif command == "open_player" and player:
            _focus_player_app(player)
        elif player and command in ("Next", "Previous", "PlayPause", "loop"):
            threading.Thread(target=lambda: asyncio.run(control(command, player)), daemon=True).start()

    @Slot(float, str)
    def seek(self, seconds, player):
        if not player:
            return
        threading.Thread(
            target=lambda: asyncio.run(seek_to(seconds, player)),
            daemon=True,
        ).start()


    @Slot()
    def refresh_apps(self):
        if not self._app_refresh_lock.acquire(blocking=False):
            return

        def worker():
            try:
                try:
                    apps = discover_apps()
                except Exception:
                    apps = []
                self.appsChanged.emit(apps)
                if self.phone_shortcuts is not None:
                    self.phone_shortcuts.refresh(apps)
            finally:
                self._app_refresh_lock.release()
        threading.Thread(target=worker, daemon=True).start()

    @Slot(bool)
    def setLauncherFocus(self, enabled):
        if self.on_set_launcher_focus:
            self.on_set_launcher_focus(bool(enabled))

    @Slot(str)
    def setScoreboardTeam(self, team):
        if self.on_set_pinned_team:
            self.on_set_pinned_team(str(team or ""))

    @Slot(str)
    def copyText(self, text):
        cb = QApplication.clipboard()
        if cb and text is not None:
            cb.setText(str(text))

    @Slot(str)
    def openUrl(self, url):
        if url:
            QDesktopServices.openUrl(QUrl(str(url)))

    @Slot(str)
    def openPath(self, path_str):
        try:
            target = Path(str(path_str or ""))
            if target.exists():
                os.startfile(str(target))
        except OSError:
            pass

    @staticmethod
    def _fold(text):
        nfkd = unicodedata.normalize("NFKD", str(text or "").lower())
        return "".join(ch for ch in nfkd if not unicodedata.combining(ch))

    @Slot(str)
    def searchFiles(self, query):
        q = self._fold(query).strip()
        if len(q) < 2:
            self.filesFound.emit([])
            return

        def worker():
            scored = []
            home = Path.home()
            roots = [
                ("Área de Trabalho", home / "Desktop"),
                ("Documentos", home / "Documents"),
                ("Downloads", home / "Downloads"),
                ("Imagens", home / "Pictures"),
                ("Músicas", home / "Music"),
                ("Vídeos", home / "Videos"),
            ]
            skip = {"node_modules", ".git", "__pycache__", ".venv", "venv"}
            for label, root in roots:
                if not root.exists():
                    continue
                try:
                    for cur, dirs, files in os.walk(root):
                        rel_parts = Path(cur).relative_to(root).parts
                        if len(rel_parts) >= 3:
                            dirs[:] = []
                        else:
                            dirs[:] = [d for d in dirs if not d.startswith(".") and d.lower() not in skip]
                        for name in files:
                            if name.startswith("."):
                                continue
                            nf = self._fold(name)
                            score = 0
                            if nf.startswith(q):
                                score = 95
                            elif q in nf:
                                score = 85
                            elif len(q) >= 4:
                                stem = self._fold(Path(name).stem)
                                ratio = difflib.SequenceMatcher(None, q, stem[:max(len(q) + 3, len(q))]).ratio()
                                if ratio >= 0.72:
                                    score = int(ratio * 78)
                            if score > 0:
                                full = Path(cur) / name
                                scored.append((score, {
                                    "name": name,
                                    "folder": label,
                                    "path": str(full),
                                    "kind": "file",
                                }))
                except OSError:
                    continue
            scored.sort(key=lambda item: item[0], reverse=True)
            self.filesFound.emit([item[1] for item in scored[:5]])

        threading.Thread(target=worker, daemon=True).start()

    @Slot(str, str)
    def openApp(self, command, arguments=""):
        self.open_app(command, arguments)

    @Slot(str, str)
    def open_app(self, command, arguments=""):
        try:
            cmd = str(command or "").strip()
            if not cmd:
                return
            if cmd.startswith("shell:"):
                subprocess.Popen(["explorer.exe", cmd])
                return
            if "://" in cmd:
                QDesktopServices.openUrl(QUrl(cmd))
                return
            executable = Path(cmd)
            if executable.exists():
                extra = shlex.split(arguments, posix=False) if arguments else []
                subprocess.Popen(
                    [str(executable), *extra],
                    cwd=str(executable.parent),
                )
                return
            if "!" in cmd:
                subprocess.Popen(["explorer.exe", f"shell:AppsFolder\\{cmd}"])
        except (OSError, ValueError):
            pass


def _focus_player_app(player):
    if os.name != "nt" or not player:
        return
    if "!" in player:
        subprocess.Popen(["explorer.exe", f"shell:AppsFolder\\{player}"])
        return
    proc_name = Path(player).stem.lower()
    if not proc_name:
        return
    script = (
        "Add-Type @'\n"
        "using System; using System.Runtime.InteropServices;\n"
        "public class Win32 { [DllImport(\"user32.dll\")] public static extern bool SetForegroundWindow(IntPtr h);\n"
        "[DllImport(\"user32.dll\")] public static extern bool ShowWindow(IntPtr h, int n); }\n"
        "'@; $p = Get-Process | Where-Object { $_.ProcessName.ToLower() -eq '"
        + proc_name.replace("'", "''")
        + "' -and $_.MainWindowHandle -ne 0 } | Select-Object -First 1; "
        "if ($p) { [Win32]::ShowWindow($p.MainWindowHandle, 9) | Out-Null; [Win32]::SetForegroundWindow($p.MainWindowHandle) | Out-Null }"
    )
    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    subprocess.Popen(
        ["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script],
        creationflags=flags,
    )


async def seek_to(seconds, player, session=None):
    from winsdk.windows.media.control import GlobalSystemMediaTransportControlsSessionManager as Manager
    try:
        if session is None:
            session = (await Manager.request_async()).get_current_session()
        if session and session.source_app_user_model_id == player:
            ticks = max(0, int(float(seconds) * 10_000_000))
            await session.try_change_playback_position_async(ticks)
    except (OSError, RuntimeError, ValueError):
        pass


async def control(command, player, session=None):
    from winsdk.windows.media import MediaPlaybackAutoRepeatMode
    from winsdk.windows.media.control import GlobalSystemMediaTransportControlsSessionManager as Manager
    try:
        if session is None:
            session = (await Manager.request_async()).get_current_session()
        if session and session.source_app_user_model_id == player:
            if command == "PlayPause":
                playback = session.get_playback_info()
                if not playback.controls.is_play_pause_toggle_enabled:
                    command = "pause" if int(playback.playback_status) == 4 else "play"
            if command == "loop":
                current = getattr(session.get_playback_info(), "auto_repeat_mode", None)
                target = (
                    MediaPlaybackAutoRepeatMode.NONE
                    if current == MediaPlaybackAutoRepeatMode.TRACK
                    else MediaPlaybackAutoRepeatMode.TRACK
                )
                await session.try_change_auto_repeat_mode_async(target)
                return
            actions = {"Next": session.try_skip_next_async,
                       "Previous": session.try_skip_previous_async,
                       "PlayPause": session.try_toggle_play_pause_async,
                       "play": session.try_play_async,
                       "pause": session.try_pause_async}
            await actions[command]()
    except (OSError, RuntimeError):
        pass


async def _read_thumbnail(props, art_path):
    from winsdk.windows.storage.streams import DataReader
    thumb = getattr(props, "thumbnail", None)
    if not thumb:
        return "", b""
    try:
        stream = await thumb.open_read_async()
        size = int(stream.size)
        if size <= 0 or size > 8 * 1024 * 1024:
            return "", b""
        reader = DataReader(stream.get_input_stream_at(0))
        await reader.load_async(size)
        buf = bytearray(size)
        reader.read_bytes(buf)
        art_path.parent.mkdir(parents=True, exist_ok=True)
        data = bytes(buf)
        art_path.write_bytes(data)
        return art_path.resolve().as_uri(), data
    except (OSError, RuntimeError, ValueError):
        return "", b""


def _artwork_type(data):
    if data.startswith(b"\x89PNG\r\n\x1a\n"):
        return "image/png"
    if data.startswith(b"\xff\xd8\xff"):
        return "image/jpeg"
    if data.startswith((b"GIF87a", b"GIF89a")):
        return "image/gif"
    if data.startswith(b"RIFF") and data[8:12] == b"WEBP":
        return "image/webp"
    return ""


def _phone_media_controls(playback, playing, length, position):
    controls = playback.controls
    return {
        "playPause": controls.is_play_pause_toggle_enabled or (
            controls.is_pause_enabled if playing else controls.is_play_enabled
        ),
        "previous": controls.is_previous_enabled,
        "next": controls.is_next_enabled,
        "repeat": controls.is_repeat_enabled,
        "seek": controls.is_playback_position_enabled
        and 0 < length < 2**53 / 1_000_000 and position <= length + 2,
    }


async def _run_phone_media_command(commands, session, media, playback):
    try:
        action, track, position, enqueued = commands.get_nowait()
    except Empty:
        return
    if monotonic() - enqueued > 5 or track != media["track"] or not media["phoneControls"].get(action):
        return
    player = media["service"]
    if action == "seek":
        if position <= media["length"]:
            await seek_to(position, player, session)
        return
    actions = {"next": "Next", "previous": "Previous", "repeat": "loop", "playPause": "PlayPause"}
    command = actions[action]
    if action == "playPause" and not playback.controls.is_play_pause_toggle_enabled:
        command = "pause" if media["playing"] else "play"
    await control(command, player, session)


def _query_bluetooth_batteries():
    if os.name != "nt":
        return []
    ps_script = (
        "[Console]::OutputEncoding = [Text.Encoding]::UTF8\n"
        "$ErrorActionPreference = 'SilentlyContinue'\n"
        "$res = @()\n"
        "$devs = Get-PnpDevice -PresentOnly | Where-Object { $_.InstanceId -like 'BTH*' }\n"
        "foreach ($d in $devs) {\n"
        "  $conn = Get-PnpDeviceProperty -InstanceId $d.InstanceId -KeyName '{83DA6326-97A6-4088-9453-A1923F573B29} 15'\n"
        "  if (-not $conn -or $conn.Data -ne $true) { continue }\n"
        "  $bat = Get-PnpDeviceProperty -InstanceId $d.InstanceId -KeyName '{104EA319-6EE2-4701-BD47-8DDBF425BBE5} 2'\n"
        "    $name = [string]$d.FriendlyName\n"
        "    if ([string]::IsNullOrWhiteSpace($name)) { continue }\n"
        "    $name = $name -replace '\\s+Hands-Free.*$', '' -replace '\\s+Stereo$', ''\n"
        "    $pct = $null\n"
        "    if ($bat -and $null -ne $bat.Data -and [int]$bat.Data -ge 0 -and [int]$bat.Data -le 100) { $pct = [int]$bat.Data }\n"
        "    $res += [PSCustomObject]@{ name = $name; battery = $pct; kind = 'bt' }\n"
        "}\n"
        "if ($res.Count -eq 0) { '[]' } else { $res | ConvertTo-Json -Compress }\n"
    )
    encoded = base64.b64encode(ps_script.encode("utf-16-le")).decode("ascii")
    try:
        out = subprocess.run(
            ["powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=8,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        data = json.loads(out.stdout.strip() or "[]")
        if isinstance(data, dict):
            data = [data]
        devices = {}
        for device in data:
            if not isinstance(device, dict) or not device.get("name"):
                continue
            key = device["name"].casefold()
            if key not in devices or device.get("battery") is not None:
                devices[key] = device
        return list(devices.values())
    except (OSError, ValueError, subprocess.TimeoutExpired):
        return []


async def monitor(bridge, stopping):
    import psutil
    from winsdk.windows.media.control import GlobalSystemMediaTransportControlsSessionManager as Manager
    art_dir = APP_DIR / "media-art"
    last_track = ""
    last_art = ""
    last_artwork = None
    bt_lock = threading.Lock()
    bt_devices = []

    def bt_worker():
        nonlocal bt_devices
        while not stopping.is_set():
            found = _query_bluetooth_batteries()
            with bt_lock:
                bt_devices = found
            stopping.wait(8)

    threading.Thread(target=bt_worker, daemon=True).start()

    while not stopping.is_set():
        media = {}
        phone_artwork = None
        try:
            session = (await Manager.request_async()).get_current_session()
            if session:
                props = await session.try_get_media_properties_async()
                clock = session.get_timeline_properties()
                album = getattr(props, "album_title", "") or ""
                track_key = json.dumps([session.source_app_user_model_id, props.title, props.artist, album])
                digest = hashlib.sha256(track_key.encode("utf-8")).hexdigest()[:20]
                if track_key != last_track or not last_art:
                    last_art, data = await _read_thumbnail(props, art_dir / f"{digest}.img")
                    mime = _artwork_type(data)
                    last_artwork = (digest, data, mime) if mime else None
                    last_track = track_key
                playback = session.get_playback_info()
                repeat_mode = getattr(playback, "auto_repeat_mode", None)
                loop_name = "Track" if repeat_mode == 2 else ("List" if repeat_mode == 1 else "None")
                playing = int(playback.playback_status) == 4
                length = clock.end_time.total_seconds()
                position = clock.position.total_seconds()
                phone_artwork = last_artwork
                media = dict(service=session.source_app_user_model_id, title=props.title,
                             artist=props.artist,
                             album=album,
                             art=last_art,
                             loop=loop_name,
                             playing=playing,
                             length=length,
                             position=position,
                             track=digest,
                             phoneArt=f"/api/v1/media/art?track={digest}" if phone_artwork else "",
                             phoneControls=_phone_media_controls(playback, playing, length, position))
                await _run_phone_media_command(bridge.phone_media_commands, session, media, playback)
        except (OSError, RuntimeError):
            pass
        bridge.phone_artwork = phone_artwork
        battery = psutil.sensors_battery()
        pc_pct = round(battery.percent) if battery else 100
        with bt_lock:
            current_bt = list(bt_devices)
        devices = ([{"name": "Computador", "battery": pc_pct, "kind": "pc"}] if battery else []) + [
            device for device in current_bt if device.get("battery") is not None]
        if not devices:
            devices = [{"name": "Computador", "battery": pc_pct, "kind": "pc"}]
        gaming_enabled = bool(load_config().get("gaming", {}).get("enabled", True))
        gaming_info = sample_gaming(gaming_enabled)
        bridge.updated.emit(dict(media=media,
                                 battery=pc_pct,
                                 devices=devices,
                                 bluetoothDevices=current_bt,
                                 gaming=gaming_info,
                                 low=bool(battery and not battery.power_plugged and battery.percent <= 15)))
        await asyncio.sleep(1)


def monitor_utilities(bridge, stopping):
    import psutil
    downloads = DownloadSampler()
    hardware = HardwareSampler(GpuSampler())
    while not stopping.is_set():
        settings = load_config().get("utilities", {})
        state = {}
        try:
            state["downloads"] = downloads.sample(downloads_folder())
        except (OSError, ValueError):
            state["downloads"] = {"available": False, "items": []}
        try:
            state["hardware"] = hardware.sample()
        except (OSError, ValueError, psutil.Error):
            state["hardware"] = {}
        try:
            state["privacy"] = privacy_activity() if settings.get("privacy_indicators", True) else {}
        except (OSError, ValueError):
            state["privacy"] = {}
        bridge.utilityUpdated.emit(state)
        stopping.wait(2)


_SINGLETON_MUTEX = None
_WAKE_EVENT = None
_ACK_EVENT = None


def _acquire_single_instance():
    global _SINGLETON_MUTEX, _WAKE_EVENT, _ACK_EVENT
    if os.name != "nt":
        return True
    import ctypes
    import time
    kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    wake_name = "Local\\RafaStuffRoomsIslandWake"
    ack_name = "Local\\RafaStuffRoomsIslandAck"
    for attempt in range(2):
        handle = kernel32.CreateMutexW(None, False, "Local\\RafaStuffRoomsIslandMutex")
        if not handle:
            return True
        if ctypes.get_last_error() != 183:  # Not ERROR_ALREADY_EXISTS
            _SINGLETON_MUTEX = handle
            _WAKE_EVENT = kernel32.CreateEventW(None, False, False, wake_name)
            _ACK_EVENT = kernel32.CreateEventW(None, False, False, ack_name)
            return True
        kernel32.CloseHandle(handle)
        if attempt == 0:
            wake = kernel32.CreateEventW(None, False, False, wake_name)
            ack = kernel32.CreateEventW(None, False, False, ack_name)
            if wake and ack:
                kernel32.ResetEvent(ack)
                kernel32.SetEvent(wake)
                rc = kernel32.WaitForSingleObject(ack, 900)
                kernel32.CloseHandle(wake)
                kernel32.CloseHandle(ack)
                if rc == 0:  # WAIT_OBJECT_0: existing healthy instance woke up
                    return False
            # Existing instance did not respond; clean up hung Island.exe and restart
            try:
                import psutil
                my_pid = os.getpid()
                for proc in psutil.process_iter(["pid", "name"]):
                    try:
                        if proc.info["pid"] != my_pid and (proc.info.get("name") or "").lower() == "island.exe":
                            proc.kill()
                    except (psutil.NoSuchProcess, psutil.AccessDenied, OSError):
                        pass
                time.sleep(0.3)
            except Exception:
                return False
    return False


class _ViewGuard(QObject):
    def __init__(self, view, on_keep_alive):
        super().__init__(view)
        self._view = view
        self._on_keep_alive = on_keep_alive
        self.quitting = False

    def eventFilter(self, obj, event):
        if obj is self._view and event.type() == QEvent.Close and not self.quitting:
            event.ignore()
            root = self._view.rootObject()
            if root:
                root.setProperty("open", False)
            self._on_keep_alive()
            return True
        return super().eventFilter(obj, event)


def main():
    smoke = "--smoke" in sys.argv
    if getattr(sys, "frozen", False):
        try:
            os.chdir(str(Path(sys.executable).resolve().parent))
        except OSError:
            pass
    if not smoke and not _acquire_single_instance():
        return 0
    QQuickStyle.setStyle("Basic")
    fmt = QSurfaceFormat.defaultFormat()
    fmt.setAlphaBufferSize(8)
    fmt.setSwapInterval(1)
    QSurfaceFormat.setDefaultFormat(fmt)
    app = QApplication(sys.argv)
    app.setOrganizationName("Rafa Stuff Rooms")
    app.setApplicationName("Island")
    app.setQuitOnLastWindowClosed(False)
    font_path = RESOURCE_ROOT / "island" / "fonts" / "PlusJakartaSans.ttf"
    if font_path.is_file():
        font_id = QFontDatabase.addApplicationFont(str(font_path))
        families = QFontDatabase.applicationFontFamilies(font_id) if font_id >= 0 else []
        if families:
            app.setFont(QFont(families[0], 10))
    settings = load_config()
    if not smoke and settings.get("appearance", {}).get("start_with_windows", False):
        set_startup_enabled(True)
    ui = Path(sys.argv[sys.argv.index("--ui-dir") + 1]) / "island"
    shutil.copytree(RESOURCE_ROOT / "island", ui)
    dot = ui / "Dot.qml"
    dot.write_text(dot.read_text(encoding="utf-8").replace(
        "import org.kde.kirigami as K", 'import "compat" as K'), encoding="utf-8")
    shutil.copytree(HERE / "compat", ui / "compat")
    shutil.copyfile(HERE / "DiscordRing.qml", ui / "DiscordRing.qml")
    bridge = Bridge()
    utilities = UtilityController(settings.get("utilities", {}))
    view = QQuickView()
    view.setColor(QColor("transparent"))
    view.setFlags(Qt.Tool | Qt.FramelessWindowHint | Qt.WindowStaysOnTopHint)
    installed_version = get_installed_version()
    view.rootContext().setContextProperty("islandBridge", bridge)
    view.rootContext().setContextProperty("islandUtilities", utilities)
    view.rootContext().setContextProperty("islandConfig", settings)
    view.rootContext().setContextProperty("islandVersion", installed_version)
    view.rootContext().setContextProperty("islandSmokeTest", smoke)
    view.setResizeMode(QQuickView.SizeViewToRootObject)
    view.setSource(QUrl.fromLocalFile(str(dot)))
    if smoke:
        try:
            if view.status() != QQuickView.Status.Ready or view.rootObject() is None:
                for error in view.errors():
                    print(error.toString(), file=sys.stderr, flush=True)
                return 1
            snapshot = json.loads(view.rootObject().property("phoneSnapshot"))
            root = view.rootObject()
            for page in range(1, 10):
                root.setProperty("utilityPage", page)
                app.processEvents()
            root.setProperty("utilityPage", 0)
            return 0 if snapshot.get("protocol") == 1 and (ui / "phone.html").is_file() else 1
        finally:
            # Destroy the QML engine and its exposed bridge before QApplication.
            delete_qt(view)
            delete_qt(utilities)
            delete_qt(bridge)
            app.shutdown()
    if not view.rootObject():
        errors = view.errors()
        detail = "\\n".join(error.toString() for error in errors) or "O QML não criou a janela principal."
        print(f"Island startup error:\\n{detail}", file=sys.stderr, flush=True)
        try:
            from PySide6.QtWidgets import QMessageBox
            QMessageBox.critical(
                None,
                "Island",
                "A Island não conseguiu iniciar.\\n\\n" + detail,
            )
        except Exception:
            pass
        return 1

    bridge.phone_shortcuts = PhoneShortcuts()
    # QQuickView não fica visível automaticamente no porte Windows.
    # Sem esta chamada o processo e o ícone da bandeja podem existir,
    # mas a Island não aparece na tela.
    launcher_focus_active = False
    phone = None
    force_phone_mode = False
    desktop_hidden = False
    last_fg_hwnd = 0
    _dwmapi = ctypes.WinDLL("dwmapi") if os.name == "nt" else None
    _skip_z_classes = {
        "Progman",
        "WorkerW",
        "Shell_TrayWnd",
        "Shell_SecondaryTrayWnd",
        "Windows.UI.Core.CoreWindow",
        "EdgeUiInputTopWndClass",
        "TopLevelWindowForOverflowXamlIsland",
        "Xaml_WindowedPopupClass",
    }

    def _reposition():
        screen = app.primaryScreen()
        if not screen:
            return
        rect = screen.geometry()
        position = settings.get("appearance", {}).get("position", "top-center")
        x = rect.x() + (rect.width() - view.width()) // 2
        if position == "top-left":
            x = rect.x() + 24
        elif position == "top-right":
            x = rect.right() - view.width() - 24
        if view.x() != x or view.y() != rect.y():
            view.setPosition(x, rect.y())

    def ensure_topmost(force=False):
        nonlocal last_fg_hwnd
        if desktop_hidden or os.name != "nt":
            return
        try:
            from ctypes import wintypes
            if not view.isVisible():
                view.show()
                force = True
            _reposition()
            hwnd = int(view.winId())
            if not hwnd:
                return
            user32 = ctypes.windll.user32
            ex_style = user32.GetWindowLongW(hwnd, -20)
            was_topmost = bool(ex_style & 0x00000008)
            target_bits = 0x00000008 if launcher_focus_active else 0x08000008
            if launcher_focus_active:
                if (ex_style & 0x08000000) or not was_topmost:
                    user32.SetWindowLongW(hwnd, -20, (ex_style & ~0x08000000) | 0x00000008)
            elif (ex_style & target_bits) != target_bits:
                user32.SetWindowLongW(hwnd, -20, ex_style | target_bits)

            fg = user32.GetForegroundWindow()
            fg_changed = bool(fg and fg != last_fg_hwnd and fg != hwnd)
            if fg:
                last_fg_hwnd = fg

            covered = False
            our_rect = wintypes.RECT()
            if user32.GetWindowRect(hwnd, ctypes.byref(our_rect)):
                my_pid = os.getpid()
                prev = user32.GetWindow(hwnd, 3)  # GW_HWNDPREV
                steps = 0
                r = wintypes.RECT()
                pid_val = wintypes.DWORD()
                cloaked = wintypes.DWORD()
                cls_buf = ctypes.create_unicode_buffer(48)
                while prev and steps < 15:
                    steps += 1
                    if user32.IsWindowVisible(prev):
                        user32.GetWindowThreadProcessId(prev, ctypes.byref(pid_val))
                        if pid_val.value and pid_val.value != my_pid:
                            is_cloaked = False
                            if _dwmapi is not None:
                                if _dwmapi.DwmGetWindowAttribute(prev, 14, ctypes.byref(cloaked), ctypes.sizeof(cloaked)) == 0:
                                    is_cloaked = cloaked.value != 0
                            if not is_cloaked and user32.GetWindowRect(prev, ctypes.byref(r)):
                                if (r.right > our_rect.left and r.left < our_rect.right
                                        and r.bottom > our_rect.top and r.top < our_rect.bottom):
                                    user32.GetClassNameW(prev, cls_buf, 48)
                                    if cls_buf.value not in _skip_z_classes:
                                        covered = True
                                        break
                    prev = user32.GetWindow(prev, 3)

            flags = 0x0001 | 0x0002 | 0x0400 | (0 if launcher_focus_active else 0x0010)
            if covered or not was_topmost:
                user32.SetWindowPos(hwnd, -2, 0, 0, 0, 0, flags)  # HWND_NOTOPMOST
                user32.SetWindowPos(hwnd, -1, 0, 0, 0, 0, flags)  # HWND_TOPMOST
            elif force or fg_changed:
                user32.SetWindowPos(hwnd, -1, 0, 0, 0, 0, flags)
        except Exception:
            pass

    view_guard = _ViewGuard(view, ensure_topmost)
    view.installEventFilter(view_guard)
    app.aboutToQuit.connect(lambda: setattr(view_guard, "quitting", True))

    def set_launcher_focus(enabled):
        nonlocal launcher_focus_active
        if desktop_hidden:
            return
        launcher_focus_active = bool(enabled)
        if "--smoke" in sys.argv:
            return
        ensure_topmost()
        if launcher_focus_active and os.name == "nt":
            try:
                user32 = ctypes.windll.user32
                kernel32 = ctypes.windll.kernel32
                hwnd = int(view.winId())
                if hwnd:
                    fg = user32.GetForegroundWindow()
                    fg_tid = user32.GetWindowThreadProcessId(fg, None) if fg else 0
                    cur_tid = kernel32.GetCurrentThreadId()
                    attached = False
                    if fg_tid and fg_tid != cur_tid:
                        attached = bool(user32.AttachThreadInput(fg_tid, cur_tid, True))
                    user32.BringWindowToTop(hwnd)
                    user32.SetForegroundWindow(hwnd)
                    user32.SetFocus(hwnd)
                    if attached:
                        user32.AttachThreadInput(fg_tid, cur_tid, False)
                view.requestActivate()
            except Exception:
                pass

    bridge.on_set_launcher_focus = set_launcher_focus

    if "--smoke" not in sys.argv:
        install_cli_cmds()
        view.show()
        ensure_topmost(True)
        topmost_timer = QTimer()
        topmost_timer.timeout.connect(ensure_topmost)
        topmost_timer.start(250)

        prev_keys = set()
        watch_vks = list(range(0x41, 0x5B)) + list(range(0x30, 0x3A))

        def poll_desktop_keys():
            nonlocal prev_keys
            if desktop_hidden or os.name != "nt" or launcher_focus_active:
                prev_keys.clear()
                return
            try:
                user32 = ctypes.windll.user32
                fg = user32.GetForegroundWindow()
                if not fg:
                    prev_keys.clear()
                    return
                buf = ctypes.create_unicode_buffer(64)
                user32.GetClassNameW(fg, buf, 64)
                if buf.value not in ("Progman", "WorkerW"):
                    prev_keys.clear()
                    return
                if any(user32.GetAsyncKeyState(m) & 0x8000 for m in (0x11, 0x12, 0x5B, 0x5C)):
                    prev_keys.clear()
                    return
                down = {vk for vk in watch_vks if user32.GetAsyncKeyState(vk) & 0x8000}
                fresh = down - prev_keys
                prev_keys = down
                if fresh:
                    vk = min(fresh)
                    set_launcher_focus(True)
                    bridge.launcherTriggered.emit(chr(vk).lower())
            except Exception:
                pass

        desktop_key_timer = QTimer()
        desktop_key_timer.timeout.connect(poll_desktop_keys)
        desktop_key_timer.start(60)
        QTimer.singleShot(0, bridge.refresh_apps)
        app_refresh_timer = QTimer()
        app_refresh_timer.timeout.connect(bridge.refresh_apps)
        app_refresh_timer.start(3 * 60 * 1000)

    def place(*args):
        _reposition()
        ensure_topmost(True)

    view.widthChanged.connect(place)
    view.heightChanged.connect(place)
    app.primaryScreenChanged.connect(place)
    app.screenAdded.connect(place)
    place()

    if "--smoke" not in sys.argv and os.name == "nt" and _WAKE_EVENT:
        kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)

        def poll_wake_event():
            if kernel32.WaitForSingleObject(_WAKE_EVENT, 0) == 0:
                if _ACK_EVENT:
                    kernel32.SetEvent(_ACK_EVENT)
                if desktop_hidden:
                    return
                view.show()
                place()
                root = view.rootObject()
                if root:
                    root.reveal()

        wake_timer = QTimer()
        wake_timer.timeout.connect(poll_wake_event)
        wake_timer.start(150)
    app_icon = QIcon(str(ui / "island-icon.svg"))
    app.setWindowIcon(app_icon)
    tray = QSystemTrayIcon(app_icon)
    menu = QMenu()
    assistant = Assistant(APP_DIR)
    assistant_dialog = AssistantDialog(assistant)
    screenshot = DesktopScreenshot(app)
    phone_action = menu.addAction("Modo celular (USB) · manter ilha oculta")
    phone_action.setCheckable(True)
    phone_timer = QTimer()

    def sync_phone():
        nonlocal desktop_hidden
        if phone is not None:
            root = view.rootObject()
            idle_seconds = _windows_idle_seconds()
            root.setProperty("phoneIdleSeconds", idle_seconds if idle_seconds is not None else -1.0)
            phone.snapshot = root.property("phoneSnapshot").encode("utf-8")
            phone.artwork = bridge.phone_artwork
        hide = force_phone_mode or (phone is not None and phone.android_connected())
        if hide == desktop_hidden:
            return
        if hide and launcher_focus_active:
            set_launcher_focus(False)
        desktop_hidden = hide
        if hide:
            view.hide()
        else:
            view.show()
            ensure_topmost(True)

    def start_phone():
        nonlocal phone
        if phone is None:
            try:
                gaming = GamingControls(capture_screen=screenshot.capture)
                phone = PhoneServer(
                    ui / "phone.html", bridge.queue_phone_media, assistant, gaming,
                    shortcuts=bridge.phone_shortcuts,
                )
            except OSError as exc:
                return str(exc)
            sync_phone()
            phone.start()
            phone_timer.start(1000)
        return ""

    def toggle_phone(enabled):
        nonlocal force_phone_mode
        if enabled:
            error = start_phone()
            if error:
                phone_action.setChecked(False)
                tray.showMessage("Island", f"Falha ao iniciar o modo celular: {error}")
                return
        force_phone_mode = enabled
        sync_phone()

    phone_timer.timeout.connect(sync_phone)
    phone_action.triggered.connect(toggle_phone)
    start_phone()
    ver_action = menu.addAction(f"Versão instalada: v{installed_version}")
    ver_action.setEnabled(False)
    menu.addSeparator()
    menu.addAction("Abrir Island Config", lambda: bridge.act("config", ""))
    def show_utilities():
        bridge.utilityRequested.emit()
        if not desktop_hidden:
            view.show()
            place()
    menu.addAction("Central de utilidades", show_utilities)
    menu.addAction("Configurar assistente", assistant_dialog.show_settings)
    menu.addAction("Logs de atualização", lambda: bridge.act("logs", ""))

    startup_action = menu.addAction("Iniciar com o Windows")
    startup_action.setCheckable(True)
    startup_action.setChecked(is_startup_enabled() or bool(settings.get("appearance", {}).get("start_with_windows", False)))

    def toggle_startup(checked):
        set_startup_enabled(checked)
        current = load_config()
        current["appearance"]["start_with_windows"] = bool(checked)
        save_config(current)
        settings.clear()
        settings.update(current)

    startup_action.toggled.connect(toggle_startup)

    def trigger_all_previews():
        bridge.preview.emit()
        bridge.storm.emit("preview:card-review")
        bridge.storm.emit("preview:reviews")

    previews_menu = menu.addMenu("Prévias de futebol")
    previews_menu.addAction("Todas as prévias", trigger_all_previews)
    previews_menu.addSeparator()
    previews_menu.addAction("Partida (Pré-jogo, Sub, Cartões, Gol, Final)", bridge.preview.emit)
    previews_menu.addAction("Revisão de Cartão (VAR)", lambda: bridge.storm.emit("preview:card-review"))
    previews_menu.addAction("Revisões do VAR", lambda: bridge.storm.emit("preview:reviews"))
    previews_menu.addAction("Tela de atualização (Updating...)", lambda: bridge.storm.emit("preview:updating"))
    previews_menu.addAction("Modo Gaming (CPU/GPU/RAM/FPS)", lambda: bridge.storm.emit("preview:gaming"))
    previews_menu.menuAction().setVisible(bool(settings.get("devtools", False)))

    def sync_tray_menu():
        cfg = load_config()
        previews_menu.menuAction().setVisible(bool(cfg.get("devtools", False)))
        startup_action.blockSignals(True)
        startup_action.setChecked(is_startup_enabled() or bool(cfg.get("appearance", {}).get("start_with_windows", False)))
        startup_action.blockSignals(False)

    menu.aboutToShow.connect(sync_tray_menu)

    install_dir = Path(sys.executable).parent if getattr(sys, "frozen", False) else RESOURCE_ROOT
    updates = UpdateCenter(menu, installed_version, RESOURCE_ROOT, install_dir)
    bridge.on_apply_update = updates.install
    updates.available.connect(bridge.updateAvailable)
    updates.progress.connect(bridge.updateProgress)
    updates.finished.connect(bridge.updateFinished)
    bridge.updateFinished.connect(lambda: QTimer.singleShot(600, app.quit))
    menu.addAction("Sair", app.quit)
    tray.setContextMenu(menu)
    tray.setToolTip(f"Rafa Stuff Rooms • Island v{installed_version}")
    tray.activated.connect(lambda reason: bridge.act("config", "") if reason == QSystemTrayIcon.DoubleClick else None)
    if "--smoke" not in sys.argv:
        tray.show()

    last_config_mtime = CONFIG_PATH.stat().st_mtime if CONFIG_PATH.exists() else 0

    def reload_if_changed():
        nonlocal last_config_mtime
        if not CONFIG_PATH.exists():
            return
        mtime = CONFIG_PATH.stat().st_mtime
        if mtime == last_config_mtime:
            return
        last_config_mtime = mtime
        updated = load_config()
        utilities.configure(updated.get("utilities", {}))
        settings.clear()
        settings.update(updated)
        view.rootContext().setContextProperty("islandConfig", settings)
        bridge.configChanged.emit(settings)
        startup_action.blockSignals(True)
        startup_action.setChecked(is_startup_enabled() or bool(settings.get("appearance", {}).get("start_with_windows", False)))
        startup_action.blockSignals(False)
        previews_menu.menuAction().setVisible(bool(settings.get("devtools", False)))
        place()

    def set_pinned_team(team):
        clean = str(team or "").strip()
        if clean.lower() in ("auto", "reset", "off", "limpar", "clear"):
            clean = ""
        current = load_config()
        current["pinned_team"] = clean
        save_config(current)
        settings.clear()
        settings.update(current)
        view.rootContext().setContextProperty("islandConfig", settings)
        bridge.configChanged.emit(settings)

    bridge.on_set_pinned_team = set_pinned_team

    config_timer = QTimer()
    config_timer.timeout.connect(reload_if_changed)
    config_timer.start(800)

    update_timer = QTimer()
    update_timer.timeout.connect(updates.check)
    if "--smoke" not in sys.argv:
        update_timer.start(30 * 60 * 1000)
        QTimer.singleShot(5000, updates.check)
    stopping = threading.Event()
    if "--smoke" in sys.argv:
        QTimer.singleShot(250, app.quit)
    elif os.name == "nt":
        threading.Thread(target=lambda: asyncio.run(monitor(bridge, stopping)),
                         daemon=True).start()
        threading.Thread(target=monitor_utilities, args=(bridge, stopping), daemon=True).start()
        threading.Thread(target=weather_worker, args=(bridge.utilityWeather.emit, stopping,
                         lambda: load_config().get("utilities", {})), daemon=True).start()
    result = app.exec()
    stopping.set()
    if phone is not None:
        phone.close()
    tray.hide()
    view.setSource(QUrl())
    return result


def launch():
    if "--ui-dir" in sys.argv:
        return main()
    if getattr(sys, "frozen", False):
        with tempfile.TemporaryDirectory(prefix="rafa-island-") as tmp:
            sys.argv.extend(["--ui-dir", tmp])
            return main()
    with tempfile.TemporaryDirectory(prefix="rafa-island-") as tmp:
        return subprocess.run(
            [sys.executable, __file__, *sys.argv[1:], "--ui-dir", tmp]
        ).returncode


if __name__ == "__main__":
    exit_code = launch()
    # Release Qt objects held by callback cycles before Python tears down Qt.
    gc.collect()
    sys.exit(exit_code)
