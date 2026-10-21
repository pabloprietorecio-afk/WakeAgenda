"""Diagnóstico: ¿se puede usar la guía de TV de TDTChannels (TV.json) desde una app? Escribe tools/diag_tv.txt."""
import gzip, io, json, time, urllib.request

URLS = ["https://www.tdtchannels.com/epg/TV.json"]
out = []

def log(*a):
    s = " ".join(str(x) for x in a)
    print(s)
    out.append(s)

for url in URLS:
    log("==", url)
    try:
        t = time.time()
        req = urllib.request.Request(url, headers={"User-Agent": "WakeAgenda/1.0 (Android)", "Accept-Encoding": "gzip"})
        with urllib.request.urlopen(req, timeout=60) as r:
            raw = r.read()
            log("status", r.status, "bytes", len(raw), "segundos", round(time.time() - t, 1))
            for h in ("Content-Type", "Content-Encoding", "Last-Modified", "Cache-Control", "Server"):
                log(" ", h, "=", r.headers.get(h))
        if raw[:2] == b"\x1f\x8b":
            raw = gzip.decompress(raw)
            log("descomprimido bytes", len(raw))
        if url.endswith(".json"):
            data = json.loads(raw.decode("utf-8"))
            log("tipo raíz", type(data).__name__, "claves" if isinstance(data, dict) else "len",
                list(data.keys())[:10] if isinstance(data, dict) else len(data))
            def walk(o, depth=0, key=""):
                if depth > 3:
                    return
                pad = "  " * depth
                if isinstance(o, dict):
                    log(pad + key, "dict", list(o.keys())[:12])
                    for k, v in list(o.items())[:2]:
                        walk(v, depth + 1, str(k))
                elif isinstance(o, list):
                    log(pad + key, "list len", len(o))
                    if o:
                        walk(o[0], depth + 1, key + "[0]")
                else:
                    log(pad + key, repr(o)[:120])
            walk(data)
            import collections, datetime
            log("CANALES:", [c["name"] for c in data])
            for c in data[:3]:
                log("--", c["name"], "eventos", len(c["events"]))
                for e in c["events"][:4]:
                    log("   ", json.dumps(e, ensure_ascii=False)[:400])
            g = collections.Counter(); cc = collections.Counter(); his = []
            for c in data:
                for e in c["events"]:
                    g[str(e.get("g"))[:30]] += 1; cc[str(e.get("c"))[:30]] += 1; his.append(e.get("hi"))
            log("valores g:", g.most_common(25))
            log("valores c:", cc.most_common(15))
            nums = [h for h in his if isinstance(h, (int, float))]
            if nums:
                log("hi min/max", min(nums), max(nums), datetime.datetime.utcfromtimestamp(min(nums)), datetime.datetime.utcfromtimestamp(max(nums)))
            log("ahora UTC", datetime.datetime.utcnow())
            log("TODOS LOS CANALES:", "|".join(c["name"] for c in data))
            now = time.time()
            end_today = now + 6 * 3600
            for c in data[:60]:
                for e in c["events"]:
                    if e.get("g") in ("FILM",) and e["hf"] > now and e["hi"] < now + 30 * 3600:
                        h = datetime.datetime.utcfromtimestamp(e["hi"]) + datetime.timedelta(hours=2)
                        log("FILM", c["name"], h.strftime("%d %H:%M"), e["t"][:60], "|", (e.get("d") or "")[:80])
        else:
            text = raw.decode("utf-8", "replace")
            log(text[:1500])
            log("canales", text.count("<channel "), "programas", text.count("<programme "))
    except Exception as e:
        log("ERROR", repr(e))
open("tools/diag_tv.txt", "w", encoding="utf-8").write("\n".join(out) + "\n")
