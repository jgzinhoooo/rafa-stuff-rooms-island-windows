import sys
from pathlib import Path
import tkinter as tk
from tkinter import messagebox, ttk

from config import is_startup_enabled, load_config, save_config, set_startup_enabled


class ConfigApp(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title("Island Config")
        ico = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent)) / (
            "windows/island.ico" if getattr(sys, "frozen", False) else "island.ico"
        )
        if ico.is_file():
            try:
                self.iconbitmap(str(ico))
            except tk.TclError:
                pass
        self.geometry("640x700")
        self.minsize(560, 640)
        self.configure(bg="#11131a")
        self.config_data = load_config()
        if is_startup_enabled():
            self.config_data["appearance"]["start_with_windows"] = True
        self._build()

    def _label(self, parent, text):
        return tk.Label(parent, text=text, fg="#f4f5f7", bg="#11131a",
                        font=("Segoe UI", 10, "bold"), anchor="w")

    def _check(self, parent, text, variable):
        return tk.Checkbutton(parent, text=text, variable=variable, fg="#e9edf2",
                              bg="#11131a", activebackground="#11131a",
                              activeforeground="#8ff0bb", selectcolor="#20242e")

    def _build(self):
        header = tk.Frame(self, bg="#11131a")
        header.pack(fill="x", padx=28, pady=(24, 8))
        tk.Label(header, text="Island Config", fg="#8ff0bb", bg="#11131a",
                 font=("Segoe UI", 24, "bold")).pack(anchor="w")
        tk.Label(header, text="Personalize sua ilha, alertas e atualizações.",
                 fg="#9da4b3", bg="#11131a", font=("Segoe UI", 10)).pack(anchor="w", pady=(4, 0))

        body = tk.Frame(self, bg="#11131a")
        body.pack(fill="both", expand=True, padx=28, pady=12)

        self._label(body, "Times acompanhados (separe por vírgula)").pack(fill="x", pady=(4, 4))
        self.teams = tk.Entry(body, bg="#20242e", fg="white", insertbackground="white",
                              relief="flat", font=("Segoe UI", 11))
        self.teams.pack(fill="x", ipady=8)
        self.teams.insert(0, ", ".join(self.config_data["teams"]))

        self._label(body, "Competições acompanhadas (separe por vírgula)").pack(fill="x", pady=(18, 4))
        self.competitions = tk.Entry(body, bg="#20242e", fg="white", insertbackground="white",
                                     relief="flat", font=("Segoe UI", 11))
        self.competitions.pack(fill="x", ipady=8)
        self.competitions.insert(0, ", ".join(self.config_data["competitions"]))

        alerts = tk.LabelFrame(body, text=" Alertas ", fg="#8ff0bb", bg="#11131a",
                               font=("Segoe UI", 10, "bold"), bd=1, relief="groove")
        alerts.pack(fill="x", pady=(22, 10))
        self.alert_vars = {}
        for key, label in [("goals", "Gol"), ("match_start", "Início da partida"),
                           ("match_end", "Fim da partida"), ("news", "Notícias")]:
            var = tk.BooleanVar(value=self.config_data["alerts"].get(key, True))
            self.alert_vars[key] = var
            self._check(alerts, label, var).pack(anchor="w", padx=12, pady=4)

        options = tk.Frame(body, bg="#11131a")
        options.pack(fill="x", pady=12)
        self._label(options, "Posição").grid(row=0, column=0, sticky="w", pady=5)
        self.position = ttk.Combobox(options, values=["top-center", "top-left", "top-right"],
                                     state="readonly", width=18)
        self.position.set(self.config_data["appearance"].get("position", "top-center"))
        self.position.grid(row=0, column=1, padx=18, pady=5, sticky="w")
        self.compact = tk.BooleanVar(value=self.config_data["appearance"].get("compact", False))
        self.startup = tk.BooleanVar(value=self.config_data["appearance"].get("start_with_windows", False))
        self._check(options, "Modo compacto", self.compact).grid(row=1, column=0, sticky="w", pady=5)
        self._check(options, "Iniciar com o Windows", self.startup).grid(row=1, column=1, sticky="w", pady=5)

        updates = tk.LabelFrame(body, text=" Atualizações ", fg="#8ff0bb", bg="#11131a",
                                font=("Segoe UI", 10, "bold"), bd=1, relief="groove")
        updates.pack(fill="x", pady=(8, 10))
        self.auto_update = tk.BooleanVar(value=self.config_data["updates"].get("auto_update", True))
        self.force_update = tk.BooleanVar(value=self.config_data["updates"].get("force_update", False))
        self._check(updates, "Atualizar automaticamente ao iniciar", self.auto_update).pack(anchor="w", padx=12, pady=4)
        self._check(updates, "Force Update — reinstalar a release mesmo na mesma versão",
                    self.force_update).pack(anchor="w", padx=12, pady=4)

        buttons = tk.Frame(body, bg="#11131a")
        buttons.pack(fill="x", side="bottom", pady=20)
        tk.Button(buttons, text="Salvar preferências", command=self._save, bg="#8ff0bb",
                  fg="#11131a", relief="flat", font=("Segoe UI", 10, "bold"),
                  padx=18, pady=10).pack(side="right")
        tk.Button(buttons, text="Restaurar padrão", command=self._reset, bg="#20242e",
                  fg="#e9edf2", relief="flat", padx=16, pady=10).pack(side="right", padx=10)

    def _save(self):
        data = load_config()
        data["teams"] = [x.strip() for x in self.teams.get().split(",") if x.strip()]
        data["competitions"] = [x.strip() for x in self.competitions.get().split(",") if x.strip()]
        data["alerts"] = {key: var.get() for key, var in self.alert_vars.items()}
        data["appearance"]["position"] = self.position.get()
        data["appearance"]["compact"] = self.compact.get()
        data["appearance"]["start_with_windows"] = self.startup.get()
        data["updates"]["auto_update"] = self.auto_update.get()
        data["updates"]["force_update"] = self.force_update.get()
        save_config(data)
        startup_ok = set_startup_enabled(self.startup.get())
        if not startup_ok and self.startup.get():
            messagebox.showwarning(
                "Island Config",
                "Preferências salvas, mas não foi possível registrar a inicialização automática no Windows.",
            )
            return
        messagebox.showinfo("Island Config", "Preferências salvas com sucesso.")

    def _reset(self):
        from config import DEFAULT_CONFIG
        data = save_config(DEFAULT_CONFIG)
        set_startup_enabled(data["appearance"].get("start_with_windows", False))
        self.teams.delete(0, tk.END)
        self.teams.insert(0, ", ".join(data["teams"]))
        self.competitions.delete(0, tk.END)
        self.competitions.insert(0, ", ".join(data["competitions"]))
        for key, var in self.alert_vars.items():
            var.set(data["alerts"].get(key, True))
        self.position.set(data["appearance"].get("position", "top-center"))
        self.compact.set(data["appearance"].get("compact", False))
        self.startup.set(data["appearance"].get("start_with_windows", False))
        self.auto_update.set(data["updates"].get("auto_update", True))
        self.force_update.set(data["updates"].get("force_update", False))
        messagebox.showinfo("Island Config", "Preferências restauradas.")


if __name__ == "__main__":
    ConfigApp().mainloop()
