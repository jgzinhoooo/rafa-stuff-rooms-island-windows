from PySide6.QtCore import Qt, Slot
from PySide6.QtWidgets import (
    QDialog, QDialogButtonBox, QFormLayout, QLabel, QLineEdit, QPushButton, QVBoxLayout,
)


OPENAI_ENDPOINT = "https://api.openai.com/v1/chat/completions"


class AssistantDialog(QDialog):
    def __init__(self, assistant):
        super().__init__()
        self.assistant = assistant
        self.setWindowFlags(Qt.WindowType.Window)
        self.setWindowTitle("Configurar Assistente do Island")
        self.setMinimumWidth(490)
        self.setStyleSheet("""
            QDialog { background: #141821; }
            QLabel { color: #EDF2FA; }
            QLineEdit { background: #1A2230; color: #EDF2FA; border: 1px solid #465970;
                        border-radius: 7px; padding: 7px 9px; }
            QLineEdit:focus { border-color: #A7D6FF; }
            QPushButton { background: #252E3E; color: #EDF2FA; border: 1px solid #354459;
                          border-radius: 7px; min-height: 32px; padding: 0 12px; }
            QPushButton:hover { background: #303D54; }
        """)
        layout = QVBoxLayout(self)
        layout.setContentsMargins(22, 20, 22, 20)
        layout.setSpacing(12)
        title = QLabel("Assistente do Island")
        title.setStyleSheet("font-size: 21px; font-weight: 600;")
        intro = QLabel("Configure o provedor de IA que o Island usa quando o celular está conectado por USB.")
        intro.setWordWrap(True)
        intro.setStyleSheet("color: #A9B8CF;")
        layout.addWidget(title)
        layout.addWidget(intro)

        self.endpoint = QLineEdit()
        self.endpoint.setPlaceholderText(OPENAI_ENDPOINT)
        self.endpoint.setMaxLength(2048)
        self.model = QLineEdit()
        self.model.setPlaceholderText("Nome do modelo no provedor")
        self.model.setMaxLength(128)
        self.key = QLineEdit()
        self.key.setEchoMode(QLineEdit.EchoMode.Password)
        self.key.setInputMethodHints(Qt.InputMethodHint.ImhSensitiveData | Qt.InputMethodHint.ImhNoPredictiveText)
        self.key.setMaxLength(2048)
        form = QFormLayout()
        form.setSpacing(10)
        form.addRow("&URL HTTPS", self.endpoint)
        form.addRow("&Modelo", self.model)
        form.addRow("&Chave da API", self.key)
        layout.addLayout(form)

        self.status = QLabel()
        self.status.setWordWrap(True)
        self.status.setTextFormat(Qt.TextFormat.PlainText)
        layout.addWidget(self.status)

        buttons = QDialogButtonBox()
        save = QPushButton("Salvar")
        save.setDefault(True)
        buttons.addButton(save, QDialogButtonBox.ButtonRole.AcceptRole)
        buttons.addButton(QPushButton("Fechar"), QDialogButtonBox.ButtonRole.RejectRole)
        buttons.accepted.connect(self._save)
        buttons.rejected.connect(self.reject)
        layout.addWidget(buttons)

    @Slot()
    def show_settings(self):
        if not self.isVisible():
            self.key.clear()
            _, state = self.assistant.settings()
            self._load_fields(state)
            self.model.setFocus()
        self.showNormal()
        self.raise_()
        self.activateWindow()

    def hideEvent(self, event):
        self.key.clear()
        super().hideEvent(event)

    def _load_fields(self, state):
        self.endpoint.setText(state.get("endpoint") or OPENAI_ENDPOINT)
        self.model.setText(state.get("model", ""))
        if state.get("hasKey"):
            self.key.setPlaceholderText("Deixe em branco para manter a chave salva")
            self._message("Chave salva e protegida na sua conta do Windows.")
        else:
            self.key.setPlaceholderText("Cole a chave do provedor")
            self._message("Nenhuma chave foi salva.")

    @Slot()
    def _save(self):
        status, state = self.assistant.configure({
            "endpoint": self.endpoint.text(),
            "model": self.model.text(),
            "apiKey": self.key.text(),
        })
        if status != 200:
            self._message(state.get("error", "Não foi possível salvar a configuração."), error=True)
            return
        self.key.clear()
        self._load_fields(state)
        if state.get("hasKey"):
            self._message("Configuração salva. Abra o assistente no celular para usar sua API.")
        else:
            self._message("Configuração salva. Adicione uma chave para usar o assistente.")

    def _message(self, text, *, error=False):
        self.status.setText(text)
        self.status.setStyleSheet("color: #FFAAA8;" if error else "color: #A9B8CF;")
