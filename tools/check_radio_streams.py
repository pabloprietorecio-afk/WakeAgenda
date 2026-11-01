"""Comprueba que las emisiones oficiales de radio fijadas en RadioStations.kt responden con audio por https.

Uso: python tools/check_radio_streams.py
Sale con código 1 si alguna no responde, redirige a http (la app no lo admitiría) o no devuelve audio.
"""
import re
import sys
import urllib.request
from pathlib import Path

SOURCE = Path("app/src/main/java/com/wakeagenda/app/morning/RadioStations.kt")
STW = "https://playerservices.streamtheworld.com/api/livestream-redirect/"


def stream_urls(text: str) -> list[str]:
    urls = []
    for aac, mp3 in re.findall(r'streamTheWorld\("([A-Z0-9_]+)",\s*"([A-Z0-9_]+)"\)', text):
        urls += [f"{STW}{aac}.aac", f"{STW}{mp3}.mp3"]
    # Direcciones escritas tal cual (no la plantilla con «$» de streamTheWorld).
    urls += [u for u in re.findall(r'"(https://[^"]+\.(?:mp3|aac|m3u8)[^"]*)"', text) if "$" not in u]
    return list(dict.fromkeys(urls))


def check(url: str) -> tuple[bool, str]:
    req = urllib.request.Request(url, headers={"User-Agent": "WakeAgenda-check/1.0", "Icy-MetaData": "0"})
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            final = r.geturl()
            ctype = r.headers.get("Content-Type", "")
            data = r.read(4096)
    except Exception as e:  # noqa: BLE001
        return False, f"error: {e}"
    ok = final.startswith("https://") and len(data) > 0 and ("audio" in ctype or "mpegurl" in ctype or "octet" in ctype)
    return ok, f"{ctype or 'sin tipo'} · {len(data)} bytes · {final}"


def main() -> int:
    urls = stream_urls(SOURCE.read_text(encoding="utf-8"))
    if not urls:
        print("No hay emisiones fijadas.")
        return 0
    failures = 0
    for url in urls:
        ok, detail = check(url)
        failures += 0 if ok else 1
        print(("OK   " if ok else "FALLA") + f" {url}\n      {detail}")
    print(f"\n{len(urls) - failures}/{len(urls)} emisiones responden.")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
