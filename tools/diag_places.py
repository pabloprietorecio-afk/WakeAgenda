import json, time, urllib.parse, urllib.request

UA = "WakeAgenda/1.0 (Android) diag"
LAT, LON = 40.4168, -3.7038  # Madrid


def post(url, data, timeout=40):
    t = time.time()
    try:
        req = urllib.request.Request(url, data=urllib.parse.urlencode({"data": data}).encode(), headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            body = r.read()
            return f"HTTP {r.status} {len(body)}B {time.time()-t:.1f}s", body
    except Exception as e:
        return f"ERR {e!r} {time.time()-t:.1f}s", b""


def get(url, timeout=40):
    t = time.time()
    try:
        req = urllib.request.Request(url, headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            body = r.read()
            return f"HTTP {r.status} {len(body)}B {time.time()-t:.1f}s", body
    except Exception as e:
        return f"ERR {e!r} {time.time()-t:.1f}s", b""


out = []
servers = ["https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter",
           "https://overpass.private.coffee/api/interpreter"]
queries = {
    "nwr 1500 (la actual)": f'[out:json][timeout:15];(nwr["amenity"="restaurant"]["name"](around:1500,{LAT},{LON}););out center 60;',
    "solo nodos 1500": f'[out:json][timeout:10];node["amenity"="restaurant"]["name"](around:1500,{LAT},{LON});out 40;',
    "nodos+vías centro 1500": f'[out:json][timeout:12];(node["amenity"="restaurant"]["name"](around:1500,{LAT},{LON});way["amenity"="restaurant"]["name"](around:1500,{LAT},{LON}););out center 40;',
}
for s in servers:
    for name, q in queries.items():
        res, body = post(s, q)
        n = ""
        if body:
            try:
                n = f" elementos={len(json.loads(body).get('elements', []))}"
            except Exception:
                n = " (no es JSON)"
        out.append(f"{s.split('//')[1].split('/')[0]} | {name} | {res}{n}")
# Alternativas: Nominatim y Photon
d = 0.02
nom = f"https://nominatim.openstreetmap.org/search?q=restaurante&format=jsonv2&limit=20&bounded=1&viewbox={LON-d},{LAT+d},{LON+d},{LAT-d}"
res, body = get(nom)
out.append(f"nominatim | restaurante en caja | {res}" + (f" resultados={len(json.loads(body))}" if body else ""))
pho = f"https://photon.komoot.io/api/?q=restaurante&lat={LAT}&lon={LON}&limit=20&lang=es"
res, body = get(pho)
out.append(f"photon | restaurante cerca | {res}" + (f" resultados={len(json.loads(body).get('features', []))}" if body else ""))
open("tools/diag_places.txt", "w").write("\n".join(out) + "\n")
print("\n".join(out))
