"""Local-only data sources for the Island utility deck."""
from datetime import datetime, timezone
from pathlib import Path
import json
import math
import os
import time
from urllib.parse import urlencode
from urllib.request import urlopen

import psutil


PARTIAL_SUFFIXES = (".crdownload", ".part", ".download", ".opdownload")


def downloads_folder():
    if os.name == "nt":
        import winreg
        try:
            key = r"Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders"
            with winreg.OpenKey(winreg.HKEY_CURRENT_USER, key) as folder:
                value, _ = winreg.QueryValueEx(folder, "{374DE290-123F-4565-9164-39C4925E467B}")
                return Path(os.path.expandvars(value))
        except OSError:
            pass
    return Path.home() / "Downloads"


class DownloadSampler:
    """Estimate bytes written to browser partial files, not browser transfer totals."""

    def __init__(self):
        self.previous = {}
        self.history = []

    def sample(self, directory, now=None):
        now = time.monotonic() if now is None else now
        current = {}
        items = []
        try:
            with os.scandir(directory) as entries:
                for index, entry in enumerate(entries):
                    if index >= 5000:
                        break
                    if not entry.name.lower().endswith(PARTIAL_SUFFIXES):
                        continue
                    try:
                        if not entry.is_file(follow_symlinks=False):
                            continue
                        st = entry.stat(follow_symlinks=False)
                    except OSError:
                        continue
                    name = entry.name
                    size = st.st_size
                    old = self.previous.get(name)
                    rate = None
                    if old and now > old[1] and size >= old[0]:
                        rate = (size - old[0]) / (now - old[1])
                    current[name] = (size, now)
                    suffix = next(s for s in PARTIAL_SUFFIXES if name.lower().endswith(s))
                    items.append({"name": name[:-len(suffix)], "bytes": size, "rate": rate,
                                  "state": "gravando" if rate and rate > 0 else "aguardando"})
        except OSError:
            self.previous = {}
            self.history = []
            return {"available": False, "items": [], "rate": None, "history": []}
        self.previous = current
        items.sort(key=lambda row: (-(row["rate"] or 0), row["name"].casefold()))
        total = sum(row["rate"] or 0 for row in items) if any(row["rate"] is not None for row in items) else None
        if not items:
            self.history = []
        else:
            self.history = (self.history + [total or 0])[-24:]
        return {"available": True, "items": items[:20], "count": len(items),
                "rate": total, "history": list(self.history)}


class HardwareSampler:
    def __init__(self, gpu):
        self.gpu = gpu
        self.previous = None
        psutil.cpu_percent(interval=None)

    def sample(self):
        memory = psutil.virtual_memory()
        network = psutil.net_io_counters()
        now = time.monotonic()
        up = down = None
        if network and self.previous:
            last, then = self.previous
            elapsed = now - then
            if elapsed > 0:
                up = max(0, network.bytes_sent - last.bytes_sent) * 8 / elapsed / 1e6
                down = max(0, network.bytes_recv - last.bytes_recv) * 8 / elapsed / 1e6
        self.previous = (network, now) if network else None
        try:
            disk = psutil.disk_usage(str(Path.home().anchor or Path.home()))
            disk_percent = disk.percent
        except OSError:
            disk_percent = None
        return {"cpu": psutil.cpu_percent(interval=None), "gpu": self.gpu.sample(unavailable=None),
                "ram": memory.percent, "ram_used": round(memory.used / 2**30, 1),
                "ram_total": round(memory.total / 2**30, 1), "disk": disk_percent,
                "up": up, "down": down}


def privacy_activity():
    """Best-effort Windows ConsentStore status for the current user.

    This is not a security boundary or an authoritative hardware indicator.
    """
    result = {"microphone": [], "camera": []}
    if os.name != "nt":
        return result
    import winreg
    base = r"Software\Microsoft\Windows\CurrentVersion\CapabilityAccessManager\ConsentStore"

    def active_names(key, desktop=False):
        names = []
        for index in range(min(winreg.QueryInfoKey(key)[0], 512)):
            try:
                name = winreg.EnumKey(key, index)
                if name == "NonPackaged":
                    with winreg.OpenKey(key, name) as sub:
                        names.extend(active_names(sub, True))
                    continue
                with winreg.OpenKey(key, name) as sub:
                    start, _ = winreg.QueryValueEx(sub, "LastUsedTimeStart")
                    stop, _ = winreg.QueryValueEx(sub, "LastUsedTimeStop")
                if isinstance(start, int) and start > 0 and stop == 0:
                    shown = name.rsplit("#", 1)[-1] if desktop else name.split("!", 1)[0].split("_", 1)[0]
                    names.append(shown[:80])
            except OSError:
                continue
        return names

    for label, capability in (("microphone", "microphone"), ("camera", "webcam")):
        try:
            with winreg.OpenKey(winreg.HKEY_CURRENT_USER, base + "\\" + capability) as key:
                result[label] = sorted(set(active_names(key)))[:8]
        except OSError:
            pass
    return result


def moon_phase(now=None):
    now = now or datetime.now(timezone.utc)
    reference = datetime(2000, 1, 6, 18, 14, tzinfo=timezone.utc)
    fraction = ((now - reference).total_seconds() / 86400 / 29.530588853) % 1
    phases = ("Nova", "Crescente", "Quarto crescente", "Gibosa crescente",
              "Cheia", "Gibosa minguante", "Quarto minguante", "Minguante")
    return {"phase": phases[int(fraction * 8 + 0.5) % 8],
            "lit": round((1 - math.cos(2 * math.pi * fraction)) * 50)}


def _get_json(host, path, params):
    with urlopen("https://" + host + path + "?" + urlencode(params), timeout=8) as response:
        raw = response.read(512 * 1024 + 1)
    if len(raw) > 512 * 1024:
        raise ValueError("response too large")
    data = json.loads(raw)
    if not isinstance(data, dict) or data.get("error"):
        raise ValueError("invalid response")
    return data


def _at(values, field, index):
    series = values.get(field, [])
    return series[index] if isinstance(series, list) and 0 <= index < len(series) else None


def weather_for_city(city):
    """Uses only the city selected by the user; no IP or GPS geolocation."""
    city = city.strip()[:120]
    if not city:
        return {"status": "unconfigured"}
    location = _get_json("geocoding-api.open-meteo.com", "/v1/search",
                         {"name": city, "count": 1, "language": "pt", "format": "json"})
    places = location.get("results") or []
    if not places:
        return {"status": "not_found"}
    place = places[0]
    params = {"latitude": place["latitude"], "longitude": place["longitude"], "timezone": "auto"}
    forecast = _get_json("api.open-meteo.com", "/v1/forecast", {
        **params, "forecast_days": 2,
        "current": "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,surface_pressure",
        "hourly": "temperature_2m,weather_code,is_day,visibility,uv_index",
        "daily": "temperature_2m_max,temperature_2m_min,sunrise,sunset,daylight_duration",
    })
    current = forecast.get("current") or {}
    hourly = forecast.get("hourly") or {}
    daily = forecast.get("daily") or {}
    times = hourly.get("time") or []
    now = current.get("time", "")
    index = max(0, sum(1 for stamp in times if stamp <= now) - 1)
    hours = [{"time": times[i][11:16], "temp": _at(hourly, "temperature_2m", i),
              "code": _at(hourly, "weather_code", i), "day": _at(hourly, "is_day", i)}
             for i in range(index + 1, min(len(times), index + 7))]
    result = {"status": "ok", "city": place.get("name", city),
              "region": ", ".join(filter(None, (place.get("admin1"), place.get("country")))),
              "updated": now, "current": current, "hours": hours, "moon": moon_phase(),
              "sunrise": _at(daily, "sunrise", 0), "sunset": _at(daily, "sunset", 0),
              "max": _at(daily, "temperature_2m_max", 0), "min": _at(daily, "temperature_2m_min", 0),
              "daylight": _at(daily, "daylight_duration", 0),
              "visibility": _at(hourly, "visibility", index), "uv": _at(hourly, "uv_index", index)}
    try:
        air = _get_json("air-quality-api.open-meteo.com", "/v1/air-quality", {
            **params, "forecast_days": 1,
            "current": "us_aqi,pm2_5,pm10,nitrogen_dioxide,sulphur_dioxide,ozone,carbon_monoxide",
        })
        result["air"] = air.get("current") or {}
    except (OSError, ValueError, TypeError, KeyError):
        result["air"] = {}
    return result


def weather_worker(emit, stopping, get_settings):
    last_city = None
    last_refresh = 0.0
    while not stopping.is_set():
        settings = get_settings()
        city = str(settings.get("city") or "").strip()[:120]
        now = time.monotonic()
        if city != last_city or now - last_refresh >= 900:
            last_city, last_refresh = city, now
            try:
                data = weather_for_city(city)
            except (OSError, ValueError, TypeError, KeyError, AttributeError):
                data = {"status": "offline"}
                last_refresh = now - 840
            if not stopping.is_set() and str(get_settings().get("city") or "").strip()[:120] == city:
                emit(data)
        stopping.wait(2)
