"""Keep official Windows attribution limited to the project brand."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OWNER = "Rafa Stuff Rooms"
COPYRIGHT = "Copyright (c) 2026 " + OWNER


class AttributionTests(unittest.TestCase):
    def test_license_credit(self):
        lines = (ROOT / "LICENSE").read_text(encoding="utf-8").splitlines()
        self.assertEqual(lines[1], COPYRIGHT)

    def test_installer_credit(self):
        source = (ROOT / "windows" / "installer.py").read_text(encoding="utf-8")
        credits = re.findall(r'Copyright \(c\) 2026 [^"\\\r\n]+', source)
        self.assertEqual(credits, [COPYRIGHT])
        footer = re.findall(r'Island Proprietary License • © 2026 [^"\r\n]+', source)
        self.assertEqual(footer, ["Island Proprietary License • © 2026 " + OWNER])

    def test_executable_metadata(self):
        source = (ROOT / "windows" / "version_info.py").read_text(encoding="utf-8")
        credits = re.findall(r"StringStruct\(u'LegalCopyright', u'([^']+)'\)", source)
        self.assertEqual(credits, [COPYRIGHT])


if __name__ == "__main__":
    unittest.main()
