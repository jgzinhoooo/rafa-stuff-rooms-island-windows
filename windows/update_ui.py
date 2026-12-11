from threading import Thread

from PySide6.QtCore import QObject, Qt, Signal, Slot
from PySide6.QtWidgets import QDialog, QHBoxLayout, QLabel, QProgressBar, QPushButton, QVBoxLayout

from updater import check_for_update, check_update_status


class UpdateCenter(QObject):
    available = Signal(str)
    progress = Signal("QVariantMap")
    finished = Signal()
    _checked = Signal(object)
    _prepared = Signal(bool)

    def __init__(self, tray_menu, installed_version, resource_root, install_dir):
        super().__init__(tray_menu)
        self.installed_version = installed_version
        self.resource_root = resource_root
        self.install_dir = install_dir
        self.version = ""
        self.job = ""
        self.reported_end = False

        self.menu = tray_menu.addMenu("Atualizações")
        self.menu_version = self.menu.addAction(f"Versão instalada: v{installed_version}")
        self.menu_version.setEnabled(False)
        self.menu_status = self.menu.addAction("Aguardando verificação")
        self.menu_status.setEnabled(False)
        self.menu.addSeparator()
        self.menu.addAction("Abrir janela de atualizações", self.show)
        self.menu_check = self.menu.addAction("Verificar agora", self.manual_check)
        self.menu_apply = self.menu.addAction("Atualizar agora", self.install)

        self.window = QDialog()
        self.window.setWindowFlags(Qt.WindowType.Window)
        self.window.setWindowTitle("Atualizações do Island")
        self.window.resize(470, 215)
        self.window.setMinimumWidth(440)
        self.window.setStyleSheet("""
            QDialog { background: #141821; color: #EDF2FA; }
            QLabel { color: #EDF2FA; }
            QPushButton { background: #252E3E; color: #EDF2FA; border: 1px solid #354459;
                          border-radius: 7px; min-height: 32px; padding: 0 12px; }
            QPushButton:hover { background: #303D54; }
            QPushButton:disabled { color: #8390A5; }
            QProgressBar { background: #232D3C; border: 0; border-radius: 4px; max-height: 8px; }
            QProgressBar::chunk { background: #A7D6FF; border-radius: 4px; }
        """)
        layout = QVBoxLayout(self.window)
        layout.setContentsMargins(22, 20, 22, 20)
        layout.setSpacing(10)
        title = QLabel("Atualizações")
        title.setStyleSheet("font-size: 21px; font-weight: 600;")
        self.info = QLabel(f"Island v{installed_version}")
        self.info.setStyleSheet("color: #A9B8CF;")
        self.status = QLabel("Consulte o GitHub para procurar uma atualização.")
        self.status.setWordWrap(True)
        self.status.setTextFormat(Qt.TextFormat.PlainText)
        self.bar = QProgressBar()
        self.bar.setTextVisible(False)
        self.bar.hide()
        self.check_button = QPushButton("Verificar agora")
        self.check_button.clicked.connect(self.manual_check)
        self.apply_button = QPushButton("Atualizar agora")
        self.apply_button.clicked.connect(self.install)
        close = QPushButton("Fechar")
        close.clicked.connect(self.window.hide)
        buttons = QHBoxLayout()
        buttons.addWidget(self.check_button)
        buttons.addWidget(self.apply_button)
        buttons.addStretch(1)
        buttons.addWidget(close)
        layout.addWidget(title)
        layout.addWidget(self.info)
        layout.addWidget(self.status)
        layout.addWidget(self.bar)
        layout.addStretch(1)
        layout.addLayout(buttons)

        self._checked.connect(self._receive_check, Qt.ConnectionType.QueuedConnection)
        self.progress.connect(self._receive_progress, Qt.ConnectionType.QueuedConnection)
        self._prepared.connect(self._receive_prepared, Qt.ConnectionType.QueuedConnection)
        self._sync_controls()

    @Slot()
    def show(self):
        self.window.showNormal()
        self.window.raise_()
        self.window.activateWindow()

    @Slot()
    def manual_check(self):
        self.show()
        self.check(manual=True)

    @Slot()
    def check(self, *, manual=False):
        if self.job:
            return
        self.job = "check"
        self._set_status("Verificando atualizações…")
        self._set_bar(show=True)
        self._sync_controls()

        def worker():
            try:
                result = check_update_status(self.resource_root, manual=manual)
            except Exception:
                result = {"status": "error", "message": "Não foi possível verificar as atualizações."}
            self._checked.emit(result)

        Thread(target=worker, daemon=True).start()

    @Slot()
    def install(self):
        if self.job == "install":
            self.show()
            return
        if self.job or not self.version:
            return
        self.show()
        self.job = "install"
        self.reported_end = False
        self._set_status(f"Preparando o download da versão {self.version}…")
        self._set_bar(show=True)
        self._sync_controls()

        def worker():
            try:
                result = check_for_update(
                    self.resource_root, self.install_dir, manual=True,
                    progress_cb=lambda **data: self.progress.emit(data),
                )
            except Exception:
                result = False
            self._prepared.emit(result)

        Thread(target=worker, daemon=True).start()

    @Slot(object)
    def _receive_check(self, result):
        self.job = ""
        self.version = result["version"] if result.get("status") == "available" else ""
        message = (
            f"Versão {self.version} disponível. Selecione Atualizar agora para instalar."
            if self.version else result.get("message", "Não foi possível verificar as atualizações.")
        )
        if self.version:
            self.menu.setTitle(f"Atualizações · v{self.version} disponível")
        else:
            self.menu.setTitle("Atualizações")
        self._set_status(message)
        self._set_bar()
        self.available.emit(self.version)
        self._sync_controls()

    @Slot("QVariantMap")
    def _receive_progress(self, info):
        version = info.get("version", "") or self.version
        stage = info.get("stage")
        if stage == "download" and info.get("active"):
            downloaded, total = info.get("downloaded", 0), info.get("total_bytes", 0)
            size = f"{downloaded / 1_048_576:.1f}".replace(".", ",") + " MB"
            if total > 0:
                percent = min(100, downloaded * 100 // total)
                self._set_status(f"Baixando v{version} · {percent}% · {size}")
                self._set_bar(show=True, value=percent)
            else:
                self._set_status(f"Baixando v{version} · {size} recebidos")
                self._set_bar(show=True)
            return
        if stage == "install" and info.get("active"):
            self._set_status({
                "checksum": "Verificando a integridade do pacote…",
                "extract": "Descompactando a atualização…",
                "smoke": "Testando a abertura da nova versão…",
            }.get(info.get("step"), "Preparando a instalação…"))
            self._set_bar(show=True)
            return
        if stage == "done" and info.get("active"):
            self._set_status("Validação concluída. O Island será reiniciado para instalar a atualização.")
            self._set_bar(show=True)
            return
        self.reported_end = True
        if stage in ("current", "blocked"):
            self.version = ""
            self.menu.setTitle("Atualizações")
            self.available.emit("")
        self._set_status(info.get("message") or "Não foi possível preparar a atualização.")
        self._set_bar()

    @Slot(bool)
    def _receive_prepared(self, ready):
        if ready:
            self.finished.emit()
            return
        self.job = ""
        if not self.reported_end:
            self.progress.emit({
                "active": False, "stage": "error",
                "message": "Não foi possível preparar a atualização. Tente novamente ou consulte os logs.",
            })
        self._sync_controls()

    def _set_status(self, text):
        self.status.setText(text)
        self.menu_status.setText(text)

    def _set_bar(self, show=False, value=None):
        self.bar.setVisible(show)
        if show:
            if value is None:
                self.bar.setRange(0, 0)
            else:
                self.bar.setRange(0, 100)
                self.bar.setValue(value)

    def _sync_controls(self):
        idle = not self.job
        self.check_button.setEnabled(idle)
        self.menu_check.setEnabled(idle)
        self.apply_button.setEnabled(idle and bool(self.version))
        self.menu_apply.setEnabled(idle and bool(self.version))
        self.menu_apply.setText(f"Atualizar para v{self.version}" if self.version else "Atualizar agora")
