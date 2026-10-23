#!/usr/bin/env python3
"""Genera el banco de preguntas de WakeAgenda a partir de Wikidata (CC0).

Garantías de calidad (automáticas):
  * El sujeto de cada pregunta tiene artículo en la Wikipedia en español y etiqueta en español.
  * Solo se usan hechos con UNA única respuesta en Wikidata (sin ambigüedades).
  * Los distractores salen del mismo tipo de dato (capitales con capitales, pintores con pintores...).
  * Sin enunciados repetidos, sin opciones repetidas, sin que el sujeto contenga la respuesta.
  * Las plantillas se ordenan por popularidad (enlaces entre wikis) para preguntar lo más conocido.
Uso:  python tools/build_question_bank.py --out salida.tsv --report informe.md  [--selftest]
"""
import argparse
import collections
import random
import re
import sys
import time

SPARQL_URL = "https://query.wikidata.org/sparql"
UA = "WakeAgendaQuestionBuilder/1.0 (https://github.com/pabloprietorecio-afk/WakeAgenda; question bank generator)"
QID = re.compile(r"^Q\d+$")
CURRENT_YEAR = 2025
rng = random.Random(20261021)


# --------------------------------------------------------------------------------------------
# Acceso a Wikidata
# --------------------------------------------------------------------------------------------
def sparql(query, retries=4):
    import requests
    last = None
    for attempt in range(retries):
        try:
            r = requests.get(
                SPARQL_URL,
                params={"query": query, "format": "json"},
                headers={"User-Agent": UA, "Accept": "application/sparql-results+json"},
                timeout=120,
            )
            if r.status_code == 200:
                rows = []
                for b in r.json()["results"]["bindings"]:
                    rows.append({k: v["value"] for k, v in b.items()})
                time.sleep(1.5)
                return rows
            last = f"HTTP {r.status_code}: {r.text[:200]}"
        except Exception as e:  # red, timeout...
            last = repr(e)
        time.sleep(8 * (attempt + 1))
    print(f"  !! consulta fallida: {last}", file=sys.stderr)
    return []


def qid(uri):
    return uri.rsplit("/", 1)[-1]


def clean_label(s):
    """None si la etiqueta no sirve (sin traducción al español, parece un id, demasiado larga...)."""
    if not s or QID.match(s) or len(s) > 80 or len(s) < 2:
        return None
    if s.startswith("http"):
        return None
    return s.strip()


def entity_query(type_qids, prop, min_sl, limit, extra="", subject_filter="", group_prop=None):
    values = " ".join(f"wd:{t}" for t in type_qids)
    gsel = " ?g" if group_prop else ""
    gopt = f"OPTIONAL {{ ?s wdt:{group_prop} ?g }}" if group_prop else ""
    return f"""
SELECT ?s ?sLabel ?v ?vLabel ?sl{gsel} WHERE {{
  VALUES ?t {{ {values} }}
  ?s wdt:P31 ?t ; wdt:{prop} ?v ; wikibase:sitelinks ?sl .
  FILTER(?sl >= {min_sl})
  ?art schema:about ?s ; schema:isPartOf <https://es.wikipedia.org/> .
  {extra}
  {gopt}
  SERVICE wikibase:label {{ bd:serviceParam wikibase:language "es". }}
}} LIMIT {limit}"""


# --------------------------------------------------------------------------------------------
# Construcción de preguntas
# --------------------------------------------------------------------------------------------
class Pool:
    """Distractores por grupo (p. ej. continente) con respaldo global."""

    def __init__(self):
        self.by_group = collections.defaultdict(set)
        self.all = set()

    def add(self, label, group=None):
        self.all.add(label)
        if group:
            self.by_group[group].add(label)

    def pick(self, correct, group=None, k=3):
        cands = [x for x in sorted(self.by_group.get(group, ())) if x != correct] if group else []
        if len(cands) < k:
            extra = [x for x in sorted(self.all) if x != correct and x not in cands]
            rng.shuffle(extra)
            cands = cands + extra
            head = cands[: len(cands)]
        else:
            rng.shuffle(cands)
        chosen = []
        seen = {correct.lower()}
        for c in cands:
            if c.lower() not in seen:
                chosen.append(c)
                seen.add(c.lower())
            if len(chosen) == k:
                return chosen
        return None


def valid_question(text, correct, wrong, subject=None):
    if not wrong or len(wrong) != 3:
        return False
    opts = [correct] + wrong
    if len({o.lower() for o in opts}) != 4:
        return False
    if any(not o or len(o) > 60 for o in opts):
        return False
    if len(text) > 160 or "\t" in text or "\n" in text:
        return False
    if subject and len(correct) > 3 and correct.lower() in subject.lower():
        return False  # la pregunta delata la respuesta
    return True


def singleton_rows(rows, skey="s", vkey="v"):
    """Una fila por sujeto, solo si tiene exactamente UN valor distinto; descarta etiquetas homónimas."""
    values = collections.defaultdict(set)
    first = {}
    for r in rows:
        s, v = r.get(skey), r.get(vkey)
        if not s or not v:
            continue
        values[s].add(qid(v) if v.startswith("http") else v)
        first.setdefault(s, r)
    out = []
    label_count = collections.Counter(clean_label(r.get("sLabel")) for s, r in first.items() if len(values[s]) == 1)
    for s, r in first.items():
        if len(values[s]) != 1:
            continue
        sl = clean_label(r.get("sLabel"))
        if not sl or label_count[sl] != 1:
            continue
        out.append(r)
    out.sort(key=lambda r: -int(float(r.get("sl", 0))))
    return out


def build_entity_questions(cat, rows, template, cap, group_of=None, human_answer=False, name=""):
    """Pregunta «sujeto -> entidad» con distractores del mismo tipo."""
    rows = singleton_rows(rows)
    pool = Pool()
    prepared = []
    for r in rows:
        v = clean_label(r.get("vLabel"))
        sj = clean_label(r.get("sLabel"))
        if not v or not sj:
            continue
        g = group_of(r) if group_of else None
        pool.add(v, g)
        prepared.append((sj, v, g))
    out = []
    for sj, v, g in prepared:
        wrong = pool.pick(v, g)
        text = template.format(s=sj)
        if valid_question(text, v, wrong, subject=sj):
            out.append((cat, text, v, wrong, sj))  # 5.º elemento: tema (artículo de Wikipedia) para el tutor
        if len(out) >= cap:
            break
    return out


def year_distractors(correct, lo=1, hi=CURRENT_YEAR):
    deltas = [1, 2, 3, 4, 5, 6, 8, 10, 12, 15, 20, 25]
    rng.shuffle(deltas)
    chosen = []
    for d in deltas:
        y = correct + d * rng.choice([-1, 1])
        if lo <= y <= hi and y != correct and y not in chosen:
            chosen.append(y)
        if len(chosen) == 3:
            return [str(c) for c in chosen]
    return None


def build_year_questions(cat, rows, template, cap, valuekey="year"):
    by_s = collections.defaultdict(set)
    first = {}
    for r in rows:
        s = r.get("s")
        if not s:
            continue
        y = parse_year(r.get("d", ""))
        if y is None:
            continue
        by_s[s].add(y)
        first.setdefault(s, r)
    labels = collections.Counter(clean_label(r.get("sLabel")) for s, r in first.items() if len(by_s[s]) == 1)
    cands = []
    for s, r in first.items():
        if len(by_s[s]) != 1:
            continue
        sj = clean_label(r.get("sLabel"))
        if not sj or labels[sj] != 1:
            continue
        cands.append((int(float(r.get("sl", 0))), sj, next(iter(by_s[s]))))
    cands.sort(reverse=True)
    out = []
    for _, sj, y in cands:
        wrong = year_distractors(y)
        text = template.format(s=sj)
        if wrong and valid_question(text, str(y), wrong):
            out.append((cat, text, str(y), wrong, sj))
        if len(out) >= cap:
            break
    return out


def parse_year(iso):
    m = re.match(r"^(-?\d{1,6})-\d\d-\d\dT", iso or "")
    if not m:
        return None
    y = int(m.group(1))
    return y if 1100 <= y <= CURRENT_YEAR else None


# --------------------------------------------------------------------------------------------
# Plantillas
# --------------------------------------------------------------------------------------------
def person_query(occ, prop, min_sl, limit):
    return f"""
SELECT ?s ?sLabel ?d ?sl WHERE {{
  ?s wdt:P106 wd:{occ} ; wikibase:sitelinks ?sl .
  FILTER(?sl >= {min_sl})
  ?art schema:about ?s ; schema:isPartOf <https://es.wikipedia.org/> .
  ?s p:{prop}/psv:{prop} ?node .
  ?node wikibase:timeValue ?d ; wikibase:timePrecision ?prec .
  FILTER(?prec >= 9)
  SERVICE wikibase:label {{ bd:serviceParam wikibase:language "es". }}
}} LIMIT {limit}"""


STATE = "Q3624078"  # estado soberano
NOT_DISSOLVED = "FILTER NOT EXISTS { ?s wdt:P576 ?gone }"


def templates():
    T = []

    def add(name, cat, fetch, build, cap):
        T.append((name, cat, fetch, build, cap))

    ent = build_entity_questions

    def by_continent(r):
        g = r.get("g")
        return qid(g) if g else None

    def ent_g(cat, rows, template, cap):
        return ent(cat, rows, template, cap, group_of=by_continent)

    # ---------------- GEOGRAFÍA / LENGUA ----------------
    add("capital de país", "GEOGRAPHY",
        lambda: sparql(entity_query([STATE], "P36", 0, 1500, NOT_DISSOLVED, group_prop="P30")),
        lambda rows, cap: ent_g("GEOGRAPHY", rows, "¿Cuál es la capital de {s}?", cap), 220)
    add("país de la capital", "GEOGRAPHY",
        lambda: [dict(r, sLabel=r.get("vLabel"), vLabel=r.get("sLabel"), s=r.get("v"), v=r.get("s")) for r in
                 sparql(entity_query([STATE], "P36", 0, 1500, NOT_DISSOLVED, group_prop="P30"))],
        lambda rows, cap: ent_g("GEOGRAPHY", rows, "¿De qué país es capital {s}?", cap), 160)
    add("continente del país", "GEOGRAPHY",
        lambda: sparql(entity_query([STATE], "P30", 0, 1500, NOT_DISSOLVED)),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿En qué continente está {s}?", cap), 150)
    add("moneda del país", "GEOGRAPHY",
        lambda: sparql(entity_query([STATE], "P38", 0, 1500, NOT_DISSOLVED, group_prop="P30")),
        lambda rows, cap: ent_g("GEOGRAPHY", rows, "¿Qué moneda se usa en {s}?", cap), 120)
    def build_borders(rows, cap):
        """«¿Cuál de estos países limita con X?»: correcta = vecino real; falsas = mismo continente sin frontera."""
        nb = collections.defaultdict(set)
        label, cont = {}, {}
        for r in rows:
            a, b = r.get("s"), r.get("v")
            la, lb = clean_label(r.get("sLabel")), clean_label(r.get("vLabel"))
            if not (a and b and la and lb):
                continue
            nb[a].add(b)
            nb[b].add(a)
            label[a], label[b] = la, lb
            if r.get("g"):
                cont[a] = qid(r["g"])
        out = []
        countries = sorted(label)
        for a in sorted(nb, key=lambda x: label[x]):
            if len(nb[a]) < 1 or a not in cont:
                continue
            same = [c for c in countries if cont.get(c) == cont[a] and c != a and c not in nb[a]]
            if len(same) < 3:
                continue
            correct = label[rng.choice(sorted(nb[a]))]
            wrong = [label[c] for c in rng.sample(same, 3)]
            text = f"¿Cuál de estos países tiene frontera terrestre con {label[a]}?"
            if valid_question("%s" % text, correct, wrong, subject=label[a]):
                out.append(("GEOPOLITICS", text, correct, wrong))
            if len(out) >= cap:
                break
        return out

    add("fronteras", "GEOPOLITICS",
        lambda: sparql(entity_query([STATE], "P47", 0, 3000, "?v wdt:P31 wd:" + STATE + " .", group_prop="P30")),
        build_borders, 120)
    add("idioma oficial", "LANGUAGE",
        lambda: sparql(entity_query([STATE], "P37", 0, 1500, NOT_DISSOLVED)),
        lambda rows, cap: ent("LANGUAGE", rows, "¿Qué idioma es oficial en {s}?", cap), 100)
    add("país de la ciudad", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q515", "Q1549591"], "P17", 25, 3000,
                                    "?s wdt:P1082 ?pop . FILTER(?pop > 500000)")),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿En qué país está {s}?", cap), 450)
    add("país de la montaña", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q8502"], "P17", 20, 2000)),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿En qué país está la montaña {s}?", cap), 150)
    add("país de la isla", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q23442"], "P17", 25, 2000)),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿A qué país pertenece la isla de {s}?", cap), 120)
    add("río de la ciudad", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q515"], "P206", 25, 2500, "?v wdt:P31 wd:Q4022 .")),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿Qué río pasa por {s}?", cap), 120)
    add("capital de provincia española", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q162620"], "P36", 0, 200)),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿Cuál es la capital de la provincia de {s}?", cap), 60)
    add("comunidad de la provincia", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q162620"], "P131", 0, 200, "?v wdt:P31 wd:Q10742 .")),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿En qué comunidad autónoma está la provincia de {s}?", cap), 60)
    add("provincia del municipio", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q2074737"], "P131", 15, 2500,
                                    "?v wdt:P31 wd:Q162620 . ?s wdt:P1082 ?pop . FILTER(?pop > 40000)")),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿En qué provincia está {s}?", cap), 120)
    add("capital de comunidad", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q10742"], "P36", 0, 100)),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿Cuál es la capital de {s}?", cap), 25)
    add("capital de estado de EE. UU.", "GEOGRAPHY",
        lambda: sparql(entity_query(["Q35657"], "P36", 0, 100)),
        lambda rows, cap: ent("GEOGRAPHY", rows, "¿Cuál es la capital del estado de {s}?", cap), 50)

    # ---------------- ARTE ----------------
    human = "?v wdt:P31 wd:Q5 ."
    add("autor del cuadro", "ARTS",
        lambda: sparql(entity_query(["Q3305213"], "P170", 12, 3000, human)),
        lambda rows, cap: ent("ARTS", rows, "¿Quién pintó «{s}»?", cap), 450)
    add("autor de la obra literaria", "ARTS",
        lambda: sparql(entity_query(["Q8261", "Q25379", "Q7725634"], "P50", 15, 4000, human)),
        lambda rows, cap: ent("ARTS", rows, "¿Quién escribió «{s}»?", cap), 650)
    add("director de la película", "ARTS",
        lambda: sparql(entity_query(["Q11424"], "P57", 45, 4000, human)),
        lambda rows, cap: ent("ARTS", rows, "¿Quién dirigió la película «{s}»?", cap), 600)
    add("intérprete del álbum", "ARTS",
        lambda: sparql(entity_query(["Q482994"], "P175", 18, 3000)),
        lambda rows, cap: ent("ARTS", rows, "¿Quién grabó el álbum «{s}»?", cap), 300)

    # ---------------- CIENCIA ----------------
    def elements_rows():
        return sparql("""
SELECT ?s ?sLabel ?sym ?num ?sl WHERE {
  ?s wdt:P31 wd:Q11344 ; wdt:P246 ?sym ; wdt:P1086 ?num ; wikibase:sitelinks ?sl .
  ?art schema:about ?s ; schema:isPartOf <https://es.wikipedia.org/> .
  SERVICE wikibase:label { bd:serviceParam wikibase:language "es". }
}""")

    def build_symbol(rows, cap):
        syms = sorted({r["sym"] for r in rows})
        out = []
        for r in rows:
            s = clean_label(r.get("sLabel"))
            if not s:
                continue
            wrong = [x for x in rng.sample(syms, min(8, len(syms))) if x != r["sym"]][:3]
            text = f"¿Cuál es el símbolo químico de «{s}»?"
            if valid_question(text, r["sym"], wrong):
                out.append(("SCIENCE", text, r["sym"], wrong))
        return out[:cap]

    def build_element_by_symbol(rows, cap):
        names = sorted({clean_label(r.get("sLabel")) for r in rows if clean_label(r.get("sLabel"))})
        out = []
        for r in rows:
            s = clean_label(r.get("sLabel"))
            if not s:
                continue
            wrong = [x for x in rng.sample(names, min(8, len(names))) if x != s][:3]
            text = f"¿Qué elemento químico tiene el símbolo {r['sym']}?"
            if valid_question(text, s, wrong):
                out.append(("SCIENCE", text, s, wrong))
        return out[:cap]

    def build_atomic_number(rows, cap):
        out = []
        for r in rows:
            s = clean_label(r.get("sLabel"))
            try:
                n = int(float(r["num"]))
            except ValueError:
                continue
            if not s:
                continue
            wrong = year_distractors(n, lo=1, hi=118) if n > 10 else None
            if wrong is None:
                pool = [x for x in range(1, 30) if x != n]
                wrong = [str(x) for x in rng.sample(pool, 3)]
            text = f"¿Cuál es el número atómico de «{s}»?"
            if valid_question(text, str(n), wrong):
                out.append(("SCIENCE", text, str(n), wrong))
        return out[:cap]

    cache = {}

    def elements():
        if "e" not in cache:
            cache["e"] = elements_rows()
        return cache["e"]

    add("símbolo del elemento", "SCIENCE", elements, build_symbol, 118)
    add("elemento por símbolo", "SCIENCE", elements, build_element_by_symbol, 118)
    add("número atómico", "SCIENCE", elements, build_atomic_number, 118)
    add("descubridor", "SCIENCE",
        lambda: sparql(entity_query(["Q2504", "Q44559", "Q6999", "Q11344", "Q634", "Q2537", "Q3071477", "Q17445"], "P61", 15, 1500, human)),
        lambda rows, cap: ent("SCIENCE", rows, "¿Quién descubrió «{s}»?", cap), 150)
    add("planeta de la luna", "SCIENCE",
        lambda: sparql(entity_query(["Q2537"], "P397", 8, 400, "?v wdt:P31 wd:Q634 .")),
        lambda rows, cap: ent("SCIENCE", rows, "¿Alrededor de qué planeta orbita la luna {s}?", cap), 40)

    def people(cat, occs, prop, template, min_sl, limit, cap):
        def fetch():
            rows = []
            for occ in occs:
                rows += sparql(person_query(occ, prop, min_sl, limit))
            return rows
        add(f"{template[:28]} ({cat})", cat, fetch, lambda rows, c: build_year_questions(cat, rows, template, c), cap)

    sci = ["Q169470", "Q593644", "Q170790", "Q864503", "Q11063", "Q205375", "Q2374149"]
    people("SCIENCE", sci, "P569", "¿En qué año nació {s}?", 70, 400, 380)
    hist = ["Q116", "Q82955", "Q189290", "Q11900058", "Q372436", "Q484876"]
    people("HISTORY", hist, "P569", "¿En qué año nació {s}?", 90, 500, 380)
    people("HISTORY", hist, "P570", "¿En qué año murió {s}?", 90, 500, 380)
    art = ["Q1028181", "Q36834", "Q36180", "Q2526255", "Q42973", "Q1281618"]
    people("ARTS", art, "P569", "¿En qué año nació {s}?", 80, 500, 350)

    # ---------------- HISTORIA ----------------
    def event_year(typ, prop, min_sl, limit, template, cap):
        def fetch():
            return sparql(f"""
SELECT ?s ?sLabel ?d ?sl WHERE {{
  ?s wdt:P31 wd:{typ} ; wikibase:sitelinks ?sl .
  FILTER(?sl >= {min_sl})
  ?art schema:about ?s ; schema:isPartOf <https://es.wikipedia.org/> .
  ?s p:{prop}/psv:{prop} ?node .
  ?node wikibase:timeValue ?d ; wikibase:timePrecision ?prec .
  FILTER(?prec >= 9)
  SERVICE wikibase:label {{ bd:serviceParam wikibase:language "es". }}
}} LIMIT {limit}""")
        return fetch, (lambda rows, c: build_year_questions("HISTORY", rows, template, c)), cap

    f, b, c = event_year("Q178561", "P585", 20, 1500, "¿En qué año tuvo lugar la {s}?", 200)
    add("año de la batalla", "HISTORY", f, b, c)
    f, b, c = event_year("Q198", "P580", 25, 1000, "¿En qué año comenzó la {s}?", 100)
    add("año de inicio de la guerra", "HISTORY", f, b, c)

    # ---------------- DEPORTE ----------------
    add("ganador del Mundial de fútbol", "SPORTS",
        lambda: sparql(entity_query(["Q19317"], "P1346", 0, 100)),
        lambda rows, cap: ent("SPORTS", rows, "¿Qué selección ganó la {s}?", cap), 25)
    add("sede de los Juegos Olímpicos de verano", "SPORTS",
        lambda: sparql(entity_query(["Q159821"], "P276", 0, 100, "?v wdt:P31 wd:Q515 .")),
        lambda rows, cap: ent("SPORTS", rows, "¿Qué ciudad fue sede de los {s}?", cap), 30)
    add("país del club de fútbol", "SPORTS",
        lambda: sparql(entity_query(["Q476028"], "P17", 40, 2000)),
        lambda rows, cap: ent("SPORTS", rows, "¿En qué país juega el club {s}?", cap), 250)
    add("deporte del atleta", "SPORTS",
        lambda: sparql(entity_query(["Q5"], "P641", 90, 3000)),
        lambda rows, cap: ent("SPORTS", rows, "¿En qué deporte destacó {s}?", cap), 300)

    # ---------------- GENERAL / CURIOSIDADES ----------------
    add("sede de la empresa", "GENERAL",
        lambda: sparql(entity_query(["Q4830453", "Q891723"], "P159", 40, 3000, "?v wdt:P31 wd:Q515 .")),
        lambda rows, cap: ent("GENERAL", rows, "¿En qué ciudad tiene su sede {s}?", cap), 250)
    add("origen del plato", "TRIVIA",
        lambda: sparql(entity_query(["Q746549"], "P495", 12, 2000)),
        lambda rows, cap: ent("TRIVIA", rows, "¿De qué país es originario el plato «{s}»?", cap), 200)
    add("desarrollador del videojuego", "TRIVIA",
        lambda: sparql(entity_query(["Q7889"], "P178", 20, 3000)),
        lambda rows, cap: ent("TRIVIA", rows, "¿Qué empresa desarrolló el videojuego «{s}»?", cap), 250)
    return T


# --------------------------------------------------------------------------------------------
def selftest():
    """Prueba la lógica sin red con datos inventados."""
    rows = []
    countries = [("A", "Alfa", "Capa"), ("B", "Beta", "Capb"), ("C", "Gamma", "Capc"), ("D", "Delta", "Capd"),
                 ("E", "Epsilon", "Cape"), ("F", "Zeta", "Capf")]
    for q, name, cap in countries:
        rows.append({"s": f"http://x/Q1{q and ord(q)}", "sLabel": name, "v": f"http://x/Q2{ord(q)}", "vLabel": cap, "sl": "100"})
    # sujeto con dos valores: debe descartarse
    rows.append({"s": "http://x/Q1999", "sLabel": "Doble", "v": "http://x/Q5001", "vLabel": "Uno", "sl": "90"})
    rows.append({"s": "http://x/Q1999", "sLabel": "Doble", "v": "http://x/Q5002", "vLabel": "Dos", "sl": "90"})
    # etiqueta sin traducir: debe descartarse
    rows.append({"s": "http://x/Q1888", "sLabel": "Q1888", "v": "http://x/Q5003", "vLabel": "Tres", "sl": "90"})
    qs = build_entity_questions("GEOGRAPHY", rows, "¿Cuál es la capital de {s}?", 50)
    assert len(qs) == 6, qs
    for cat, text, correct, wrong, *_ in qs:
        assert len({correct, *wrong}) == 4 and correct not in wrong
    assert not any("Doble" in q[1] or "Q1888" in q[1] for q in qs)
    yrows = [{"s": f"http://x/P{i}", "sLabel": f"Persona {i}", "d": f"{1800 + i}-05-01T00:00:00Z", "sl": str(100 - i)} for i in range(10)]
    yq = build_year_questions("HISTORY", yrows, "¿En qué año nació {s}?", 5)
    assert len(yq) == 5
    for _, t, c, w, *_ in yq:
        assert len({c, *w}) == 4
    # distractores del mismo continente
    grows = []
    for i, n in enumerate(["P1", "P2", "P3", "P4", "P5", "P6"]):
        grows.append({"s": f"http://x/Q{100+i}", "sLabel": f"Pais{n}", "v": f"http://x/Q{200+i}", "vLabel": f"Cap{n}",
                      "sl": "50", "g": "http://x/Q15" if i < 4 else "http://x/Q46"})
    gq = build_entity_questions("GEOGRAPHY", grows, "¿Capital de {s}?", 50, group_of=lambda r: r["g"].rsplit("/", 1)[-1])
    for _, t, c, w, *_ in gq:
        if "PaisP1" in t:
            assert set(w) <= {"CapP2", "CapP3", "CapP4"}, w
    assert parse_year("-0044-03-15T00:00:00Z") is None
    assert parse_year("1769-08-15T00:00:00Z") == 1769
    print("selftest OK")


def write_outputs(all_q, report, out_path, report_path):
    seen = set()
    lines = ["# Fuente: Wikidata (CC0). Generado por tools/build_question_bank.py. Formato: categoria<TAB>pregunta<TAB>correcta<TAB>fallo1<TAB>fallo2<TAB>fallo3<TAB>(caducidad vacía)<TAB>tema<TAB>(vigencia vacía)"]
    final = []
    for cat, text, correct, wrong, *rest in all_q:
        topic = rest[0] if rest else ""
        if text in seen:
            continue
        seen.add(text)
        opts = [correct] + wrong
        if any("\t" in o or "\n" in o for o in opts):
            continue
        if "\t" in topic or "\n" in topic:
            topic = ""
        # Las columnas 7 (caducidad) y 9 (vigencia) quedan vacías: son datos estables; la 8 es el tema del tutor.
        lines.append("\t".join([cat, text, correct] + wrong + ["", topic, ""]))
        final.append((cat, text, correct, wrong))
    import os
    for target in (out_path, report_path):
        os.makedirs(os.path.dirname(target) or ".", exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    by_cat = collections.Counter(c for c, *_ in final)
    with open(report_path, "w", encoding="utf-8") as f:
        f.write(f"# Informe del banco de preguntas\n\nTotal: **{len(final)}**\n\n")
        f.write("| Categoría | Preguntas |\n|---|---|\n")
        for c, n in sorted(by_cat.items()):
            f.write(f"| {c} | {n} |\n")
        f.write("\n## Por plantilla\n\n| Plantilla | Candidatas | Usadas |\n|---|---|---|\n")
        for name, cand, used in report:
            f.write(f"| {name} | {cand} | {used} |\n")
        f.write("\n## Muestra aleatoria para revisión (correcta marcada con ✔)\n\n")
        sample = rng.sample(final, min(150, len(final)))
        for cat, text, correct, wrong in sample:
            opts = sorted([correct] + wrong)
            f.write(f"- **{cat}** {text} → " + " · ".join(("✔ " if o == correct else "") + o for o in opts) + "\n")
    print(f"Total {len(final)} preguntas; informe en {report_path}")
    return len(final)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="app/src/main/assets/questions_es.tsv")
    ap.add_argument("--report", default="tools/question_report.md")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args()
    if args.selftest:
        selftest()
        return
    all_q, report = [], []
    for name, cat, fetch, build, cap in templates():
        print(f"== {name}")
        try:
            rows = fetch()
            questions = build(rows, cap)
        except Exception as e:
            print(f"  !! plantilla fallida: {e!r}", file=sys.stderr)
            rows, questions = [], []
        print(f"   filas={len(rows)} preguntas={len(questions)}")
        report.append((name, len(rows), len(questions)))
        all_q += questions
    total = write_outputs(all_q, report, args.out, args.report)
    if total < 500:
        sys.exit("Muy pocas preguntas: algo ha fallado")


if __name__ == "__main__":
    main()
