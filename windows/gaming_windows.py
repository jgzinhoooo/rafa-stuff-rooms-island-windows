import ctypes
from ctypes import wintypes
import json
import os
from pathlib import Path
import subprocess
from threading import Lock
from time import monotonic

from core_audio import VOLUME_ACTIONS, change_volume, volume_status


MODES = {"quiet": 1, "balanced": 2, "performance": 3}
MODE_NAMES = {"quiet": "Silencioso", "balanced": "Equilibrado", "performance": "Desempenho"}
VANTAGE_ID = "E046963F.LenovoCompanion_k1h2ywk1493x8!App"
VK_WIN = 0x5B
VK_ALT = 0x12
VK_PRINT_SCREEN = 0x2C
GAME_BAR_KEYS = {
    "overlay": (VK_WIN, ord("G")),
    "record": (VK_WIN, VK_ALT, ord("R")),
    "capture": (VK_WIN, VK_ALT, VK_PRINT_SCREEN),
}
GAME_BAR_MESSAGES = {
    "overlay": "Atalho da Xbox Game Bar enviado (Win + G).",
    "record": "Atalho de iniciar/parar gravação enviado (Win + Alt + R).",
    "capture": "Atalho de captura enviado (Win + Alt + Print Screen).",
}

_OPEN_LENOVO = r"""
$ErrorActionPreference = 'Stop'
function Get-LoqThermalSession {
    try {
        $computer = Get-CimInstance -ClassName Win32_ComputerSystem -OperationTimeoutSec 2
        if ($computer.Manufacturer -ne 'LENOVO' -or
            ($computer.Model + ' ' + $computer.SystemFamily + ' ' + $computer.SystemSKUNumber) -notmatch '(^|[^a-z0-9])LOQ([^a-z0-9]|$)') {
            return @{ reason = 'not-loq' }
        }
        $session = Get-CimInstance -Namespace 'root\WMI' -ClassName LENOVO_GAMEZONE_DATA -OperationTimeoutSec 2
        if ($null -eq $session -or @($session).Count -ne 1) {
            return @{ reason = 'unsupported' }
        }
        $methods = $session.CimClass.CimClassMethods
        if (-not ($methods['IsSupportSmartFan'] -and $methods['GetSmartFanMode'] -and $methods['SetSmartFanMode'])) {
            return @{ reason = 'unsupported' }
        }
        $supported = Invoke-CimMethod -InputObject $session -MethodName IsSupportSmartFan -OperationTimeoutSec 2
        $current = Invoke-CimMethod -InputObject $session -MethodName GetSmartFanMode -OperationTimeoutSec 2
        if ([int]$supported.Data -le 0 -or @(1, 2, 3, 223, 255) -notcontains [int]$current.Data) {
            return @{ reason = 'unsupported' }
        }
        return @{ session = $session; mode = [int]$current.Data }
    } catch {
        if ($_.CategoryInfo.Category -eq 'PermissionDenied' -or $_.FullyQualifiedErrorId -match '0x80041003|0x80070005') {
            return @{ reason = 'permission' }
        }
        return @{ reason = 'unsupported' }
    }
}
"""

_STATUS_SCRIPT = _OPEN_LENOVO + r"""
$thermal = Get-LoqThermalSession
$apps = @(Get-StartApps -ErrorAction SilentlyContinue)
$vantage = $apps.AppID -contains 'E046963F.LenovoCompanion_k1h2ywk1493x8!App'
$bar = $apps.AppID -contains 'Microsoft.XboxGamingOverlay_8wekyb3d8bbwe!App'
$capturePolicy = Get-ItemPropertyValue -LiteralPath 'HKLM:\SOFTWARE\Policies\Microsoft\Windows\GameDVR' -Name AllowGameDVR -ErrorAction SilentlyContinue
$captureUser = Get-ItemPropertyValue -LiteralPath 'HKCU:\System\GameConfigStore' -Name GameDVR_Enabled -ErrorAction SilentlyContinue
$captureApp = Get-ItemPropertyValue -LiteralPath 'HKCU:\SOFTWARE\Microsoft\Windows\CurrentVersion\GameDVR' -Name AppCaptureEnabled -ErrorAction SilentlyContinue
$capture = $bar -and $capturePolicy -ne 0 -and $captureUser -ne 0 -and $captureApp -ne 0
@{
    mode = $thermal.mode; reason = $thermal.reason; vantage = $vantage
    gameBar = $bar; capture = $capture
} | ConvertTo-Json -Compress
"""

_SET_SCRIPT = _OPEN_LENOVO + r"""
$thermal = Get-LoqThermalSession
if (-not $thermal.session) {
    @{ reason = $thermal.reason } | ConvertTo-Json -Compress
    exit
}
try {
    if ($thermal.mode -ne $requestedMode) {
        $null = Invoke-CimMethod -InputObject $thermal.session -MethodName SetSmartFanMode -Arguments @{ Data = [uint32]$requestedMode } -OperationTimeoutSec 2
    }
    $current = $thermal.mode
    for ($attempt = 0; $attempt -lt 4; $attempt++) {
        $readback = Invoke-CimMethod -InputObject $thermal.session -MethodName GetSmartFanMode -OperationTimeoutSec 2
        $current = [int]$readback.Data
        if ($current -eq $requestedMode) { break }
        Start-Sleep -Milliseconds 200
    }
    @{ mode = $current; confirmed = ($current -eq $requestedMode) } | ConvertTo-Json -Compress
} catch {
    @{ reason = 'write' } | ConvertTo-Json -Compress
}
"""


class _PowerStatus(ctypes.Structure):
    _fields_ = [
        ("ac", wintypes.BYTE), ("battery_flags", wintypes.BYTE),
        ("battery_life_percent", wintypes.BYTE), ("system_status", wintypes.BYTE),
        ("battery_life", wintypes.DWORD), ("battery_full_life", wintypes.DWORD),
    ]


class _MouseInput(ctypes.Structure):
    _fields_ = [
        ("dx", wintypes.LONG), ("dy", wintypes.LONG), ("data", wintypes.DWORD),
        ("flags", wintypes.DWORD), ("time", wintypes.DWORD), ("extra", ctypes.c_size_t),
    ]


class _KeyboardInput(ctypes.Structure):
    _fields_ = [
        ("virtual_key", wintypes.WORD), ("scan_code", wintypes.WORD),
        ("flags", wintypes.DWORD), ("time", wintypes.DWORD), ("extra", ctypes.c_size_t),
    ]


class _HardwareInput(ctypes.Structure):
    _fields_ = [("message", wintypes.DWORD), ("low", wintypes.WORD), ("high", wintypes.WORD)]


class _InputData(ctypes.Union):
    _fields_ = [("mouse", _MouseInput), ("keyboard", _KeyboardInput), ("hardware", _HardwareInput)]


class _Input(ctypes.Structure):
    _fields_ = [("type", wintypes.DWORD), ("data", _InputData)]


def _run_probe(script):
    if os.name != "nt":
        return {}
    powershell = Path(os.environ.get("SystemRoot", r"C:\Windows")) / "System32" / "WindowsPowerShell" / "v1.0" / "powershell.exe"
    try:
        result = subprocess.run(
            [str(powershell), "-NoProfile", "-NonInteractive", "-Command", script],
            capture_output=True, text=True, encoding="utf-8", errors="replace",
            timeout=6, creationflags=subprocess.CREATE_NO_WINDOW,
        )
        value = json.loads(result.stdout) if result.returncode == 0 else {}
        return value if isinstance(value, dict) else {}
    except (OSError, ValueError, subprocess.TimeoutExpired):
        return {}


def _plugged_in():
    if os.name != "nt":
        return None
    status = _PowerStatus()
    if ctypes.windll.kernel32.GetSystemPowerStatus(ctypes.byref(status)) and status.ac in (0, 1):
        return bool(status.ac)
    return None


def _send_game_bar_keys(keys):
    user32 = ctypes.WinDLL("user32", use_last_error=True)
    user32.GetForegroundWindow.restype = wintypes.HWND
    if not user32.GetForegroundWindow():
        return "Janela ativa do Windows indisponível."
    user32.GetAsyncKeyState.argtypes = (ctypes.c_int,)
    user32.GetAsyncKeyState.restype = ctypes.c_short
    modifiers = (0x10, 0x11, VK_ALT, VK_WIN, 0x5C)
    if any(user32.GetAsyncKeyState(key) & 0x8000 for key in modifiers + keys):
        return "Solte as teclas do PC e tente novamente."

    def send(events):
        inputs = []
        for key, released in events:
            flags = 1 if key in (VK_WIN, VK_PRINT_SCREEN) else 0
            if released:
                flags |= 2
            inputs.append(_Input(1, _InputData(keyboard=_KeyboardInput(key, 0, flags, 0, 0))))
        array = (_Input * len(inputs))(*inputs)
        return user32.SendInput(len(array), array, ctypes.sizeof(_Input))

    user32.SendInput.argtypes = (wintypes.UINT, ctypes.POINTER(_Input), ctypes.c_int)
    user32.SendInput.restype = wintypes.UINT
    events = [(key, False) for key in keys] + [(key, True) for key in reversed(keys)]
    sent = send(events)
    if sent == len(events):
        return ""
    if sent:
        held = keys[:min(sent, len(events) - sent)]
        if held:
            send([(key, True) for key in reversed(held)])
    return "O Windows não aceitou o atalho da Xbox Game Bar nesta janela."


class GamingControls:
    def __init__(self, capture_screen=None):
        self._cache = {}
        self._checked_at = float("-inf")
        self._probe_lock = Lock()
        self._action_lock = Lock()
        self._capture_screen = capture_screen

    def _capabilities(self, *, refresh=False):
        with self._probe_lock:
            if refresh or monotonic() - self._checked_at >= 5:
                self._cache = _run_probe(_STATUS_SCRIPT)
                self._checked_at = monotonic()
            return self._cache

    def _thermal_state(self, data):
        current = data.get("mode")
        supported = type(current) is int and current in (1, 2, 3, 223, 255)
        power = _plugged_in()
        modes = [mode for mode in MODES if supported and (mode != "performance" or power is True)]
        vantage = data.get("vantage") is True and (supported or data.get("reason") in ("permission", "unsupported"))
        reason = {
            "permission": "O Windows bloqueou o acesso ao controle térmico da Lenovo. Use o Lenovo Vantage ou Fn + Q no PC.",
            "unsupported": "Controle térmico indisponível. Use o Lenovo Vantage ou Fn + Q no PC.",
        }.get(data.get("reason"), "Controle térmico do Lenovo LOQ indisponível.")
        return {
            "available": supported,
            "mode": next((mode for mode, value in MODES.items() if value == current), None) if supported else None,
            "modes": modes,
            "pluggedIn": power,
            "vantageAvailable": vantage,
            "reason": "" if supported else reason,
        }

    def status(self):
        data = self._capabilities()
        return 200, {
            "thermal": self._thermal_state(data),
            "gameBar": {"available": data.get("gameBar") is True, "captureAvailable": data.get("capture") is True},
            "volume": volume_status(),
            "screenshot": {"available": self._capture_screen is not None},
        }

    def action(self, payload):
        action = payload.get("action")
        if not isinstance(action, str) or action not in (*GAME_BAR_KEYS, *VOLUME_ACTIONS, "thermal", "vantage", "screenshot"):
            return 400, {"error": "Atalho desconhecido."}
        mode = payload.get("mode")
        if action == "thermal" and (not isinstance(mode, str) or mode not in MODES):
            return 400, {"error": "Modo térmico desconhecido."}
        if not self._action_lock.acquire(blocking=False):
            return 429, {"error": "Outro atalho já está em andamento."}
        try:
            if action == "thermal":
                return self._set_mode(mode)
            if action == "vantage":
                return self._open_vantage()
            if action in VOLUME_ACTIONS:
                return self._volume(action)
            if action == "screenshot":
                if self._capture_screen is None:
                    return 409, {"error": "Captura da área de trabalho indisponível no Windows."}
                return self._capture_screen()
            return self._game_bar(action)
        finally:
            self._action_lock.release()

    def _volume(self, action):
        try:
            state = change_volume(action)
        except OSError:
            return 409, {"error": "A saída de áudio do Windows está indisponível."}
        suffix = " (sem som)" if state["muted"] else ""
        return 200, {"message": f"Volume do PC em {state['level']}%{suffix}.", "volume": state}

    def _set_mode(self, mode):
        before = self._thermal_state(self._capabilities(refresh=True))
        if not before["available"]:
            return 409, {"error": before["reason"]}
        if mode not in before["modes"]:
            return 409, {"error": "Conecte o carregador Lenovo antes de selecionar Desempenho."}
        request = f"$requestedMode = {MODES[mode]}\n" + _SET_SCRIPT
        result = _run_probe(request)
        after = self._thermal_state(self._capabilities(refresh=True))
        if result.get("confirmed") is not True or after["mode"] != mode:
            return 409, {"error": "O Lenovo LOQ não confirmou a troca de modo."}
        return 200, {"message": f"Modo {MODE_NAMES[mode]} confirmado no PC.", "thermal": after}

    def _open_vantage(self):
        if not self._thermal_state(self._capabilities())["vantageAvailable"]:
            return 409, {"error": "Lenovo Vantage indisponível. Use Fn + Q no Lenovo LOQ."}
        explorer = Path(os.environ.get("SystemRoot", r"C:\Windows")) / "explorer.exe"
        try:
            subprocess.Popen([str(explorer), rf"shell:AppsFolder\{VANTAGE_ID}"], creationflags=subprocess.CREATE_NO_WINDOW)
        except OSError:
            return 409, {"error": "O PC não abriu o Lenovo Vantage. Use Fn + Q."}
        return 200, {"message": "Solicitação para abrir o Lenovo Vantage enviada ao PC."}

    def _game_bar(self, action):
        data = self._capabilities()
        if data.get("gameBar") is not True:
            return 409, {"error": "Xbox Game Bar indisponível nesta conta do Windows."}
        if action != "overlay" and data.get("capture") is not True:
            return 409, {"error": "A captura pela Xbox Game Bar está desativada no Windows."}
        try:
            error = _send_game_bar_keys(GAME_BAR_KEYS[action])
        except OSError:
            error = "O Windows não aceitou o atalho da Xbox Game Bar."
        if error:
            return 409, {"error": error}
        return 200, {"message": GAME_BAR_MESSAGES[action]}
