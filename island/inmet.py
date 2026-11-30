import hashlib
import json
from datetime import datetime
from pathlib import Path
from subprocess import run
from urllib.request import urlopen
from zoneinfo import ZoneInfo

url = "https://radarmeteorologico.com.br/api/v1/alertas?uf=SP"
state = Path.home()/".local/state/jgzin-island/inmet.json"
with urlopen(url, timeout=30) as response:
    records = json.load(response)["alertas"]
now = datetime.now(ZoneInfo("America/Sao_Paulo")).strftime("%Y-%m-%d %H:%M")
previous = json.loads(state.read_text()) if state.exists() else {}
active = {}
for alert in records:
    if not (alert["inicio"] <= now <= alert["fim"] and
            any(str(code) == "3509502" for code in alert["geocodes"])):
        continue
    key = str(alert["id"])
    title = f'{alert["evento"]} • {alert["severidade"]}'
    body = "\n".join([title, f'Campinas • até {alert["fim"]}', *alert["riscos"], *alert["instrucoes"]])
    signature = hashlib.sha256(body.encode()).hexdigest()
    active[key] = signature
    if previous.get(key) == signature:
        continue
    run(["notify-send", "-u", "critical", "INMET • Campinas", body], check=True)
    run(["busctl", "--user", "call", "br.jgzin.Island", "/Island", "br.jgzin.Island",
         "weatherAlert", "s", "INMET • " + body], check=True)
state.parent.mkdir(parents=True, exist_ok=True)
tmp = state.with_suffix(".tmp")
tmp.write_text(json.dumps(active))
tmp.replace(state)
print(f"{len(active)} aviso(s) vigente(s) para Campinas.")
