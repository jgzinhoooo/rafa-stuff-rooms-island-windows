import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def _version_tuple():
    try:
        data = json.loads((ROOT / "version.json").read_text(encoding="utf-8"))
        raw = str(data.get("version", "1.0.0"))
    except (OSError, ValueError, TypeError):
        raw = "1.0.0"
    nums = [int(n) for n in re.findall(r"\d+", raw)[:4]]
    while len(nums) < 4:
        nums.append(0)
    return tuple(nums), raw


def render(exe_name, description):
    ver_tuple, raw_ver = _version_tuple()
    ver_dot = ".".join(str(x) for x in ver_tuple)
    internal = Path(exe_name).stem
    return f"""# UTF-8
VSVersionInfo(
  ffi=FixedFileInfo(
    filevers={ver_tuple},
    prodvers={ver_tuple},
    mask=0x3f,
    flags=0x0,
    OS=0x40004,
    fileType=0x1,
    subtype=0x0,
    date=(0, 0)
  ),
  kids=[
    StringFileInfo([
      StringTable(
        u'041604B0',
        [
          StringStruct(u'CompanyName', u'jgzinhoooo / Rafa Stuff Rooms'),
          StringStruct(u'FileDescription', u'{description}'),
          StringStruct(u'FileVersion', u'{ver_dot}'),
          StringStruct(u'InternalName', u'{internal}'),
          StringStruct(u'LegalCopyright', u'Copyright (c) 2026 jgzinhoooo / Joás Rafael Ferreira da Silva. Island Proprietary License.'),
          StringStruct(u'OriginalFilename', u'{exe_name}'),
          StringStruct(u'ProductName', u'Rafa Stuff Rooms Island'),
          StringStruct(u'ProductVersion', u'{raw_ver}')
        ]
      )
    ]),
    VarFileInfo([VarStruct(u'Translation', [1046, 1200])])
  ]
)
"""


def write_all(out_dir=None):
    target = Path(out_dir) if out_dir else (ROOT / "build" / "version_info")
    target.mkdir(parents=True, exist_ok=True)
    specs = {
        "island.txt": ("Island.exe", "Rafa Stuff Rooms Island"),
        "installer.txt": ("Island Installer.exe", "Rafa Stuff Rooms Island - Instalador Oficial"),
        "config.txt": ("Island Config.exe", "Rafa Stuff Rooms Island - Configurações"),
    }
    written = {}
    for filename, (exe, desc) in specs.items():
        path = target / filename
        path.write_text(render(exe, desc), encoding="utf-8")
        written[filename] = str(path)
    return written


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else None
    for name, path in write_all(out).items():
        print(f"{name}: {path}")
