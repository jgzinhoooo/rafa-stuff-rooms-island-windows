import json
import math
import re
import subprocess
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path
from shapely.geometry import Polygon, shape

URL = "https://idapfile.mdr.gov.br/idap/api/rss/cap"
CITY = shape(json.loads(Path(__file__).with_name("campinas.geojson").read_text())["features"][0]["geometry"])
CACHE = Path.home()/".local/state/jgzin-island/defesa-civil.json"

def local(area):
    for node in area.findall("{*}polygon"):
        points = [tuple(map(float, pair.split(",")))[::-1] for pair in (node.text or "").split()]
        if len(points)>=3 and CITY.intersects(Polygon(points).buffer(0)):
            return True
    for node in area.findall("{*}circle"):
        center, radius = node.text.split()
        lat, lon = map(float, center.split(","))
        ring = [(lon+float(radius)*math.cos(i*math.pi/90)/(111.32*math.cos(math.radians(lat))),
                 lat+float(radius)*math.sin(i*math.pi/90)/110.57) for i in range(180)]
        if CITY.intersects(Polygon(ring)):
            return True
    if area.findall("{*}polygon") or area.findall("{*}circle"):
        return False
    return (any(g.text=="3509502" for g in area.findall("{*}geocode/{*}value")) or
            bool(re.search(r"\bCampinas\s*[/,-]\s*SP\b", area.findtext("{*}areaDesc",""),re.I)))

def main():
    with urllib.request.urlopen(URL,timeout=40) as response:
        root=ET.parse(response)
    alerts=root.findall(".//{urn:oasis:names:tc:emergency:cap:1.2}alert")
    now=datetime.now(timezone.utc)
    seen=json.loads(CACHE.read_text()) if CACHE.exists() else {}
    seen={k:v for k,v in seen.items() if datetime.fromisoformat(v)>now}
    public=[a for a in alerts if a.findtext("{*}status")=="Actual" and a.findtext("{*}scope")=="Public"]
    superseded=set()
    for a in public:
        if a.findtext("{*}msgType") in ("Cancel","Update"):
            superseded.update(r.split(",")[1] for r in a.findtext("{*}references","").split() if len(r.split(","))==3)
    for a in public:
        key=a.findtext("{*}identifier")
        if not key or key in seen or key in superseded or a.findtext("{*}msgType") not in ("Alert","Update"):
            continue
        for info in a.findall("{*}info"):
            expires=info.findtext("{*}expires")
            effective=info.findtext("{*}effective") or a.findtext("{*}sent")
            if not expires or not effective or not datetime.fromisoformat(effective)<=now<datetime.fromisoformat(expires):
                continue
            if not any(local(area) for area in info.findall("{*}area")):
                continue
            title=info.findtext("{*}event") or "Aviso"
            body=info.findtext("{*}headline") or info.findtext("{*}description") or title
            instruction=info.findtext("{*}instruction")
            if instruction and instruction!=body:
                body+="\n"+instruction
            sender=info.findtext("{*}senderName") or "Defesa Civil"
            message=sender+" • "+datetime.fromisoformat(effective).astimezone().strftime("%d/%m %H:%M")+"\n"+body
            subprocess.run(["notify-send","-u","critical","Defesa Civil • "+title,message],check=True)
            subprocess.run(["busctl","--user","call","br.jgzin.Island","/Island","br.jgzin.Island","weatherAlert","s","IDAP • "+message],check=False)
            seen[key]=expires
            break
    CACHE.parent.mkdir(parents=True,exist_ok=True)
    temp=CACHE.with_suffix(".tmp")
    temp.write_text(json.dumps(seen))
    temp.replace(CACHE)
    print(f"Consulta IDAP concluída: {len(alerts)} boletins verificados.")

if __name__=="__main__":
    main()
