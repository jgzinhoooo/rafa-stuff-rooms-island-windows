import json
import os
import shutil
import subprocess
import tempfile
import urllib.request
import zipfile
from pathlib import Path
import tkinter as tk
from tkinter import messagebox

REPO = "jgzinhoooo/rafa-stuff-rooms-island-windows"
INSTALL_DIR = Path(os.environ.get("LOCALAPPDATA", Path.home())) / "Rafa Stuff Rooms" / "Island"
RELEASE_API = f"https://api.github.com/repos/{REPO}/releases?per_page=20"


def latest_release():
    request = urllib.request.Request(RELEASE_API, headers={"User-Agent": "Island-Installer"})
    with urllib.request.urlopen(request, timeout=30) as response:
        releases = json.load(response)
    candidates = [
        release for release in releases
        if not release.get("draft") and release.get("tag_name")
    ]
    if not candidates:
        raise RuntimeError("Nenhuma release publicada foi encontrada.")
    return candidates[0]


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


def create_shortcuts():
    start_menu = (
        Path(os.environ.get("APPDATA", Path.home()))
        / "Microsoft/Windows/Start Menu/Programs/Rafa Stuff Rooms"
    )
    start_menu.mkdir(parents=True, exist_ok=True)

    island_exe = INSTALL_DIR / "Island.exe"
    config_exe = INSTALL_DIR / "Island Config.exe"
    if island_exe.exists():
        shutil.copy2(island_exe, start_menu / "Island.exe")
    if config_exe.exists():
        shutil.copy2(config_exe, start_menu / "Island Config.exe")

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


def install():
    try:
        install_button.config(state="disabled", text="Baixando...")
        app.update_idletasks()
        download_package()
        create_shortcuts()
        messagebox.showinfo(
            "Island Installer",
            "Island instalada com sucesso!\n\n"
            "A Island será aberta agora e também foi adicionada ao menu Iniciar.",
        )
        launch_installed_app()
    except Exception as exc:
        messagebox.showerror("Island Installer", f"Não foi possível instalar:\n\n{exc}")
    finally:
        install_button.config(state="normal", text="Instalar / atualizar")


app = tk.Tk()
app.title("Island Installer")
app.geometry("520x340")
app.resizable(False, False)
app.configure(bg="#11131a")
tk.Label(
    app,
    text="Island Installer",
    fg="#8ff0bb",
    bg="#11131a",
    font=("Segoe UI", 25, "bold"),
).pack(pady=(42, 8))
tk.Label(
    app,
    text="Baixa a versão mais recente diretamente do GitHub.",
    fg="#d9dee8",
    bg="#11131a",
    font=("Segoe UI", 11),
).pack()
tk.Label(
    app,
    text="A Island e o Island Config serão instalados automaticamente.",
    fg="#9da4b3",
    bg="#11131a",
    font=("Segoe UI", 9),
).pack(pady=(6, 30))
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
tk.Button(
    app,
    text="Fechar",
    command=app.destroy,
    bg="#20242e",
    fg="#e9edf2",
    relief="flat",
    padx=20,
    pady=9,
).pack(pady=12)
app.mainloop()
