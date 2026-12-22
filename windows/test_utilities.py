import os
from datetime import datetime, timezone
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from utility_data import DownloadSampler, HardwareSampler, moon_phase, weather_for_city


class UtilityDataTests(unittest.TestCase):
    def test_download_sample_and_completion(self):
        with tempfile.TemporaryDirectory() as tmp:
            partial = Path(tmp) / "video.mp4.crdownload"
            partial.write_bytes(b"a" * 100)
            (Path(tmp) / "other.txt").write_text("not a download")
            sampler = DownloadSampler()
            first = sampler.sample(tmp, 10)
            self.assertEqual(first["count"], 1)
            self.assertIsNone(first["rate"])
            partial.write_bytes(b"a" * 300)
            second = sampler.sample(tmp, 12)
            self.assertEqual(second["rate"], 100)
            self.assertEqual(second["items"][0]["name"], "video.mp4")
            self.assertEqual(second["items"][0]["state"], "gravando")
            partial.rename(Path(tmp) / "video.mp4")
            done = sampler.sample(tmp, 14)
            self.assertEqual(done["items"], [])
            self.assertEqual(done["history"], [])

    def test_no_city_does_not_connect(self):
        with patch("utility_data._get_json") as network:
            self.assertEqual(weather_for_city(" "), {"status": "unconfigured"})
            network.assert_not_called()

    def test_weather_and_missing_air(self):
        forecast = {
            "current": {"time": "2026-12-22T09:15", "temperature_2m": 23},
            "hourly": {"time": ["2026-12-22T09:00", "2026-12-22T10:00"],
                       "temperature_2m": [23, 25], "weather_code": [0, 1],
                       "visibility": [12000, 13000], "uv_index": [2, 4]},
            "daily": {"sunrise": ["2026-12-22T06:00"], "daylight_duration": [48000]},
        }
        location = {"results": [{"name": "Test", "latitude": 0, "longitude": 0}]}
        with patch("utility_data._get_json", side_effect=[location, forecast, OSError()]):
            result = weather_for_city("Test")
        self.assertEqual(result["status"], "ok")
        self.assertEqual(result["hours"][0]["time"], "10:00")
        self.assertEqual(result["visibility"], 12000)
        self.assertEqual(result["air"], {})
        self.assertIsNone(result["sunset"])

    def test_moon_and_unknown_gpu(self):
        self.assertEqual(moon_phase(datetime(2000, 1, 6, 18, 14, tzinfo=timezone.utc))["lit"], 0)
        class UnavailableGpu:
            def sample(self, unavailable=0):
                return unavailable
        data = HardwareSampler(UnavailableGpu()).sample()
        self.assertIsNone(data["gpu"])
        self.assertGreater(data["ram_total"], 0)


class UtilityGuiTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")
        os.environ.setdefault("QT_QUICK_BACKEND", "software")
        from PySide6.QtWidgets import QApplication
        cls.app = QApplication.instance() or QApplication([])

    def test_file_tray_and_clipboard(self):
        from utility_controller import UtilityController
        from PySide6.QtCore import QUrl
        controller = UtilityController({})
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "notes.txt"
            path.write_text("original")
            controller.addDropped([QUrl.fromLocalFile(str(path)), QUrl.fromLocalFile(str(path))])
            self.assertEqual(len(controller.files), 1)
            controller.clearFiles()
            self.assertTrue(path.exists())
        self.app.clipboard().setText("ignored")
        self.assertEqual(controller.clipboardItems, [])
        controller.configure({"clipboard_history": True})
        self.app.clipboard().setText("kept")
        self.app.processEvents()
        self.assertEqual(controller.clipboardItems[0]["text"], "kept")
        controller.configure({})
        self.assertEqual(controller.clipboardItems, [])

    def test_all_deck_pages_load(self):
        from PySide6.QtCore import QUrl
        from PySide6.QtQuick import QQuickView
        from utility_controller import UtilityController
        from shiboken6 import delete
        controller = UtilityController({})
        view = QQuickView()
        view.setSource(QUrl.fromLocalFile(str(Path(__file__).resolve().parent.parent / "island" / "UtilityDeck.qml")))
        try:
            self.assertEqual(view.status(), QQuickView.Status.Ready, [e.toString() for e in view.errors()])
            root = view.rootObject()
            root.setProperty("controller", controller)
            root.setProperty("width", 364)
            root.setProperty("readings", {"downloads": {"available": True, "count": 1, "rate": 1024,
                "items": [{"name": "example.zip", "bytes": 1024, "rate": 100, "state": "gravando"}], "history": [1, 10]},
                "hardware": {"cpu": 15, "gpu": None, "ram": 30, "ram_used": 4, "ram_total": 16, "disk": 25}})
            root.setProperty("weather", {"status": "ok", "city": "Test", "current": {"temperature_2m": 25},
                "moon": {"phase": "Nova", "lit": 0}, "air": {"us_aqi": 42, "pm2_5": 9}})
            root.setProperty("devices", [{"name": "Test device", "battery": 81}, {"name": "Unknown", "battery": None}])
            for page in range(1, 10):
                root.setProperty("page", page)
                self.app.processEvents()
                self.assertGreater(root.property("implicitHeight"), 100)
                self.assertLess(root.property("implicitHeight"), 520)
        finally:
            delete(view)
            delete(controller)


if __name__ == "__main__":
    unittest.main()
