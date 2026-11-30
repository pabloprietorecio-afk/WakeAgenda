// Lote diario de WakeAgenda (docs/IA_DIARIA.md): una vez al día y por idioma, el Worker lee las portadas (RSS) y Claude
// escribe con ellas las noticias resumidas y etiquetadas por tema, y preguntas de actualidad para la alarma. Lo descargan
// todos los usuarios de ese idioma: el coste no crece con el número de usuarios.
//
// Reglas para no inventar nada:
//  - Claude solo ve los titulares y entradillas del día; cada noticia y cada pregunta debe citar el número de la
//    noticia de la que sale (source). El enlace y el medio los pone este código a partir del RSS, nunca el modelo.
//  - Una segunda pasada (otra llamada barata) revisa cada pregunta contra su noticia y descarta las dudosas o sesgadas.

export const DAILY_MODEL = "claude-haiku-5-5";
export const LANGUAGES = ["es", "en", "fr", "de", "it", "ja"];
export const TOPICS = ["politics", "world", "economy", "society", "science_tech", "health", "environment", "culture", "sports"];

// Las mismas portadas que usa la app (morning/NewsService.kt).
export const FEEDS = {
  es: [
    ["El Mundo", "https://e00-elmundo.uecdn.es/elmundo/rss/portada.xml"],
    ["El País", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada"],
    ["20minutos", "https://www.20minutos.es/rss/"],
    ["RTVE", "https://www.rtve.es/api/noticias.rss"],
  ],
  en: [
    ["BBC News", "https://feeds.bbci.co.uk/news/rss.xml"],
    ["NPR", "https://feeds.npr.org/1001/rss.xml"],
    ["The Guardian", "https://www.theguardian.com/world/rss"],
  ],
  fr: [["franceinfo", "https://www.franceinfo.fr/titres.rss"]],
  de: [["Tagesschau", "https://www.tagesschau.de/index~rss2.xml"]],
  it: [["ANSA", "https://www.ansa.it/sito/ansait_rss.xml"]],
  ja: [
    ["NHK", "https://www.nhk.or.jp/rss/news/cat0.xml"],
    ["Yahoo!ニュース", "https://news.yahoo.co.jp/rss/topics/top-picks.xml"],
  ],
};

const LANGUAGE_NAMES = { es: "español", en: "English", fr: "français", de: "Deutsch", it: "italiano", ja: "日本語" };
const PER_FEED = 12;
const MAX_ITEMS = 30;
export const MAX_NEWS = 12;
export const MAX_QUESTIONS = 12;
/** Días que una pregunta de actualidad sigue saliendo en la alarma. */
const QUESTION_DAYS = 21;

// ---------- RSS ----------

const ENTITIES = { amp: "&", lt: "<", gt: ">", quot: "\"", apos: "'", nbsp: " " };

function decode(s) {
  return s
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/<[^>]+>/g, " ")
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
    .replace(/&([a-z]+);/gi, (m, n) => ENTITIES[n.toLowerCase()] ?? m)
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function tag(block, name) {
  const m = block.match(new RegExp(`<${name}(?:\\s[^>]*)?>([\\s\\S]*?)</${name}>`, "i"));
  return m ? decode(m[1]) : "";
}

/** Titular, entradilla y enlace de cada `<item>` (o `<entry>` de Atom). Sin enlace http(s) válido no se usa. */
export function parseFeed(xml, max = PER_FEED) {
  const out = [];
  const blocks = String(xml).match(/<(item|entry)[\s>][\s\S]*?<\/\1>/gi) ?? [];
  for (const block of blocks) {
    const title = tag(block, "title").slice(0, 200);
    let link = tag(block, "link");
    if (!link) link = (block.match(/<link[^>]*href="([^"]+)"/i) ?? [])[1] ?? "";
    const description = (tag(block, "description") || tag(block, "summary")).slice(0, 300);
    if (title && /^https?:\/\//.test(link)) out.push({ title, description, url: link.trim() });
    if (out.length >= max) break;
  }
  return out;
}

export async function collectItems(language, fetchImpl = fetch) {
  const items = [];
  const seen = new Set();
  for (const [source, url] of FEEDS[language] ?? []) {
    try {
      const r = await fetchImpl(url, { headers: { "user-agent": "WakeAgenda/1.0 (+https://pabloprietorecio-afk.github.io)" } });
      if (!r.ok) continue;
      for (const it of parseFeed(await r.text())) {
        const key = it.title.toLowerCase();
        if (seen.has(key)) continue;
        seen.add(key);
        items.push({ ...it, source });
      }
    } catch {
      // Una portada caída no rompe el lote: se sigue con las demás.
    }
    if (items.length >= MAX_ITEMS) break;
  }
  return items.slice(0, MAX_ITEMS);
}

// ---------- Claude ----------

const WRITE_TOOL = {
  name: "publish_daily",
  description: "Publica las noticias resumidas y las preguntas de actualidad del día.",
  input_schema: {
    type: "object",
    properties: {
      news: {
        type: "array",
        maxItems: MAX_NEWS,
        items: {
          type: "object",
          properties: {
            source: { type: "integer", description: "Número de la noticia de la lista de la que sale." },
            title: { type: "string", description: "Titular breve y neutro, máximo 90 caracteres." },
            summary: { type: "string", description: "Resumen de 1 o 2 frases, máximo 220 caracteres, solo con hechos de la noticia." },
            topic: { type: "string", enum: TOPICS },
          },
          required: ["source", "title", "summary", "topic"],
        },
      },
      questions: {
        type: "array",
        maxItems: MAX_QUESTIONS,
        items: {
          type: "object",
          properties: {
            source: { type: "integer" },
            question: { type: "string", description: "Pregunta tipo test, máximo 140 caracteres." },
            correct: { type: "string", description: "Respuesta correcta, máximo 50 caracteres." },
            wrong: { type: "array", items: { type: "string" }, minItems: 3, maxItems: 3, description: "Tres respuestas falsas pero plausibles, máximo 50 caracteres cada una." },
            topic: { type: "string", enum: TOPICS },
            wikipedia: { type: "string", description: "Título exacto del artículo de Wikipedia, en el idioma pedido, sobre la persona, lugar u organización de la pregunta; vacío si no estás seguro." },
          },
          required: ["source", "question", "correct", "wrong", "topic"],
        },
      },
    },
    required: ["news", "questions"],
  },
};

const REVIEW_TOOL = {
  name: "review",
  description: "Devuelve los números de las preguntas que se pueden publicar.",
  input_schema: {
    type: "object",
    properties: { keep: { type: "array", items: { type: "integer" } } },
    required: ["keep"],
  },
};

function numbered(items) {
  return items.map((it, i) => `[${i}] (${it.source}) ${it.title}${it.description ? ` — ${it.description}` : ""}`).join("\n");
}

export function writeBody(language, date, items) {
  const name = LANGUAGE_NAMES[language];
  return {
    model: DAILY_MODEL,
    max_tokens: 10000,
    system:
      `Eres el editor de noticias de WakeAgenda, una app de despertador. Hoy es ${date}. Escribe TODO en ${name}.\n\n` +
      `Solo puedes usar la información de la lista de noticias que te da el usuario: no añadas datos de memoria, ni cifras, ni fechas que no estén en ella.\n\n` +
      `1) news: elige las noticias más importantes del día (hasta ${MAX_NEWS}, variadas de temas, sin repetir el mismo hecho). ` +
      `Para cada una: el número de la noticia (source), un titular breve y neutro, un resumen de 1 o 2 frases y su tema.\n` +
      `2) questions: hasta ${MAX_QUESTIONS} preguntas tipo test de actualidad para despertarse, sacadas de esas noticias. ` +
      `La respuesta correcta debe estar escrita en la noticia citada; las tres falsas, plausibles y del mismo tipo (tres nombres, tres cifras, tres países…). ` +
      `Nada de sucesos trágicos con víctimas, ni preguntas sobre opiniones. En política, lenguaje neutro: pregunta por hechos (quién, qué, dónde, cuándo), nunca valoraciones.\n\n` +
      `Usa la herramienta publish_daily.`,
    tools: [WRITE_TOOL],
    tool_choice: { type: "tool", name: "publish_daily" },
    messages: [{ role: "user", content: `Noticias de hoy:\n${numbered(items)}` }],
  };
}

export function reviewBody(language, items, questions) {
  const list = questions
    .map((q, i) => `#${i}: ${q.question} → correcta: «${q.correct}»; falsas: ${q.wrong.map((w) => `«${w}»`).join(", ")}\n   Noticia: ${items[q.source].title} — ${items[q.source].description}`)
    .join("\n");
  return {
    model: DAILY_MODEL,
    max_tokens: 500,
    system:
      `Revisas preguntas tipo test (en ${LANGUAGE_NAMES[language]}) antes de publicarlas. Quédate SOLO con las que cumplan todo: ` +
      `la respuesta correcta está respaldada por la noticia; ninguna respuesta falsa podría ser también correcta; ` +
      `la pregunta se entiende sin leer la noticia; es neutral (sin opinión ni sesgo político) y no trata de una tragedia con víctimas. ` +
      `Ante la duda, descártala. Usa la herramienta review.`,
    tools: [REVIEW_TOOL],
    tool_choice: { type: "tool", name: "review" },
    messages: [{ role: "user", content: list }],
  };
}

async function callClaude(env, body, fetchImpl) {
  const r = await fetchImpl("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: { "content-type": "application/json", "anthropic-version": "2023-06-01", "x-api-key": env.ANTHROPIC_API_KEY },
    body: JSON.stringify(body),
  });
  if (!r.ok) throw new Error(`api ${r.status}`);
  const data = await r.json();
  const use = (data.content ?? []).find((b) => b.type === "tool_use");
  if (!use) throw new Error(`sin respuesta de herramienta (${data.stop_reason})`);
  return { ...(use.input ?? {}), _stop: data.stop_reason };
}

// ---------- Limpieza ----------

const clean = (s, max) => String(s ?? "").replace(/[\t\r\n]+/g, " ").replace(/\s+/g, " ").trim().slice(0, max);

export function cleanNews(raw, items) {
  const out = [];
  const used = new Set();
  for (const n of Array.isArray(raw) ? raw : []) {
    const i = Number(n?.source);
    if (!Number.isInteger(i) || !items[i] || used.has(i)) continue;
    const title = clean(n.title, 120);
    const summary = clean(n.summary, 280);
    if (!title || !summary) continue;
    used.add(i);
    out.push({ title, summary, topic: TOPICS.includes(n.topic) ? n.topic : "society", source: items[i].source, url: items[i].url });
    if (out.length >= MAX_NEWS) break;
  }
  return out;
}

export function cleanQuestions(raw, items) {
  const out = [];
  const seen = new Set();
  for (const q of Array.isArray(raw) ? raw : []) {
    const i = Number(q?.source);
    if (!Number.isInteger(i) || !items[i]) continue;
    const question = clean(q.question, 180);
    const correct = clean(q.correct, 60);
    const wrong = (Array.isArray(q.wrong) ? q.wrong : []).map((w) => clean(w, 60)).filter(Boolean);
    if (!question || !correct || wrong.length !== 3) continue;
    const options = [correct, ...wrong].map((o) => o.toLowerCase());
    if (new Set(options).size !== 4 || seen.has(question.toLowerCase())) continue;
    seen.add(question.toLowerCase());
    out.push({ source: i, question, correct, wrong, topic: TOPICS.includes(q.topic) ? q.topic : "society", wikipedia: clean(q.wikipedia, 100) });
    if (out.length >= MAX_QUESTIONS) break;
  }
  return out;
}

/** Línea del banco de preguntas de la app (alarm/BankLoader.kt): categoría, enunciado, correcta, 3 falsas, válida hasta, tema, vigente a. */
export function toTsv(q, date) {
  const until = new Date(`${date}T12:00:00Z`);
  until.setUTCDate(until.getUTCDate() + QUESTION_DAYS);
  return ["CURRENT", q.question, q.correct, ...q.wrong, until.toISOString().slice(0, 10), q.wikipedia, date.slice(0, 7)].join("\t");
}

// ---------- Lote ----------

export async function buildDaily(env, language, date, fetchImpl = fetch) {
  const items = await collectItems(language, fetchImpl);
  if (items.length < 5) throw new Error(`pocas noticias (${items.length})`);
  // Si la respuesta llega cortada o sin noticias válidas, se pide una vez más.
  let written = await callClaude(env, writeBody(language, date, items), fetchImpl);
  let news = cleanNews(written.news, items);
  if (news.length === 0) {
    written = await callClaude(env, writeBody(language, date, items), fetchImpl);
    news = cleanNews(written.news, items);
  }
  let questions = cleanQuestions(written.questions, items);
  if (questions.length > 0) {
    try {
      const { keep } = await callClaude(env, reviewBody(language, items, questions), fetchImpl);
      const ok = new Set((Array.isArray(keep) ? keep : []).map(Number));
      questions = questions.filter((_, i) => ok.has(i));
    } catch {
      questions = []; // Sin revisión no se publica ninguna pregunta; las noticias sí.
    }
  }
  if (news.length === 0) throw new Error(`sin noticias válidas (${written._stop}, ${Array.isArray(written.news) ? written.news.length : "sin lista"} propuestas, ${items.length} titulares)`);
  return {
    version: 1,
    language,
    date,
    generated_at: new Date().toISOString(),
    news,
    questions: questions.map((q) => ({ topic: q.topic, line: toTsv(q, date) })),
  };
}

const latestKey = (language) => `daily:${language}:latest`;

/** Genera y guarda el lote de cada idioma pedido. Devuelve un resumen por idioma (para el registro y las pruebas). */
export async function generateAll(env, languages, now = new Date(), fetchImpl = fetch) {
  const report = {};
  if (!env.ANTHROPIC_API_KEY || !env.DAILY) return { error: "falta la clave o el almacén" };
  for (const language of languages) {
    // La fecha del lote es la del país al que va (Japón va 9 horas por delante).
    const offsetHours = language === "ja" ? 9 : 1;
    const date = new Date(now.getTime() + offsetHours * 3600_000).toISOString().slice(0, 10);
    try {
      const daily = await buildDaily(env, language, date, fetchImpl);
      const text = JSON.stringify(daily);
      await env.DAILY.put(latestKey(language), text);
      await env.DAILY.put(`daily:${language}:${date}`, text, { expirationTtl: 7 * 86400 });
      report[language] = { news: daily.news.length, questions: daily.questions.length };
    } catch (e) {
      report[language] = { error: String(e?.message || e) };
    }
  }
  return report;
}

/** Idiomas que tocan en cada tarea programada (wrangler.toml): Japón de madrugada en su hora; el resto, en la de Europa. */
export function languagesForCron(cron) {
  return cron === "0 20 * * *" ? ["ja"] : LANGUAGES.filter((l) => l !== "ja");
}

export async function readLatest(env, language) {
  if (!env.DAILY || !LANGUAGES.includes(language)) return null;
  return env.DAILY.get(latestKey(language));
}
