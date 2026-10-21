"""Comprobación con datos reales: aplica las mismas reglas que TvSelection.pick y lista qué sugeriría hoy."""
import datetime, gzip, json, unicodedata, urllib.request
from zoneinfo import ZoneInfo

CH = {"La1.TV": "La 1", "La2.TV": "La 2", "Cuatro.TV": "Cuatro", "Telecinco.TV": "Telecinco", "FDF.TV": "FDF",
      "Energy.TV": "Energy", "Divinity.TV": "Divinity", "Bemad.TV": "Be Mad", "DMax.TV": "DMAX", "13.TV": "13 TV"}
GOOD = {"FILM": 4, "SERIES": 3, "DOCUMENTARY": 3, "CULTURE": 2, "ENTERTAINMENT": 2, "MUSIC": 1}
SKIPG = {"NEWS", "KIDS", "SPORTS"}
SKIPW = ["telediario", "noticias", "informativo", "teletienda", "shopping", "meteo", "el tiempo", "sorteo", "loteria",
         "programa de venta", "publicidad", "cierre", "carta de ajuste"]
plain = lambda t: "".join(c for c in unicodedata.normalize("NFD", t.lower()) if unicodedata.category(c) != "Mn")

req = urllib.request.Request("https://www.tdtchannels.com/epg/TV.json", headers={"User-Agent": "WakeAgenda/1.0"})
data = json.loads(urllib.request.urlopen(req, timeout=60).read().decode())
zone = ZoneInfo("Europe/Madrid")
out = []
# Se simulan varias horas del día para ver qué saldría en cada momento
today = datetime.datetime.now(zone).date()
for hh in (8, 13, 18, 21):
    now = datetime.datetime.combine(today, datetime.time(hh, 0), zone).timestamp()
    limit = datetime.datetime.combine(today + datetime.timedelta(days=1), datetime.time(3, 0), zone).timestamp()
    sc = []
    for c in data:
        if c["name"] not in CH:
            continue
        for e in c["events"]:
            s, f, t, d, g = e["hi"], e["hf"], e.get("t", ""), e.get("d") or "", e.get("g")
            if f <= now or s >= limit or now - s > 1200 or f - s < 1200 or g in SKIPG:
                continue
            if any(w in plain(t + " " + d[:80]) for w in SKIPW):
                continue
            h = datetime.datetime.fromtimestamp(s, zone).hour
            prime = h in (20, 21, 22, 23, 0)
            if g in GOOD:
                score = GOOD[g]
            elif g is None and prime:
                score = 1
            else:
                continue
            score += 3 if h in (21, 22) else 2 if h in (20, 23, 0) else 0
            sc.append((-score, s, CH[c["name"]], g, t, d[:90]))
    sc.sort()
    seen, picks = set(), []
    for x in sc:
        if plain(x[4]) in seen:
            continue
        seen.add(plain(x[4])); picks.append(x)
    out.append(f"=== Si fueran las {hh}:00 → {len(sc)} candidatas")
    for x in picks[:10]:
        out.append(f"  [{-x[0]}] {datetime.datetime.fromtimestamp(x[1], zone):%H:%M} {x[2]} ({x[3]}) {x[4]} — {x[5]}")
open("tools/diag_tv.txt", "w", encoding="utf-8").write("\n".join(out) + "\n")
print("\n".join(out))
