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
    ctype_l = ctype.lower()
    ok = final.startswith("https://") and len(data) > 0 and ("audio" in ctype_l or "mpegurl" in ctype_l or "octet" in ctype_l)
    return ok, f"{ctype or 'sin tipo'} · {len(data)} bytes · {final}"


EDITIONS = Path("app/src/main/java/com/wakeagenda/app/morning/RadioEditionsData.kt")


def edition_urls(text: str) -> list[str]:
    return list(dict.fromkeys(re.findall(r'"(https://[^"]+)"', text)))


def run(urls: list[str]) -> list[str]:
    """Comprueba en paralelo; devuelve las que fallan (y las imprime todas)."""
    from concurrent.futures import ThreadPoolExecutor

    with ThreadPoolExecutor(max_workers=16) as pool:
        results = list(pool.map(check, urls))
    failing = []
    for url, (ok, detail) in zip(urls, results):
        if not ok:
            failing.append(url)
        print(("OK   " if ok else "FALLA") + f" {url}\n      {detail}")
    return failing


def report_main(failures: list[str]) -> None:
    for url in failures:
        print(f"PRINCIPAL_FALLA {url}")


EXTRA = Path("app/src/main/java/com/wakeagenda/app/morning/RadioStationsExtra.kt")
INTERNATIONAL = Path("app/src/main/java/com/wakeagenda/app/morning/RadioInternationalData.kt")


def extra_stream_urls(text: str) -> list[str]:
    """Solo las emisiones (dentro de «streams = listOf(…)»), no la web de cada emisora."""
    urls = []
    for block in re.findall(r"streams = listOf\(([^)]*)\)", text):
        urls += re.findall(r'"(https://[^"]+)"', block)
    return list(dict.fromkeys(urls))


def main() -> int:
    urls = stream_urls(SOURCE.read_text(encoding="utf-8"))
    if EXTRA.exists():
        urls += [u for u in extra_stream_urls(EXTRA.read_text(encoding="utf-8")) if u not in urls]
    if INTERNATIONAL.exists():
        urls += [u for u in extra_stream_urls(INTERNATIONAL.read_text(encoding="utf-8")) if u not in urls]
    failures = run(urls) if urls else []
    print(f"\nEmisoras: {len(urls) - len(failures)}/{len(urls)} emisiones responden.")
    report_main(failures)
    # Ediciones locales: se informa de las que fallan (en ediciones_que_fallan.txt) para regenerar la lista sin ellas
    # con tools/build_radio_editions.py --exclude, pero no hacen fallar la comprobación.
    if EDITIONS.exists():
        local = edition_urls(EDITIONS.read_text(encoding="utf-8"))
        bad = run(local)
        Path("ediciones_que_fallan.txt").write_text("\n".join(bad) + ("\n" if bad else ""), encoding="utf-8")
        print(f"\nEdiciones locales: {len(local) - len(bad)}/{len(local)} emisiones responden.")
        for url in bad:
            print(f"EDICION_FALLA {url}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
