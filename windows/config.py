import json
import os
from pathlib import Path

APP_DIR = Path(os.environ.get("APPDATA", Path.home())) / "Rafa Stuff Rooms" / "Island"
CONFIG_PATH = APP_DIR / "config.json"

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
