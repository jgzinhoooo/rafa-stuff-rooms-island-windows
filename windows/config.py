import json
import os
import sys
from pathlib import Path

APP_DIR = Path(os.environ.get("APPDATA", Path.home())) / "Rafa Stuff Rooms" / "Island"
INSTALL_DIR = Path(os.environ.get("LOCALAPPDATA", Path.home())) / "Rafa Stuff Rooms" / "Island"
CONFIG_PATH = APP_DIR / "config.json"
RUN_KEY_PATH = r"Software\Microsoft\Windows\CurrentVersion\Run"
RUN_VALUE_NAME = "RafaStuffRoomsIsland"

DEFAULT_CONFIG = {
    "teams": ["Barcelona", "Flamengo"],
    "competitions": ["La Liga", "Brasileirão", "Champions League", "Copa do Brasil"],
    "alerts": {"goals": True, "match_start": True, "match_end": True, "news": True},
    "appearance": {"position": "top-center", "compact": False, "start_with_windows": False},
    "updates": {"auto_update": True, "force_update": False},
    "privacy": {"share_diagnostics": False}
}


def _merge(default, current):
    if isinstance(default, dict):
        result = dict(default)
        if isinstance(current, dict):
            for key, value in current.items():
                result[key] = _merge(default.get(key), value) if key in default else value
        return result
    return current if current is not None else default


def load_config():
    try:
        data = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
        return _merge(DEFAULT_CONFIG, data)
    except (OSError, ValueError, TypeError):
        return _merge(DEFAULT_CONFIG, {})


def save_config(config):
    APP_DIR.mkdir(parents=True, exist_ok=True)
    merged = _merge(DEFAULT_CONFIG, config)
    CONFIG_PATH.write_text(json.dumps(merged, ensure_ascii=False, indent=2), encoding="utf-8")
    return merged


def get_installed_version():
    candidates = [
        INSTALL_DIR / "version.json",
        Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent.parent)) / "version.json",
        Path(__file__).resolve().parent.parent / "version.json",
    ]
    for path in candidates:
        try:
            if path.is_file():
                data = json.loads(path.read_text(encoding="utf-8"))
                ver = str(data.get("version", "")).strip()
                if ver:
                    return ver
        except (OSError, ValueError, TypeError):
            pass
    return "0.0.0"


def _startup_command():
    installed_exe = INSTALL_DIR / "Island.exe"
    if installed_exe.is_file():
        return f'"{installed_exe}"'
    if getattr(sys, "frozen", False):
        return f'"{Path(sys.executable).with_name("Island.exe")}"'
    main_py = Path(__file__).resolve().with_name("main.py")
    return f'"{sys.executable}" "{main_py}"'


def is_startup_enabled():
    if os.name != "nt":
        return False
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY_PATH, 0, winreg.KEY_READ) as key:
            value, _ = winreg.QueryValueEx(key, RUN_VALUE_NAME)
            return bool(str(value).strip())
    except OSError:
        return False


def set_startup_enabled(enabled):
    if os.name != "nt":
        return False
    import winreg
    try:
        with winreg.CreateKey(winreg.HKEY_CURRENT_USER, RUN_KEY_PATH) as key:
            if enabled:
                winreg.SetValueEx(key, RUN_VALUE_NAME, 0, winreg.REG_SZ, _startup_command())
            else:
                try:
                    winreg.DeleteValue(key, RUN_VALUE_NAME)
                except FileNotFoundError:
                    pass
        return True
    except OSError:
        return False
