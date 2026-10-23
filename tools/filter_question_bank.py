#!/usr/bin/env python3
"""Depura el banco generado (questions_es.tsv) tras la revisión manual de una muestra.

Reglas (cada una nace de un fallo visto en la muestra de tools/question_report.md):
- Se descartan plantillas cuya respuesta en Wikidata es ambigua o discutible: deporte de un personaje
  (p. ej. «montañismo» para Heisenberg), descubridor (varios descubridores reales), sede de empresa,
  país de origen de un plato (valores como «Europa Oriental» o «Imperio otomano») y río de una ciudad
  (nombres de ciudad ambiguos y respuestas con formato distinto al de los distractores).
- «Provincia de X» se normaliza a «X» para que el formato no delate la respuesta.
- Las monedas se escriben todas en minúscula inicial (la correcta venía con mayúscula).
- Se descartan símbolos químicos provisionales de tres letras (p. ej. «Utn»).
- Se descartan preguntas cuya respuesta aparece en el enunciado.
- Se descartan enunciados con artículo incorrecto («la Sitio de…») o ambiguos («la caída de…»).
Uso: python3 tools/filter_question_bank.py [ruta.tsv]
"""
import re
import sys
from collections import Counter

DROP_PREFIXES = (
    "¿En qué deporte destacó",
    "¿Quién descubrió",
    "¿En qué ciudad tiene su sede",
    "¿De qué país es originario el plato",
    "¿Qué río pasa por",
    "¿En qué año tuvo lugar la caída de",
)
BAD_ARTICLE = re.compile(r"(tuvo lugar la (Sitio|Asedio|Batallas|Conflicto|Ofensiva)|comenzó la Conflicto)")


def fix(parts):
    if len(parts) < 6:
        return None
    cat, q, correct, *rest = parts
    wrong, extra = rest[:3], rest[3:]  # columnas opcionales (caducidad, tema, vigencia) pasan intactas
    if q.startswith(DROP_PREFIXES) or BAD_ARTICLE.search(q):
        return None
    opts = [correct] + wrong
    q = re.sub(r"la isla de Isla de ", "la isla de ", q)
    q = re.sub(r"la isla de Isla ", "la isla de ", q)
    if "la isla de Islas " in q:
        return None
    if q.startswith("¿En qué provincia está"):
        opts = [re.sub(r"^[Pp]rovincia de ", "", o) for o in opts]
        opts = [o[:1].upper() + o[1:] for o in opts]
    if q.startswith("¿Qué moneda se usa"):
        opts = [o[:1].lower() + o[1:] for o in opts]
    if q.startswith("¿Cuál es el símbolo químico"):
        if any(not re.fullmatch(r"[A-Z][a-z]?", o) for o in opts):
            return None
    if len(set(opts)) != len(opts):
        return None
    # La respuesta no puede aparecer en el enunciado (p. ej. «¿En qué provincia está Sevilla?» → Sevilla).
    if len(opts[0]) >= 4 and opts[0].lower() in q.lower():
        return None
    return [cat, q] + opts + extra


def main():
    path = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/questions_es.tsv"
    lines = open(path, encoding="utf-8").read().split("\n")
    header = [l for l in lines if l.startswith("#")]
    out, dropped = [], 0
    for line in lines:
        if not line.strip() or line.startswith("#"):
            continue
        fixed = fix(line.split("\t"))
        if fixed is None:
            dropped += 1
        else:
            out.append("\t".join(fixed))
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(header + out) + "\n")
    cats = Counter(l.split("\t")[0] for l in out)
    print(f"Conservadas {len(out)}, descartadas {dropped}")
    for c, n in sorted(cats.items()):
        print(f"  {c}: {n}")


if __name__ == "__main__":
    main()
