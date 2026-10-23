#!/usr/bin/env python3
"""Comprueba en Wikipedia (es, o en para los *_en.tsv) que los temas del tutor (columna 8 de los bancos TSV) existen y no son desambiguaciones.

Uso: python tools/check_topics.py [archivos.tsv ...]   (por defecto, todos los de app/src/main/assets)
Sale con código 1 si hay temas inexistentes o ambiguos, para que se corrijan antes de publicar.
Necesita red: se ejecuta en GitHub Actions (.github/workflows/check-topics.yml).
"""
import glob
import json
import sys
import urllib.parse
import urllib.request


def topics_of(path):
    out = []
    for line in open(path, encoding="utf-8").read().split("\n"):
        if not line.strip() or line.startswith("#"):
            continue
        p = line.split("\t")
        if len(p) >= 8 and p[7].strip():
            out.append(p[7].strip())
    return out


def host_of(path):
    return "en.wikipedia.org" if path.endswith("_en.tsv") else "es.wikipedia.org"


def query(host, titles):
    url = ("https://" + host + "/w/api.php?action=query&redirects=1&prop=pageprops&ppprop=disambiguation"
           "&format=json&formatversion=2&titles=" + urllib.parse.quote("|".join(titles)))
    req = urllib.request.Request(url, headers={"User-Agent": "WakeAgenda-topic-check/1.0 (https://github.com/pabloprietorecio-afk/wakeagenda)"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)["query"]


def suggest(host, title):
    """Los 3 primeros resultados del buscador de Wikipedia para un título que no vale."""
    url = ("https://" + host + "/w/api.php?action=query&list=search&srlimit=3&format=json&formatversion=2&srsearch="
           + urllib.parse.quote(title))
    req = urllib.request.Request(url, headers={"User-Agent": "WakeAgenda-topic-check/1.0 (https://github.com/pabloprietorecio-afk/wakeagenda)"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return [x["title"] for x in json.load(r)["query"]["search"]]
    except Exception:
        return []


def main():
    files = sys.argv[1:] or sorted(glob.glob("app/src/main/assets/*.tsv"))
    by_host = {}
    for f in files:
        by_host.setdefault(host_of(f), set()).update(topics_of(f))
    bad = []
    total = 0
    for host, topics in sorted(by_host.items()):
        titles = sorted(topics)
        total += len(titles)
        print(f"{host}: {len(titles)} temas distintos")
        for i in range(0, len(titles), 50):
            batch = titles[i:i + 50]
            q = query(host, batch)
            norm = {n["from"]: n["to"] for n in q.get("normalized", [])}
            redir = {r["from"]: r["to"] for r in q.get("redirects", [])}
            pages = {p["title"]: p for p in q["pages"]}
            for t in batch:
                final = redir.get(norm.get(t, t), norm.get(t, t))
                page = pages.get(final)
                if page is None or page.get("missing"):
                    bad.append((host, "NO EXISTE", t))
                elif page.get("pageprops", {}).get("disambiguation") is not None:
                    bad.append((host, "AMBIGUO", t))
    bad = [(h, k, t, suggest(h, t)) for h, k, t in bad]
    for h, kind, t, sug in bad:
        print(f"{h} {kind}: {t}  ->  {sug}")
    print(f"Correctos: {total - len(bad)} / {total}")
    # Anotaciones de GitHub: una sola con todos los fallos (se muestran sin descargar el registro del job).
    if bad:
        print("::error title=Temas del tutor con problemas::" + " %0A".join(f"{h[:2]} {k}: {t} -> {' / '.join(sug)}" for h, k, t, sug in bad))
    else:
        print(f"::notice title=Temas del tutor::{total} temas correctos")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    try:
        main()
    except SystemExit:
        raise
    except Exception as e:  # sin red o respuesta inesperada
        print(f"::error title=check_topics falló::{e!r}")
        sys.exit(2)
