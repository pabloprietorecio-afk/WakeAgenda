"""Genera RadioEditionsData.kt con las ediciones locales de las cadenas españolas (SER, COPE, Onda Cero, RNE, esRadio).

Fuente: la lista RADIO.md de TDTChannels (https://github.com/LaQuay/TDTChannels, licencia Apache 2.0), que recoge las
emisiones públicas de cada emisora local. Solo se guardan emisiones https (la app no reproduce http).

Uso:
    python tools/build_radio_editions.py RUTA/A/RADIO.md [--exclude fallan.txt]

--exclude: fichero con direcciones (una por línea) que no responden (salida de check_radio_streams.py); se quitan, y la
edición que se quede sin ninguna desaparece.
"""
import argparse
import re
import sys
from pathlib import Path

OUT = Path("app/src/main/java/com/wakeagenda/app/morning/RadioEditionsData.kt")

# Marca en la app → prefijo del nombre en la lista de TDTChannels.
BRANDS = {
    "SER": "SER ",
    "COPE": "COPE ",
    "ONDA_CERO": "Onda Cero ",
    "RNE": "Radio Nacional ",
    "ESRADIO": "esRadio ",
}
SKIP_SECTIONS = {"Nacionales", "Internacionales", "Musicales", "Deportivas", "Infantiles"}
MAX_STREAMS = 3


def kt(text: str) -> str:
    return '"' + text.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$") + '"'


def parse(md: str, excluded: set[str]) -> dict[str, list[tuple[str, str, list[str]]]]:
    out: dict[str, list[tuple[str, str, list[str]]]] = {k: [] for k in BRANDS}
    section = None
    for line in md.splitlines():
        if line.startswith("#"):
            section = line.strip("# ").strip()
            continue
        if not line.startswith("|") or "http" not in line or section in SKIP_SECTIONS:
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        name = cells[0]
        urls = [u for u in re.findall(r"\((https?://[^)\s]+)\)", cells[1]) if u.startswith("https://") and u not in excluded]
        if not urls:
            continue
        for key, prefix in BRANDS.items():
            if name.startswith(prefix) and len(name) > len(prefix):
                edition = name[len(prefix):].strip()
                out[key].append((edition, section, list(dict.fromkeys(urls))[:MAX_STREAMS]))
                break
    for key in out:
        # Sin repetidos (mismo nombre de edición), en orden de comunidad y nombre.
        seen = {}
        for e in out[key]:
            seen.setdefault(e[0], e)
        out[key] = sorted(seen.values(), key=lambda e: (e[1], e[0]))
    return out


def render(data: dict[str, list[tuple[str, str, list[str]]]]) -> str:
    lines = [
        "// Generado por tools/build_radio_editions.py a partir de TDTChannels",
        "// (https://github.com/LaQuay/TDTChannels, licencia Apache 2.0). No editar a mano: volver a generarlo.",
        "package com.wakeagenda.app.morning",
        "",
        "/** Ediciones locales de las cadenas españolas, por marca: nombre de la edición, comunidad y emisiones https. */",
        "internal object RadioEditionsData {",
        "    fun forBrand(brand: RadioBrand): List<RadioEdition> = when (brand) {",
    ]
    for key in data:
        lines.append(f"        RadioBrand.{key} -> {key.lower()}()")
    lines += ["    }", ""]
    for key, editions in data.items():
        # Una función por marca: así ningún método se acerca al límite de tamaño de la JVM.
        lines.append(f"    private fun {key.lower()}() = listOf(")
        for name, region, urls in editions:
            streams = ", ".join(kt(u) for u in urls)
            lines.append(f"        RadioEdition({kt(name)}, {kt(region)}, listOf({streams})),")
        lines += ["    )", ""]
    lines[-1] = "}"
    return "\n".join(lines) + "\n"


INTL_OUT = Path("app/src/main/java/com/wakeagenda/app/morning/RadioInternationalData.kt")
NEWS_WORDS = ("Noticias", "News", "NPR", "Francia Internacional", "Exterior", "SER ")
PUBLIC_WORDS = ("Radio Nacional", "RDP", "Nacional d'Andorra", "Radio San Marino")


def parse_international(md: str, excluded: set[str]) -> list[tuple[str, str, list[str]]]:
    """Emisoras de la sección «Internacionales»: nombre, web y emisiones https."""
    out, section = [], None
    for line in md.splitlines():
        if line.startswith("## "):
            section = line.strip("# ").strip()
            continue
        if section != "Internacionales" or not line.startswith("|") or "http" not in line:
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        urls = [u for u in re.findall(r"\((https?://[^)\s]+)\)", cells[1]) if u.startswith("https://") and u not in excluded]
        webs = re.findall(r"\((https?://[^)\s]+)\)", cells[2]) if len(cells) > 2 else []
        if urls:
            out.append((cells[0], webs[0] if webs else "", list(dict.fromkeys(urls))[:MAX_STREAMS]))
    return out


def render_international(stations: list[tuple[str, str, list[str]]]) -> str:
    lines = [
        "// Generado por tools/build_radio_editions.py a partir de TDTChannels",
        "// (https://github.com/LaQuay/TDTChannels, licencia Apache 2.0). No editar a mano: volver a generarlo.",
        "package com.wakeagenda.app.morning",
        "",
        "import com.wakeagenda.app.i18n.tr",
        "",
        "/** Emisoras internacionales (Premium): solo sus emisiones oficiales, sin buscar en el directorio. */",
        "internal object RadioInternationalData {",
        "    private val tagline: String",
        '        get() = tr("Emisora internacional", "International station", "Station internationale", "Internationaler Sender", "Emittente internazionale")',
        "",
        "    val stations: List<RadioStation>",
        "        get() = listOf(",
    ]
    for name, web, urls in stations:
        kind = "News" if any(w in name for w in NEWS_WORDS) else "Public" if any(w in name for w in PUBLIC_WORDS) else "Music"
        streams = ", ".join(kt(u) for u in urls)
        lines.append(
            f"            RadioStation({kt(name)}, tagline, {kt(web)}, {kt(name)}, RadioKind.{kind}, country = INTERNATIONAL, "
            f"streams = listOf({streams}), directory = false),"
        )
    lines += ["        )", "}", ""]
    return "\n".join(lines)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("radio_md")
    ap.add_argument("--exclude")
    args = ap.parse_args()
    excluded = set()
    if args.exclude:
        excluded = {l.strip() for l in Path(args.exclude).read_text(encoding="utf-8").splitlines() if l.strip()}
    data = parse(Path(args.radio_md).read_text(encoding="utf-8"), excluded)
    OUT.write_text(render(data), encoding="utf-8")
    md = Path(args.radio_md).read_text(encoding="utf-8")
    intl = parse_international(md, excluded)
    INTL_OUT.write_text(render_international(intl), encoding="utf-8")
    print(f"Internacionales: {len(intl)} emisoras")
    for key, editions in data.items():
        print(f"{key}: {len(editions)} ediciones")
    return 0


if __name__ == "__main__":
    sys.exit(main())
