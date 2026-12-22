"""GUI-thread state for local files and optional session clipboard history."""
from datetime import datetime
from pathlib import Path
import os

from PySide6.QtCore import QObject, Property, QMimeData, QUrl, Signal, Slot
from PySide6.QtWidgets import QApplication, QFileDialog

from utility_data import downloads_folder


class UtilityController(QObject):
    clipboardChanged = Signal()
    filesChanged = Signal()
    enabledChanged = Signal()

    def __init__(self, settings):
        super().__init__()
        self._history = []
        self._files = []
        self._enabled = False
        self._skip_clipboard = False
        self._clipboard = QApplication.clipboard()
        self._clipboard.dataChanged.connect(self._capture)
        self.configure(settings)

    @Property(bool, notify=enabledChanged)
    def clipboardEnabled(self):
        return self._enabled

    @Property("QVariantList", notify=clipboardChanged)
    def clipboardItems(self):
        return list(self._history)

    @Property("QVariantList", notify=filesChanged)
    def files(self):
        return list(self._files)

    def configure(self, settings):
        enabled = settings.get("clipboard_history") is True
        if enabled != self._enabled:
            self._enabled = enabled
            self.clearClipboard()
            self.enabledChanged.emit()

    @Slot()
    def _capture(self):
        if not self._enabled or self._skip_clipboard:
            return
        mime = self._clipboard.mimeData()
        if mime is None or mime.hasUrls() or not mime.hasText():
            return
        for fmt in mime.formats():
            lowered = fmt.lower()
            if "excludeclipboardcontentfrommonitorprocessing" in lowered:
                return
            if "canincludeinclipboardhistory" in lowered and bytes(mime.data(fmt))[:4] == b"\0\0\0\0":
                return
            if "concealed" in lowered or "password" in lowered:
                return
        text = mime.text()
        if not text.strip() or len(text) > 4096:
            return
        self._history = [{"text": text, "time": datetime.now().strftime("%H:%M")}] + [
            row for row in self._history if row["text"] != text
        ][:19]
        self.clipboardChanged.emit()

    @Slot(int)
    def restoreClipboard(self, index):
        if not self._enabled or not 0 <= index < len(self._history):
            return
        self._skip_clipboard = True
        try:
            self._clipboard.setText(self._history[index]["text"])
        finally:
            self._skip_clipboard = False

    @Slot()
    def clearClipboard(self):
        self._history = []
        self.clipboardChanged.emit()

    def _add_paths(self, paths):
        existing = {os.path.normcase(row["path"]) for row in self._files}
        for raw in paths:
            if len(self._files) >= 20:
                break
            try:
                path = Path(raw).absolute()
                if os.path.normcase(str(path)) in existing or not path.exists():
                    continue
                directory = path.is_dir()
                if not directory and not path.is_file():
                    continue
                self._files.append({"path": str(path), "name": path.name or str(path),
                                    "directory": directory, "bytes": None if directory else path.stat().st_size})
                existing.add(os.path.normcase(str(path)))
            except (OSError, ValueError):
                continue
        self.filesChanged.emit()

    @Slot("QVariantList")
    def addDropped(self, urls):
        paths = []
        for value in urls[:20]:
            url = value if isinstance(value, QUrl) else QUrl(str(value))
            if url.isLocalFile():
                paths.append(url.toLocalFile())
        self._add_paths(paths)

    @Slot()
    def pickFiles(self):
        paths, _ = QFileDialog.getOpenFileNames(None, "Adicionar à bandeja", str(Path.home()))
        self._add_paths(paths)

    @Slot()
    def pickFolder(self):
        path = QFileDialog.getExistingDirectory(None, "Adicionar pasta à bandeja", str(Path.home()))
        if path:
            self._add_paths([path])

    @Slot(int)
    def removeFile(self, index):
        if 0 <= index < len(self._files):
            self._files.pop(index)
            self.filesChanged.emit()

    @Slot()
    def clearFiles(self):
        self._files = []
        self.filesChanged.emit()

    @Slot()
    def copyFiles(self):
        urls = [QUrl.fromLocalFile(row["path"]) for row in self._files if Path(row["path"]).exists()]
        if urls:
            mime = QMimeData()
            mime.setUrls(urls)
            self._clipboard.setMimeData(mime)

    @Slot(int)
    def revealFile(self, index):
        if not 0 <= index < len(self._files):
            return
        path = Path(self._files[index]["path"])
        # Reveal files instead of executing them.
        from PySide6.QtGui import QDesktopServices
        directory = path if path.is_dir() else path.parent
        if directory.is_dir():
            QDesktopServices.openUrl(QUrl.fromLocalFile(str(directory)))

    @Slot()
    def openDownloads(self):
        from PySide6.QtGui import QDesktopServices
        path = downloads_folder()
        if path.is_dir():
            QDesktopServices.openUrl(QUrl.fromLocalFile(str(path)))
