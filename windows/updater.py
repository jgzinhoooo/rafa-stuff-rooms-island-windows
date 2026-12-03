import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

from config import APP_DIR, get_installed_version, load_config, save_config

REPO = "jgzinhoooo/rafa-stuff-rooms-island-windows"
RELEASE_API = f"https://api.github.com/repos/{REPO}/releases?per_page=20"
STATE_PATH = APP_DIR / "update-state.json"
LOG_PATH = APP_DIR / "update.log"


def _version_key(value):
    numbers = re.findall(r"\d+", str(value or ""))
    return tuple(int(number) for number in numbers[:4]) or (0,)


def _current_version(resource_root):
    best = (0,)
    best_str = "0.0.0"
    for candidate in (resource_root / "version.json",):
        try:
            data = json.loads(candidate.read_text(encoding="utf-8"))
            ver = str(data.get("version", "0.0.0"))
            if _version_key(ver) > best:
                best = _version_key(ver)
                best_str = ver
        except (OSError, ValueError, TypeError):
            pass
    installed = get_installed_version()
    if _version_key(installed) > best:
        return installed
    return best_str


def _log(message):
    try:
        APP_DIR.mkdir(parents=True, exist_ok=True)
        with LOG_PATH.open("a", encoding="utf-8") as handle:
            handle.write(f"{message}\n")
    except OSError:
        pass


def _read_state():
    try:
        data = json.loads(STATE_PATH.read_text(encoding="utf-8"))
        return data if isinstance(data, dict) else {}
    except (OSError, ValueError, TypeError):
        return {}


def _write_state(state):
    try:
        APP_DIR.mkdir(parents=True, exist_ok=True)
        STATE_PATH.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
    except OSError:
        pass


def _record_failed_version(version, reason):
    state = _read_state()
    failed = [str(v) for v in state.get("failed_versions", []) if v]
    if version and version not in failed:
        failed.append(version)
    state["failed_versions"] = failed[-10:]
    state["last_error"] = {"version": version, "reason": reason}
    _write_state(state)
    _log(f"[updater] blocked version {version}: {reason}")


def _latest_release_web():
    request = urllib.request.Request(
        f"https://github.com/{REPO}/releases/latest",
        headers={"User-Agent": "Island-Updater"},
    )
    with urllib.request.urlopen(request, timeout=15) as response:
        tag = response.geturl().rstrip("/").rsplit("/", 1)[-1]
    if not tag or tag == "latest":
        return None, None
    asset = {
        "name": "Island-Windows.zip",
        "browser_download_url": f"https://github.com/{REPO}/releases/latest/download/Island-Windows.zip",
    }
    return {"tag_name": tag, "body": "", "assets": [asset]}, asset


def _latest_release():
    try:
        request = urllib.request.Request(
            RELEASE_API,
            headers={"User-Agent": "Island-Updater", "Accept": "application/vnd.github+json"},
        )
        with urllib.request.urlopen(request, timeout=15) as response:
            releases = json.load(response)

        for release in releases:
            if release.get("draft") or not release.get("tag_name"):
                continue
            asset = next(
                (item for item in release.get("assets", [])
                 if item.get("name") == "Island-Windows.zip"),
                None,
            )
            if asset:
                return release, asset
    except Exception:
        pass
    return _latest_release_web()


def _verify_sha256(release, archive):
    assets = release.get("assets", [])
    sha_asset = next(
        (item for item in assets
         if item.get("name") in ("Island-Windows.zip.sha256", "sha256sums.txt")),
        None,
    )
    if not sha_asset:
        return True

    request = urllib.request.Request(
        sha_asset["browser_download_url"],
        headers={"User-Agent": "Island-Updater"},
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        text = response.read().decode("utf-8", errors="replace")

    expected = None
    for line in text.splitlines():
        match = re.search(r"\b([a-fA-F0-9]{64})\b", line)
        if match and ("Island-Windows.zip" in line or len(text.strip().splitlines()) == 1):
            expected = match.group(1).lower()
            break
    if not expected:
        return True

    digest = hashlib.sha256()
    with archive.open("rb") as handle:
        for chunk in iter(lambda: handle.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest().lower() == expected


def _validate_stage(stage_dir):
    exe = stage_dir / "Island.exe"
    if not exe.is_file():
        return False, "Island.exe ausente no pacote"

    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    try:
        result = subprocess.run(
            [str(exe), "--smoke"],
            cwd=str(stage_dir),
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=25,
            creationflags=flags,
        )
        if result.returncode != 0:
            detail = (result.stderr or result.stdout or "").strip()
            return False, f"smoke test falhou (código {result.returncode}): {detail[:300]}"
        return True, ""
    except (OSError, subprocess.TimeoutExpired) as exc:
        return False, f"falha ao validar executável: {exc}"


def _schedule_replace(install_dir, stage_dir, temp_dir, remote_version):
    script = Path(temp_dir) / "apply-island-update.cmd"
    backup_dir = install_dir.parent / "Island.backup"
    stage = str(stage_dir)
    target = str(install_dir)
    backup = str(backup_dir)
    state_file = str(STATE_PATH)
    log_file = str(LOG_PATH)

    script.write_text(
        "@echo off\n"
        "setlocal\n"
        "timeout /t 2 /nobreak >nul\n"
        'taskkill /IM "Island.exe" /F >nul 2>nul\n'
        f'if exist "{backup}" rmdir /s /q "{backup}" >nul 2>nul\n'
        f'robocopy "{target}" "{backup}" /E /XD "app-icons" /R:3 /W:1 >nul\n'
        "if errorlevel 8 (\n"
        f'  echo [updater] backup falhou antes de atualizar para {remote_version}>> "{log_file}"\n'
        f'  start "" "{target}\\Island.exe"\n'
        "  goto :cleanup\n"
        ")\n"
        f'robocopy "{stage}" "{target}" /E /IS /IT /R:10 /W:1 >nul\n'
        "if errorlevel 8 goto :rollback\n"
        f'"{target}\\Island.exe" --smoke >nul 2>nul\n'
        "if errorlevel 1 goto :rollback\n"
        f'echo [updater] atualizado com sucesso para {remote_version}>> "{log_file}"\n'
        f'start "" "{target}\\Island.exe"\n'
        "goto :cleanup\n"
        ":rollback\n"
        f'echo [updater] erro ao aplicar {remote_version}, restaurando backup anterior>> "{log_file}"\n'
        f'robocopy "{backup}" "{target}" /MIR /XD "app-icons" /R:5 /W:1 >nul\n'
        f'echo {{"failed_versions":["{remote_version}"],"last_error":{{"version":"{remote_version}","reason":"rollback automatico apos falha"}}}} > "{state_file}"\n'
        f'start "" "{target}\\Island.exe"\n'
        ":cleanup\n"
        f'rmdir /s /q "{stage}" >nul 2>nul\n'
        'del "%~f0" >nul 2>nul\n',
        encoding="utf-8",
    )
    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    subprocess.Popen(
        ["cmd.exe", "/d", "/c", "call", str(script)],
        cwd=str(install_dir),
        creationflags=flags,
    )


def check_available_update(resource_root):
    """Check GitHub for a newer release without downloading or restarting."""
    if os.name != "nt":
        return None
    settings = load_config()
    updates = settings.get("updates", {})
    if not updates.get("auto_update", True):
        return None
    force_update = bool(updates.get("force_update", False))
    try:
        release, asset = _latest_release()
        if not release or not asset:
            return None
        current = _current_version(resource_root)
        remote = str(release.get("tag_name", "")).lstrip("vV")
        if _version_key(remote) < _version_key(current):
            return None
        if _version_key(remote) == _version_key(current) and not force_update:
            return None
        state = _read_state()
        if not force_update and remote in state.get("failed_versions", []):
            return None
        return {"version": remote, "url": asset.get("browser_download_url", ""), "notes": str(release.get("body", "")).strip()}
    except (OSError, ValueError, TypeError, urllib.error.URLError):
        return None


def fetch_release_logs(limit=10):
    """Fetch recent release changelogs from GitHub, falling back to local CHANGELOG.md."""
    entries = []
    try:
        request = urllib.request.Request(
            RELEASE_API,
            headers={"User-Agent": "Island-Updater", "Accept": "application/vnd.github+json"},
        )
        with urllib.request.urlopen(request, timeout=10) as response:
            releases = json.load(response)
        for release in releases:
            if release.get("draft") or not release.get("tag_name"):
                continue
            tag = str(release.get("tag_name", "")).strip()
            body = str(release.get("body", "")).strip() or "Sem notas publicadas."
            date = str(release.get("published_at", ""))[:10]
            entries.append({"tag": tag, "date": date, "body": body})
            if len(entries) >= limit:
                break
        if entries:
            return entries
    except (OSError, ValueError, TypeError, urllib.error.URLError):
        pass

    import sys
    for base in (
        Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent.parent)),
        Path(__file__).resolve().parent.parent,
    ):
        changelog = base / "CHANGELOG.md"
        if changelog.is_file():
            try:
                return [{"tag": "CHANGELOG.md", "date": "", "body": changelog.read_text(encoding="utf-8")}]
            except OSError:
                pass
    return []


def check_for_update(resource_root, install_dir, progress_cb=None):
    """Download a newer public release, validate it, and schedule a safe replacement with rollback."""
    if os.name != "nt":
        return False
    if not (Path(install_dir) / "Island.exe").is_file():
        return False

    settings = load_config()
    updates = settings.get("updates", {})
    if not updates.get("auto_update", True):
        return False
    force_update = bool(updates.get("force_update", False))

    def report(active, progress=0.0, version="", stage="download"):
        if progress_cb:
            try:
                progress_cb(
                    active=active,
                    progress=max(0.0, min(1.0, float(progress))),
                    version=str(version or ""),
                    stage=stage,
                )
            except Exception:
                pass

    remote = ""
    try:
        release, asset = _latest_release()
        if not release or not asset:
            return False

        current = _current_version(resource_root)
        remote = str(release.get("tag_name", "")).lstrip("vV")
        if _version_key(remote) < _version_key(current):
            return False
        if _version_key(remote) == _version_key(current) and not force_update:
            return False

        state = _read_state()
        if not force_update and remote in state.get("failed_versions", []):
            _log(f"[updater] ignorando versão {remote} marcada com falha anterior")
            return False

        if force_update:
            settings["updates"]["force_update"] = False
            save_config(settings)

        report(True, 0.02, remote, "download")

        temp_dir = Path(tempfile.mkdtemp(prefix="island-update-"))
        archive = temp_dir / "Island-Windows.zip"
        stage_dir = temp_dir / "stage"
        request = urllib.request.Request(
            asset["browser_download_url"],
            headers={"User-Agent": "Island-Updater"},
        )
        total_size = int(asset.get("size") or 0)
        downloaded = 0
        with urllib.request.urlopen(request, timeout=180) as response:
            header_len = response.headers.get("Content-Length")
            if header_len and header_len.isdigit():
                total_size = int(header_len)
            with archive.open("wb") as out:
                while True:
                    chunk = response.read(65536)
                    if not chunk:
                        break
                    out.write(chunk)
                    downloaded += len(chunk)
                    if total_size > 0:
                        frac = min(1.0, downloaded / total_size)
                        report(True, 0.80 * frac, remote, "download")

        report(True, 0.82, remote, "install")
        if not _verify_sha256(release, archive):
            _record_failed_version(remote, "checksum SHA-256 inválido")
            shutil.rmtree(temp_dir, ignore_errors=True)
            report(False, 0.0, remote, "error")
            return False

        report(True, 0.88, remote, "install")
        with zipfile.ZipFile(archive) as package:
            bad_file = package.testzip()
            if bad_file is not None:
                _record_failed_version(remote, f"zip corrompido em {bad_file}")
                shutil.rmtree(temp_dir, ignore_errors=True)
                report(False, 0.0, remote, "error")
                return False
            package.extractall(stage_dir)

        report(True, 0.94, remote, "install")
        ok, reason = _validate_stage(stage_dir)
        if not ok:
            _record_failed_version(remote, reason)
            shutil.rmtree(temp_dir, ignore_errors=True)
            report(False, 0.0, remote, "error")
            return False

        report(True, 1.0, remote, "done")
        _schedule_replace(Path(install_dir), stage_dir, temp_dir, remote)
        return True
    except (OSError, ValueError, TypeError, urllib.error.URLError, zipfile.BadZipFile) as exc:
        _log(f"[updater] erro ao verificar atualização: {exc}")
        report(False, 0.0, remote, "error")
        return False


if __name__ == "__main__":
    root = Path(__file__).resolve().parent.parent
    check_for_update(root, root)
