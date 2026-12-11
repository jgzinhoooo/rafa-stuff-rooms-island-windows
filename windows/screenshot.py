from concurrent.futures import Future, TimeoutError
from datetime import datetime
from pathlib import Path
from uuid import uuid4

from PySide6.QtCore import QIODevice, QObject, QSaveFile, QStandardPaths, Qt, Signal, Slot
from PySide6.QtGui import QGuiApplication, QImage


class DesktopScreenshot(QObject):
    requested = Signal(object)

    def __init__(self, parent):
        super().__init__(parent)
        self.requested.connect(self._grab_primary, Qt.ConnectionType.QueuedConnection)

    def capture(self):
        result = Future()
        self.requested.emit(result)
        try:
            image = result.result(timeout=3)
        except TimeoutError:
            result.cancel()
            return 504, {"error": "O Windows demorou para capturar a tela."}
        if image.isNull():
            return 409, {"error": "A tela principal do Windows está indisponível."}

        location = QStandardPaths.writableLocation(QStandardPaths.StandardLocation.PicturesLocation)
        error = {"error": "Não foi possível salvar a captura na pasta Imagens do PC."}
        if not location:
            return 500, error
        try:
            directory = Path(location) / "Island"
            directory.mkdir(parents=True, exist_ok=True)
            timestamp = datetime.now().strftime("%Y-%m-%d_%H-%M-%S")
            filename = f"Island_{timestamp}_{uuid4().hex[:8]}.png"
            output = QSaveFile(str(directory / filename))
            if not output.open(QIODevice.OpenModeFlag.WriteOnly):
                return 500, error
            if not image.save(output, "PNG"):
                output.cancelWriting()
                return 500, error
            if not output.commit():
                return 500, error
        except OSError:
            return 500, error
        return 200, {"message": "Print salvo em Imagens → Island no PC."}

    @Slot(object)
    def _grab_primary(self, result):
        if not result.set_running_or_notify_cancel():
            return
        try:
            screen = QGuiApplication.primaryScreen()
            image = screen.grabWindow(0).toImage() if screen else QImage()
        except RuntimeError:
            image = QImage()
        result.set_result(image)
