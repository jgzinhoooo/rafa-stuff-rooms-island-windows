import json
import os
import shutil
import subprocess
import sys
import tempfile
import threading
import urllib.request
import zipfile
from pathlib import Path
import tkinter as tk
from tkinter import messagebox

REPO = "jgzinhoooo/rafa-stuff-rooms-island-windows"
INSTALL_DIR = Path(os.environ.get("LOCALAPPDATA", Path.home())) / "Rafa Stuff Rooms" / "Island"


def latest_release():
    req = urllib.request.Request(
        f"https://github.com/{REPO}/releases/latest",
        headers={"User-Agent": "Island-Installer"},
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        tag = resp.geturl().rstrip("/").rsplit("/", 1)[-1]
    if not tag or tag == "latest":
        raise RuntimeError("Não foi possível identificar a versão mais recente.")
    return {
        "tag_name": tag,
        "assets": [
            {
                "name": "Island-Windows.zip",
                "browser_download_url": f"https://github.com/{REPO}/releases/latest/download/Island-Windows.zip",
            }
        ],
    }


def download_package():
    release = latest_release()
    asset = next((item for item in release.get("assets", [])
                  if item.get("name") == "Island-Windows.zip"), None)
    if not asset:
        raise RuntimeError(
            f"A release {release.get('tag_name')} ainda não possui o pacote "
            "Island-Windows.zip."
        )

    with tempfile.TemporaryDirectory(prefix="island-installer-") as temp:
        temp_path = Path(temp)
        archive = temp_path / "Island-Windows.zip"
        stage_dir = temp_path / "stage"
        backup_dir = INSTALL_DIR.with_name("Island.backup")
        request = urllib.request.Request(
            asset["browser_download_url"],
            headers={"User-Agent": "Island-Installer"},
        )
        with urllib.request.urlopen(request, timeout=120) as response:
            archive.write_bytes(response.read())

        with zipfile.ZipFile(archive) as package:
            bad_file = package.testzip()
            if bad_file is not None:
                raise RuntimeError(f"O pacote baixado está corrompido ({bad_file}).")
            package.extractall(stage_dir)

        if not (stage_dir / "Island.exe").is_file() and not (stage_dir / "Iniciar-Windows.cmd").is_file():
            raise RuntimeError("O pacote baixado não contém os arquivos principais da Island.")

        if backup_dir.exists():
            shutil.rmtree(backup_dir, ignore_errors=True)
        flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
        for proc_name in ("Island.exe", "Island Config.exe"):
            subprocess.run(
                ["taskkill", "/IM", proc_name, "/F"],
                creationflags=flags,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                check=False,
            )
        if INSTALL_DIR.exists():
            shutil.move(str(INSTALL_DIR), str(backup_dir))

        try:
            INSTALL_DIR.parent.mkdir(parents=True, exist_ok=True)
            shutil.move(str(stage_dir), str(INSTALL_DIR))
        except Exception:
            if INSTALL_DIR.exists():
                shutil.rmtree(INSTALL_DIR, ignore_errors=True)
            if backup_dir.exists():
                shutil.move(str(backup_dir), str(INSTALL_DIR))
            raise


def _create_lnk(shortcut_path, target_path, working_dir):
    ps = (
        "$s = (New-Object -ComObject WScript.Shell).CreateShortcut('"
        + str(shortcut_path).replace("'", "''")
        + "'); "
        "$s.TargetPath = '"
        + str(target_path).replace("'", "''")
        + "'; "
        "$s.WorkingDirectory = '"
        + str(working_dir).replace("'", "''")
        + "'; "
        "$s.IconLocation = '"
        + str(target_path).replace("'", "''")
        + ",0'; "
        "$s.Save()"
    )
    subprocess.run(
        ["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", ps],
        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        check=False,
    )


def create_shortcuts():
    start_menu = (
        Path(os.environ.get("APPDATA", Path.home()))
        / "Microsoft/Windows/Start Menu/Programs/Rafa Stuff Rooms"
    )
    start_menu.mkdir(parents=True, exist_ok=True)
    for old in ("Island.exe", "Island Config.exe"):
        old_path = start_menu / old
        if old_path.exists():
            old_path.unlink(missing_ok=True)

    island_exe = INSTALL_DIR / "Island.exe"
    config_exe = INSTALL_DIR / "Island Config.exe"
    if island_exe.exists():
        _create_lnk(start_menu / "Island.lnk", island_exe, INSTALL_DIR)
        (start_menu / "Island.cmd").unlink(missing_ok=True)
    if config_exe.exists():
        _create_lnk(start_menu / "Island Config.lnk", config_exe, INSTALL_DIR)
        (start_menu / "Island Config.cmd").unlink(missing_ok=True)

    config_cmd = INSTALL_DIR / "Island-Config.cmd"
    island_cmd = INSTALL_DIR / "Iniciar-Windows.cmd"
    if not island_exe.exists():
        (start_menu / "Island.cmd").write_text(
            f'@echo off\ncd /d "{INSTALL_DIR}"\ncall "{island_cmd}"\n',
            encoding="utf-8",
        )
    if not config_exe.exists():
        (start_menu / "Island Config.cmd").write_text(
            f'@echo off\ncd /d "{INSTALL_DIR}"\ncall "{config_cmd}"\n',
            encoding="utf-8",
        )


def launch_installed_app():
    island_exe = INSTALL_DIR / "Island.exe"
    if island_exe.exists():
        subprocess.Popen([str(island_exe)], cwd=str(INSTALL_DIR))
        return
    fallback = INSTALL_DIR / "Iniciar-Windows.cmd"
    if fallback.exists():
        subprocess.Popen(["cmd.exe", "/c", str(fallback)], cwd=str(INSTALL_DIR))


def _on_install_success():
    status_label.config(text="Instalado com sucesso! Iniciando a Island...", fg="#8ff0bb")
    launch_installed_app()
    app.after(600, app.destroy)


def _on_install_error(exc):
    status_label.config(text="Falha na instalação. Tente novamente.", fg="#ff7b7b")
    install_button.config(state="normal", text="Tentar novamente")
    messagebox.showerror("Island Installer", f"Não foi possível instalar:\n\n{exc}")


def install():
    install_button.config(state="disabled", text="Instalando...")
    status_label.config(text="Baixando e instalando a versão mais recente...", fg="#d9dee8")

    def worker():
        try:
            download_package()
            create_shortcuts()
            app.after(0, _on_install_success)
        except Exception as exc:
            app.after(0, lambda err=exc: _on_install_error(err))

    threading.Thread(target=worker, daemon=True).start()


def _read_license_text():
    candidates = [
        Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent.parent)) / "LICENSE",
        Path(__file__).resolve().parent.parent / "LICENSE",
        INSTALL_DIR / "LICENSE",
    ]
    for path in candidates:
        try:
            if path.is_file():
                return path.read_text(encoding="utf-8", errors="replace").strip()
        except OSError:
            pass
    return (
        "ISLAND PROPRIETARY LICENSE\n"
        "Copyright (c) 2026 jgzinhoooo / Joás Rafael Ferreira da Silva\n"
        "All rights reserved.\n\n"
        "Official unmodified binaries may be downloaded and run for personal, non-commercial use."
    )


def open_license():
    win = tk.Toplevel(app)
    win.title("Licença — Island")
    if _ico.is_file():
        try:
            win.iconbitmap(str(_ico))
        except tk.TclError:
            pass
    win.geometry("560x400")
    win.configure(bg="#11131a")
    win.transient(app)
    box = tk.Text(
        win,
        wrap="word",
        bg="#181b24",
        fg="#d9dee8",
        relief="flat",
        padx=12,
        pady=10,
        font=("Consolas", 9),
    )
    box.pack(fill="both", expand=True, padx=14, pady=(14, 10))
    box.insert("1.0", _read_license_text())
    box.config(state="disabled")
    tk.Button(
        win,
        text="Fechar",
        command=win.destroy,
        bg="#20242e",
        fg="#e9edf2",
        relief="flat",
        padx=18,
        pady=6,
    ).pack(pady=(0, 12))


app = tk.Tk()
app.title("Island Installer")
_ico = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent)) / (
    "windows/island.ico" if getattr(sys, "frozen", False) else "island.ico"
)
if _ico.is_file():
    try:
        app.iconbitmap(str(_ico))
    except tk.TclError:
        pass
app.geometry("520x380")
app.resizable(False, False)
app.configure(bg="#11131a")
tk.Label(
    app,
    text="Island Installer",
    fg="#8ff0bb",
    bg="#11131a",
    font=("Segoe UI", 25, "bold"),
).pack(pady=(38, 8))
tk.Label(
    app,
    text="Baixa a versão mais recente diretamente do GitHub.",
    fg="#d9dee8",
    bg="#11131a",
    font=("Segoe UI", 11),
).pack()
status_label = tk.Label(
    app,
    text="Preparando instalação automática...",
    fg="#9da4b3",
    bg="#11131a",
    font=("Segoe UI", 9),
)
status_label.pack(pady=(6, 26))
install_button = tk.Button(
    app,
    text="Instalar / atualizar",
    command=install,
    bg="#8ff0bb",
    fg="#11131a",
    relief="flat",
    font=("Segoe UI", 11, "bold"),
    padx=22,
    pady=12,
)
install_button.pack()
actions_row = tk.Frame(app, bg="#11131a")
actions_row.pack(pady=12)
tk.Button(
    actions_row,
    text="Ver Licença",
    command=open_license,
    bg="#20242e",
    fg="#d9dee8",
    relief="flat",
    padx=16,
    pady=9,
).pack(side="left", padx=6)
tk.Button(
    actions_row,
    text="Fechar",
    command=app.destroy,
    bg="#20242e",
    fg="#e9edf2",
    relief="flat",
    padx=20,
    pady=9,
).pack(side="left", padx=6)
tk.Label(
    app,
    text="Island Proprietary License • © 2026 jgzinhoooo / Joás Rafael Ferreira da Silva",
    fg="#747c90",
    bg="#11131a",
    font=("Segoe UI", 8),
).pack(side="bottom", pady=(0, 12))
app.after(200, install)
app.mainloop()
