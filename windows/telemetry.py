import ctypes
from ctypes import wintypes
import os
import time

import psutil

KNOWN_GAMES = {
    "robloxplayerbeta.exe": "Roblox",
    "robloxplayerlauncher.exe": "Roblox",
    "minecraft.windows.exe": "Minecraft",
    "gta5.exe": "GTA V",
    "arma3.exe": "Arma 3",
    "arma3_x64.exe": "Arma 3",
    "fivem.exe": "FiveM",
    "fivem_gtaprocess.exe": "FiveM",
    "valorant-win64-shipping.exe": "Valorant",
    "valorant.exe": "Valorant",
    "cs2.exe": "CS2",
    "csgo.exe": "CS:GO",
    "fortniteclient-win64-shipping.exe": "Fortnite",
    "league of legends.exe": "League of Legends",
    "r5apex.exe": "Apex Legends",
    "rocketleague.exe": "Rocket League",
    "genshinimpact.exe": "Genshin Impact",
    "starrail.exe": "Honkai: Star Rail",
    "cyberpunk2077.exe": "Cyberpunk 2077",
    "eldenring.exe": "Elden Ring",
    "witcher3.exe": "The Witcher 3",
    "eurotrucks2.exe": "Euro Truck Simulator 2",
    "terraria.exe": "Terraria",
    "tmodloader.exe": "tModLoader",
    "geometrydash.exe": "Geometry Dash",
    "osu!.exe": "osu!",
    "overwatch.exe": "Overwatch 2",
    "cod.exe": "Call of Duty",
    "modernwarfare.exe": "Call of Duty",
    "rdr2.exe": "Red Dead Redemption 2",
    "hogwartslegacy.exe": "Hogwarts Legacy",
    "palworld-win64-shipping.exe": "Palworld",
    "escapefromtarkov.exe": "Escape from Tarkov",
    "tslgame.exe": "PUBG",
    "dota2.exe": "Dota 2",
    "stardew valley.exe": "Stardew Valley",
    "hades.exe": "Hades",
    "hollow_knight.exe": "Hollow Knight",
    "celeste.exe": "Celeste",
}

MINECRAFT_HINTS = ("minecraft", "mojang", "lunar", "badlion", "feather", "fabric", "forge", "optifine")


def detect_running_game():
    """Return the friendly name of a detected running game, or empty string."""
    for proc in psutil.process_iter(["name"]):
        try:
            name = (proc.info.get("name") or "").lower()
            if name in KNOWN_GAMES:
                return KNOWN_GAMES[name]
            if name in ("javaw.exe", "java.exe"):
                cmdline = " ".join(proc.cmdline()).lower()
                if any(hint in cmdline for hint in MINECRAFT_HINTS):
                    return "Minecraft"
        except (psutil.NoSuchProcess, psutil.AccessDenied, psutil.ZombieProcess, OSError):
            continue
    return ""


class _PdhFmtCounterValue(ctypes.Structure):
    _fields_ = [("CStatus", wintypes.DWORD), ("doubleValue", ctypes.c_double)]


class _PdhFmtCounterItemW(ctypes.Structure):
    _fields_ = [("szName", wintypes.LPWSTR), ("FmtValue", _PdhFmtCounterValue)]


class GpuSampler:
    """Samples Windows 3D GPU engine utilization via pdh.dll."""

    def __init__(self):
        self._pdh = None
        self._query = wintypes.HANDLE()
        self._counter = wintypes.HANDLE()
        self._ready = False
        if os.name == "nt":
            try:
                self._pdh = ctypes.WinDLL("pdh")
                if self._pdh.PdhOpenQueryW(None, 0, ctypes.byref(self._query)) == 0:
                    rc = self._pdh.PdhAddEnglishCounterW(
                        self._query,
                        r"\GPU Engine(*engtype_3D)\Utilization Percentage",
                        0,
                        ctypes.byref(self._counter),
                    )
                    if rc == 0:
                        self._pdh.PdhCollectQueryData(self._query)
                        self._ready = True
            except OSError:
                self._ready = False

    def sample(self, unavailable=0):
        if not self._ready:
            return unavailable
        try:
            if self._pdh.PdhCollectQueryData(self._query) != 0:
                return unavailable
            buf_size = wintypes.DWORD(0)
            item_count = wintypes.DWORD(0)
            self._pdh.PdhGetFormattedCounterArrayW(
                self._counter, 0x00000200, ctypes.byref(buf_size), ctypes.byref(item_count), None
            )
            if buf_size.value <= 0:
                return unavailable
            buf = (ctypes.c_byte * buf_size.value)()
            rc = self._pdh.PdhGetFormattedCounterArrayW(
                self._counter,
                0x00000200,
                ctypes.byref(buf_size),
                ctypes.byref(item_count),
                ctypes.cast(buf, ctypes.POINTER(_PdhFmtCounterItemW)),
            )
            if rc != 0:
                return unavailable
            items = ctypes.cast(buf, ctypes.POINTER(_PdhFmtCounterItemW))
            values = [items[i].FmtValue.doubleValue for i in range(item_count.value)
                      if items[i].FmtValue.CStatus in (0, 1)]
            if not values:
                return unavailable
            total = sum(values)
            return max(0, min(100, round(total)))
        except (OSError, ValueError):
            return unavailable


class _UnsignedRatio(ctypes.Structure):
    _pack_ = 1
    _fields_ = [("uiNumerator", wintypes.UINT), ("uiDenominator", wintypes.UINT)]


class _DwmTimingInfo(ctypes.Structure):
    _pack_ = 1
    _fields_ = [
        ("cbSize", wintypes.UINT),
        ("rateRefresh", _UnsignedRatio),
        ("qpcRefreshPeriod", ctypes.c_uint64),
        ("rateCompose", _UnsignedRatio),
        ("qpcVBlank", ctypes.c_uint64),
        ("cRefresh", ctypes.c_uint64),
        ("cDXRefresh", wintypes.UINT),
        ("qpcCompose", ctypes.c_uint64),
        ("cFrame", ctypes.c_uint64),
        ("cDXPresent", wintypes.UINT),
        ("cRefreshFrame", ctypes.c_uint64),
        ("cRefreshConfirmed", ctypes.c_uint64),
        ("cDXRefreshConfirmed", wintypes.UINT),
        ("cFramesLate", ctypes.c_uint64),
        ("cFramesOutstanding", wintypes.UINT),
        ("cFrameDisplayed", ctypes.c_uint64),
        ("qpcFrameDisplayed", ctypes.c_uint64),
        ("cRefreshFrameDisplayed", ctypes.c_uint64),
        ("cFrameComplete", ctypes.c_uint64),
        ("qpcFrameComplete", ctypes.c_uint64),
        ("cFramePending", ctypes.c_uint64),
        ("qpcFramePending", ctypes.c_uint64),
        ("cFramesDisplayed", ctypes.c_uint64),
        ("cFramesComplete", ctypes.c_uint64),
        ("cFramesPending", ctypes.c_uint64),
        ("cFramesDropped", ctypes.c_uint64),
        ("cFramesMissed", ctypes.c_uint64),
        ("cRefreshNextDisplayed", ctypes.c_uint64),
        ("cRefreshNextPresented", ctypes.c_uint64),
        ("cRefreshesDisplayed", ctypes.c_uint64),
        ("cRefreshesPresented", ctypes.c_uint64),
        ("cRefreshStarted", ctypes.c_uint64),
        ("cPixelsReceived", ctypes.c_uint64),
        ("cPixelsDrawn", ctypes.c_uint64),
        ("cBuffersEmpty", ctypes.c_uint64),
        ("cReserved1", ctypes.c_uint64),
        ("cReserved2", ctypes.c_uint64),
        ("cReserved3", ctypes.c_uint64),
        ("cReserved4", ctypes.c_uint64),
    ]


class FpsSampler:
    """Reads live DWM compositor frame rate without injecting into games."""

    def __init__(self):
        self._dwm = None
        self._last_frames = None
        self._last_time = None
        if os.name == "nt":
            try:
                self._dwm = ctypes.WinDLL("dwmapi")
            except OSError:
                self._dwm = None

    def sample(self):
        if not self._dwm:
            return 0, 0
        try:
            info = _DwmTimingInfo()
            info.cbSize = ctypes.sizeof(_DwmTimingInfo)
            if self._dwm.DwmGetCompositionTimingInfo(None, ctypes.byref(info)) != 0:
                return 0, 0
            now = time.monotonic()
            frames = int(info.cFramesDisplayed or info.cRefresh)
            hz = (
                round(info.rateRefresh.uiNumerator / info.rateRefresh.uiDenominator)
                if info.rateRefresh.uiDenominator > 0
                else 0
            )
            fps = 0
            if self._last_frames is not None and self._last_time is not None:
                dt = now - self._last_time
                if dt > 0.1 and frames >= self._last_frames:
                    measured = round((frames - self._last_frames) / dt)
                    # DXGI flip-model / fullscreen games (e.g. Roblox) bypass DWM,
                    # leaving cFramesDisplayed around 1-5/s even at 240 FPS.
                    if measured >= 15:
                        fps = measured
            self._last_frames = frames
            self._last_time = now
            return max(0, min(999, fps)), max(0, min(999, hz))
        except (OSError, ValueError, ZeroDivisionError):
            return 0, 0


_GPU = GpuSampler()
_FPS = FpsSampler()
_SESSION_GAME = ""
_SESSION_START = 0.0
psutil.cpu_percent(interval=None)


def sample_gaming(enabled=True):
    global _SESSION_GAME, _SESSION_START
    if not enabled:
        _SESSION_GAME = ""
        _SESSION_START = 0.0
        return {"active": False, "game": "", "cpu": 0, "gpu": 0, "ram": 0, "fps": 0, "hz": 0, "ram_used": 0.0, "ram_total": 0, "cpu_ghz": 0.0, "session_sec": 0}
    game = detect_running_game()
    if not game:
        _SESSION_GAME = ""
        _SESSION_START = 0.0
        return {"active": False, "game": "", "cpu": 0, "gpu": 0, "ram": 0, "fps": 0, "hz": 0, "ram_used": 0.0, "ram_total": 0, "cpu_ghz": 0.0, "session_sec": 0}
    now = time.monotonic()
    if game != _SESSION_GAME:
        _SESSION_GAME = game
        _SESSION_START = now
    cpu = max(0, min(100, round(psutil.cpu_percent(interval=None))))
    mem = psutil.virtual_memory()
    ram = max(0, min(100, round(mem.percent)))
    ram_used = round(mem.used / (1024 ** 3), 1)
    ram_total = max(1, round(mem.total / (1024 ** 3)))
    freq = psutil.cpu_freq()
    cpu_ghz = round(freq.current / 1000.0, 1) if freq and freq.current else 0.0
    gpu = _GPU.sample()
    fps, hz = _FPS.sample()
    return {
        "active": True,
        "game": game,
        "cpu": cpu,
        "gpu": gpu,
        "ram": ram,
        "fps": fps,
        "hz": hz,
        "ram_used": ram_used,
        "ram_total": ram_total,
        "cpu_ghz": cpu_ghz,
        "session_sec": max(0, int(now - _SESSION_START)),
    }
