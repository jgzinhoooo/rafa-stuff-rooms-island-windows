import sys
import threading
from pathlib import Path
import tkinter as tk
from tkinter import messagebox, ttk

from config import get_installed_version, is_startup_enabled, load_config, save_config, set_startup_enabled
from updater import fetch_release_logs

POPULAR_TEAMS = [
    "Flamengo", "Palmeiras", "Corinthians", "São Paulo", "Santos", "Grêmio",
    "Internacional", "Atlético-MG", "Cruzeiro", "Botafogo", "Fluminense", "Vasco",
    "Bahia", "Athletico-PR", "Fortaleza", "Barcelona", "Real Madrid", "Atlético de Madrid",
    "Manchester City", "Arsenal", "Liverpool", "Manchester United", "Chelsea", "Tottenham",
    "PSG", "Bayern de Munique", "Borussia Dortmund", "Inter de Milão", "Milan", "Juventus",
    "Napoli", "Benfica", "Porto", "Sporting", "Al-Hilal", "Inter Miami",
]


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
        self.geometry("640x680")
        self.minsize(540, 500)
        self.configure(bg="#11131a")
        self.config_data = load_config()
        if is_startup_enabled():
            self.config_data["appearance"]["start_with_windows"] = True
        self._build()

    def _label(self, parent, text):
        return tk.Label(
            parent,
            text=text,
            fg="#f4f5f7",
            bg="#11131a",
            font=("Segoe UI", 10, "bold"),
            anchor="w",
        )

    def _check(self, parent, text, variable):
        return tk.Checkbutton(
            parent,
            text=text,
            variable=variable,
            fg="#e9edf2",
            bg="#11131a",
            activebackground="#11131a",
            activeforeground="#8ff0bb",
            selectcolor="#20242e",
            font=("Segoe UI", 10),
        )

    def _build(self):
        # Pinned header
        header = tk.Frame(self, bg="#11131a")
        header.pack(fill="x", padx=28, pady=(20, 8))
        title_row = tk.Frame(header, bg="#11131a")
        title_row.pack(fill="x")
        tk.Label(
            title_row,
            text="Island Config",
            fg="#8ff0bb",
            bg="#11131a",
            font=("Segoe UI", 22, "bold"),
        ).pack(side="left")
        tk.Label(
            title_row,
            text=f"v{get_installed_version()}",
            fg="#8ff0bb",
            bg="#1b2230",
            font=("Segoe UI", 9, "bold"),
            padx=10,
            pady=3,
        ).pack(side="right", pady=6)
        tk.Label(
            header,
            text="Personalize sua ilha, alertas, inicialização e atualizações.",
            fg="#9da4b3",
            bg="#11131a",
            font=("Segoe UI", 10),
        ).pack(anchor="w", pady=(2, 0))

        # Pinned footer so Salvar is always visible on any screen/DPI
        footer = tk.Frame(self, bg="#161923", bd=0)
        footer.pack(fill="x", side="bottom")
        tk.Frame(footer, bg="#262b3a", height=1).pack(fill="x")
        buttons = tk.Frame(footer, bg="#161923")
        buttons.pack(fill="x", padx=28, pady=14)
        self.status_label = tk.Label(
            buttons,
            text="",
            fg="#8ff0bb",
            bg="#161923",
            font=("Segoe UI", 9),
        )
        self.status_label.pack(side="left")
        tk.Button(
            buttons,
            text="Salvar",
            command=self._save,
            bg="#8ff0bb",
            fg="#11131a",
            activebackground="#76d8a2",
            relief="flat",
            font=("Segoe UI", 10, "bold"),
            padx=22,
            pady=9,
            cursor="hand2",
        ).pack(side="right")
        tk.Button(
            buttons,
            text="Restaurar padrão",
            command=self._reset,
            bg="#20242e",
            fg="#e9edf2",
            activebackground="#2d3342",
            relief="flat",
            font=("Segoe UI", 10),
            padx=16,
            pady=9,
            cursor="hand2",
        ).pack(side="right", padx=10)
        tk.Button(
            buttons,
            text="Logs de atualização",
            command=self._open_logs_window,
            bg="#20242e",
            fg="#8ff0bb",
            activebackground="#2d3342",
            relief="flat",
            font=("Segoe UI", 10),
            padx=14,
            pady=9,
            cursor="hand2",
        ).pack(side="right")

        # Scrollable content area
        container = tk.Frame(self, bg="#11131a")
        container.pack(fill="both", expand=True)
        canvas = tk.Canvas(container, bg="#11131a", highlightthickness=0)
        scrollbar = ttk.Scrollbar(container, orient="vertical", command=canvas.yview)
        body = tk.Frame(canvas, bg="#11131a")

        body.bind(
            "<Configure>",
            lambda e: canvas.configure(scrollregion=canvas.bbox("all")),
        )
        win_id = canvas.create_window((0, 0), window=body, anchor="nw")
        canvas.bind(
            "<Configure>",
            lambda e: canvas.itemconfigure(win_id, width=e.width),
        )
        canvas.configure(yscrollcommand=scrollbar.set)
        canvas.pack(side="left", fill="both", expand=True, padx=(28, 4), pady=8)
        scrollbar.pack(side="right", fill="y", padx=(0, 8), pady=8)

        def _on_mousewheel(event):
            canvas.yview_scroll(int(-1 * (event.delta / 120)), "units")

        canvas.bind_all("<MouseWheel>", _on_mousewheel)

        self._label(body, "Times acompanhados (separe por vírgula)").pack(fill="x", pady=(4, 4))
        self.teams = tk.Entry(
            body,
            bg="#20242e",
            fg="white",
            insertbackground="white",
            relief="flat",
            font=("Segoe UI", 11),
        )
        self.teams.pack(fill="x", ipady=8)
        self.teams.insert(0, ", ".join(self.config_data["teams"]))

        teams_box = tk.LabelFrame(
            body,
            text=" Times populares (clique para selecionar) ",
            fg="#8ff0bb",
            bg="#11131a",
            font=("Segoe UI", 10, "bold"),
            bd=1,
            relief="groove",
        )
        teams_box.pack(fill="x", pady=(10, 4))
        self.team_vars = {}
        selected_lower = {t.lower() for t in self.config_data["teams"]}
        for idx, team in enumerate(POPULAR_TEAMS):
            var = tk.BooleanVar(value=team.lower() in selected_lower)
            self.team_vars[team] = var
            chk = tk.Checkbutton(
                teams_box,
                text=team,
                variable=var,
                command=lambda name=team, v=var: self._toggle_team(name, v.get()),
                fg="#e9edf2",
                bg="#11131a",
                activebackground="#11131a",
                activeforeground="#8ff0bb",
                selectcolor="#20242e",
                font=("Segoe UI", 9),
                anchor="w",
            )
            chk.grid(row=idx // 3, column=idx % 3, sticky="w", padx=8, pady=1)
        for col in range(3):
            teams_box.grid_columnconfigure(col, weight=1)
        self.teams.bind("<KeyRelease>", lambda _e: self._sync_team_checks())

        self._label(body, "Competições acompanhadas (separe por vírgula)").pack(fill="x", pady=(14, 4))
        self.competitions = tk.Entry(
            body,
            bg="#20242e",
            fg="white",
            insertbackground="white",
            relief="flat",
            font=("Segoe UI", 11),
        )
        self.competitions.pack(fill="x", ipady=8)
        self.competitions.insert(0, ", ".join(self.config_data["competitions"]))

        alerts = tk.LabelFrame(
            body,
            text=" Alertas de Futebol ",
            fg="#8ff0bb",
            bg="#11131a",
            font=("Segoe UI", 10, "bold"),
            bd=1,
            relief="groove",
        )
        alerts.pack(fill="x", pady=(16, 8))
        self.alert_vars = {}
        for key, label in [
            ("goals", "Gol"),
            ("match_start", "Início da partida"),
            ("match_end", "Fim da partida"),
            ("news", "Notícias"),
        ]:
            var = tk.BooleanVar(value=self.config_data["alerts"].get(key, True))
            self.alert_vars[key] = var
            self._check(alerts, label, var).pack(anchor="w", padx=12, pady=3)

        options = tk.LabelFrame(
            body,
            text=" Aparência e Windows ",
            fg="#8ff0bb",
            bg="#11131a",
            font=("Segoe UI", 10, "bold"),
            bd=1,
            relief="groove",
        )
        options.pack(fill="x", pady=(8, 8))
        pos_row = tk.Frame(options, bg="#11131a")
        pos_row.pack(fill="x", padx=12, pady=(8, 4))
        self._label(pos_row, "Posição na tela").pack(side="left")
        self.position = ttk.Combobox(
            pos_row,
            values=["top-center", "top-left", "top-right"],
            state="readonly",
            width=18,
        )
        self.position.set(self.config_data["appearance"].get("position", "top-center"))
        self.position.pack(side="left", padx=16)

        focus_row = tk.Frame(options, bg="#11131a")
        focus_row.pack(fill="x", padx=12, pady=(4, 4))
        self._label(focus_row, "Preferência de exibição").pack(side="left")
        self.focus_mode = ttk.Combobox(
            focus_row,
            values=["multimidia", "dot", "futebol", "jogos"],
            state="readonly",
            width=18,
        )
        self.focus_mode.set(self.config_data["appearance"].get("focus_mode", "multimidia"))
        self.focus_mode.pack(side="left", padx=16)

        self.compact = tk.BooleanVar(value=self.config_data["appearance"].get("compact", False))
        self.startup = tk.BooleanVar(value=self.config_data["appearance"].get("start_with_windows", False))
        self.gaming = tk.BooleanVar(value=self.config_data.get("gaming", {}).get("enabled", True))
        self._check(options, "Modo compacto", self.compact).pack(anchor="w", padx=12, pady=3)
        self._check(options, "Iniciar automaticamente com o Windows", self.startup).pack(anchor="w", padx=12, pady=3)
        self._check(options, "Modo Gaming (mostrar CPU, GPU, RAM e FPS ao abrir jogos)", self.gaming).pack(anchor="w", padx=12, pady=(3, 8))

        utility = tk.LabelFrame(body, text=" Central de utilidades ", fg="#8ff0bb",
                                bg="#11131a", font=("Segoe UI", 10, "bold"), bd=1, relief="groove")
        utility.pack(fill="x", pady=(8, 8))
        prefs = self.config_data.get("utilities", {})
        self.weather_city = tk.StringVar(value=prefs.get("city", ""))
        self.clipboard_history = tk.BooleanVar(value=prefs.get("clipboard_history", False))
        self.privacy_indicators = tk.BooleanVar(value=prefs.get("privacy_indicators", True))
        city_row = tk.Frame(utility, bg="#11131a")
        city_row.pack(fill="x", padx=12, pady=6)
        self._label(city_row, "Cidade (clima e qualidade do ar)").pack(side="left")
        ttk.Entry(city_row, textvariable=self.weather_city, width=20).pack(side="left", padx=8, fill="x", expand=True)
        self._check(utility, "Histórico de textos copiados (somente nesta sessão)", self.clipboard_history).pack(anchor="w", padx=12)
        self._check(utility, "Indicadores de câmera e microfone (quando detectáveis)", self.privacy_indicators).pack(anchor="w", padx=12)
        tk.Label(utility, text="O clima envia apenas a cidade selecionada ao Open-Meteo.\nNão copie senhas com o histórico de textos ativado.",
                 fg="#a5adbc", bg="#11131a", justify="left", anchor="w", wraplength=460).pack(fill="x", padx=12, pady=6)

        updates = tk.LabelFrame(
            body,
            text=" Atualizações ",
            fg="#8ff0bb",
            bg="#11131a",
            font=("Segoe UI", 10, "bold"),
            bd=1,
            relief="groove",
        )
        updates.pack(fill="x", pady=(8, 12))
        self.auto_update = tk.BooleanVar(value=self.config_data["updates"].get("auto_update", True))
        self.force_update = tk.BooleanVar(value=self.config_data["updates"].get("force_update", False))
        self._check(updates, "Buscar e instalar atualizações automaticamente (a cada 30 min)", self.auto_update).pack(anchor="w", padx=12, pady=3)
        self._check(updates, "Force Update — reinstalar a release mesmo na mesma versão", self.force_update).pack(anchor="w", padx=12, pady=(3, 8))

    def _toggle_team(self, team, checked):
        current = [x.strip() for x in self.teams.get().split(",") if x.strip()]
        lower_map = {x.lower(): i for i, x in enumerate(current)}
        if checked and team.lower() not in lower_map:
            current.append(team)
        elif not checked and team.lower() in lower_map:
            current = [x for x in current if x.lower() != team.lower()]
        self.teams.delete(0, tk.END)
        self.teams.insert(0, ", ".join(current))

    def _sync_team_checks(self):
        current = {x.strip().lower() for x in self.teams.get().split(",") if x.strip()}
        for team, var in self.team_vars.items():
            var.set(team.lower() in current)

    def _save(self):
        data = load_config()
        data["teams"] = [x.strip() for x in self.teams.get().split(",") if x.strip()]
        data["competitions"] = [x.strip() for x in self.competitions.get().split(",") if x.strip()]
        data["alerts"] = {key: var.get() for key, var in self.alert_vars.items()}
        data["appearance"]["position"] = self.position.get()
        data["appearance"]["focus_mode"] = self.focus_mode.get()
        data["appearance"]["compact"] = self.compact.get()
        data["appearance"]["start_with_windows"] = self.startup.get()
        data.setdefault("gaming", {})["enabled"] = self.gaming.get()
        data["utilities"] = {"city": self.weather_city.get().strip()[:120],
                             "clipboard_history": self.clipboard_history.get(),
                             "privacy_indicators": self.privacy_indicators.get()}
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
        self.status_label.config(text="✓ Salvo e aplicado!")
        self.after(3000, lambda: self.status_label.config(text=""))

    def _reset(self):
        from config import DEFAULT_CONFIG
        data = save_config(DEFAULT_CONFIG)
        set_startup_enabled(data["appearance"].get("start_with_windows", False))
        self.teams.delete(0, tk.END)
        self.teams.insert(0, ", ".join(data["teams"]))
        self._sync_team_checks()
        self.competitions.delete(0, tk.END)
        self.competitions.insert(0, ", ".join(data["competitions"]))
        for key, var in self.alert_vars.items():
            var.set(data["alerts"].get(key, True))
        self.position.set(data["appearance"].get("position", "top-center"))
        self.focus_mode.set(data["appearance"].get("focus_mode", "multimidia"))
        self.compact.set(data["appearance"].get("compact", False))
        self.startup.set(data["appearance"].get("start_with_windows", False))
        self.gaming.set(data.get("gaming", {}).get("enabled", True))
        self.weather_city.set(data["utilities"]["city"])
        self.clipboard_history.set(data["utilities"]["clipboard_history"])
        self.privacy_indicators.set(data["utilities"]["privacy_indicators"])
        self.auto_update.set(data["updates"].get("auto_update", True))
        self.force_update.set(data["updates"].get("force_update", False))
        self.status_label.config(text="✓ Padrões restaurados!")
        self.after(3000, lambda: self.status_label.config(text=""))

    def _open_logs_window(self, close_parent=False):
        win = tk.Toplevel(self)
        win.title(f"Island — Logs de atualização (v{get_installed_version()})")
        if close_parent:
            win.protocol("WM_DELETE_WINDOW", self.destroy)
        win.geometry("620x520")
        win.minsize(480, 380)
        win.configure(bg="#11131a")

        header = tk.Frame(win, bg="#11131a")
        header.pack(fill="x", padx=22, pady=(18, 8))
        tk.Label(
            header,
            text="Logs de atualização",
            fg="#8ff0bb",
            bg="#11131a",
            font=("Segoe UI", 18, "bold"),
        ).pack(side="left")
        tk.Label(
            header,
            text=f"Instalada: v{get_installed_version()}",
            fg="#9da4b3",
            bg="#11131a",
            font=("Segoe UI", 10),
        ).pack(side="right", pady=4)

        frame = tk.Frame(win, bg="#11131a")
        frame.pack(fill="both", expand=True, padx=22, pady=(4, 18))
        text_box = tk.Text(
            frame,
            bg="#171b24",
            fg="#e9edf2",
            relief="flat",
            wrap="word",
            font=("Segoe UI", 10),
            padx=14,
            pady=12,
        )
        scroll = ttk.Scrollbar(frame, orient="vertical", command=text_box.yview)
        text_box.configure(yscrollcommand=scroll.set)
        text_box.pack(side="left", fill="both", expand=True)
        scroll.pack(side="right", fill="y")

        text_box.tag_configure("tag", foreground="#8ff0bb", font=("Segoe UI", 12, "bold"))
        text_box.tag_configure("date", foreground="#8e96a8", font=("Segoe UI", 9))
        text_box.tag_configure("body", foreground="#dde2ec", font=("Segoe UI", 10))
        text_box.insert("end", "Carregando notas das versões...\n", "date")
        text_box.config(state="disabled")

        def load_logs():
            entries = fetch_release_logs(limit=12)

            def render():
                if not win.winfo_exists():
                    return
                text_box.config(state="normal")
                text_box.delete("1.0", "end")
                if not entries:
                    text_box.insert("end", "Nenhuma nota de atualização disponível no momento.\n", "date")
                else:
                    for item in entries:
                        text_box.insert("end", f"{item['tag']}", "tag")
                        if item.get("date"):
                            text_box.insert("end", f"  ({item['date']})", "date")
                        text_box.insert("end", "\n" + item.get("body", "") + "\n\n", "body")
                text_box.config(state="disabled")

            win.after(0, render)

        threading.Thread(target=load_logs, daemon=True).start()


if __name__ == "__main__":
    app = ConfigApp()
    if "--logs" in sys.argv:
        app.withdraw()
        app._open_logs_window(close_parent=True)
    app.mainloop()
