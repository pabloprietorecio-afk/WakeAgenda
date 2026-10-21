import json, time, urllib.parse, urllib.request

UA = "WakeAgenda/1.0 (Android; https://github.com/pabloprietorecio-afk/WakeAgenda)"
LAT, LON = 40.4168, -3.7038  # Madrid


def get(url, timeout=30):
    t = time.time()
    try:
        req = urllib.request.Request(url, headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return f"HTTP {r.status} {time.time()-t:.1f}s", json.loads(r.read())
    except Exception as e:
        return f"ERR {e!r} {time.time()-t:.1f}s", []


out = []
d = 0.03
box = f"{LON-d},{LAT+d},{LON+d},{LAT-d}"
terms = {
    "RESTAURANT": ["restaurante", "restaurant"],
    "CAFE": ["cafetería", "cafe", "pastelería"],
    "LEISURE": ["cine", "cinema", "bolera"],
    "CULTURE": ["museo", "museum", "galería de arte"],
    "NATURE": ["parque", "park"],
    "WELLNESS": ["spa", "masajes"],
    "GIFTS": ["floristería", "florist", "tienda de regalos", "librería"],
    "NIGHTLIFE": ["bar", "pub", "discoteca"],
    "GETAWAY": ["hotel", "hostal"],
}
for kind, qs in terms.items():
    for q in qs:
        url = ("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=10&bounded=1&addressdetails=1"
               f"&accept-language=es&viewbox={box}&q={urllib.parse.quote(q)}")
        res, data = get(url)
        out.append(f"## {kind} · q={q} · {res} · {len(data)} resultados")
        for r in data[:5]:
            out.append(f"   - {r.get('category')}/{r.get('type')} · {r.get('name')} · {r.get('display_name','')[:70]}")
        time.sleep(1.2)  # política de uso de Nominatim: 1 petición por segundo
open("tools/diag_places.txt", "w").write("\n".join(out) + "\n")
print("\n".join(out))
