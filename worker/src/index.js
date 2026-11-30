// Asistente IA de WakeAgenda (docs/ASISTENTE_IA.md).
//   POST /asistente  {text, now, zone, language, country}  →  {content: [...], stop_reason}
//   POST /vigilante  {topic, now, zone, language, country} →  {content: [...], stop_reason}
//   POST /comprobar  {topic, condition, now, zone, language, country} → {content: [...]} (avisos inteligentes)
//   GET  /diario?lang=es                                    →  lote del día (docs/IA_DIARIA.md), que genera la tarea programada
//   POST /diario/generar  (Authorization: Bearer DAILY_TOKEN) → genera el lote ya (lo usa el despliegue)
//   POST /reportar   {kind, content, language} → guarda un aviso de contenido IA inapropiado (política de Google Play)
//   POST /regalos    {about, relation, age, occasion, budget, language, country} → {ideas: [...]}  (Premium)
// La app manda solo datos; el prompt y las herramientas salen del contrato app/src/main/assets/assistant_spec.json (el
// mismo que usa la app en modo de prueba), y la clave de la API nunca sale de aquí. La respuesta se limpia: solo texto,
// citas, llamadas a herramientas y enlaces de búsqueda (sin el contenido cifrado de la búsqueda web).

import spec from "../../app/src/main/assets/assistant_spec.json" with { type: "json" };
import { generateAll, languagesForCron, readLatest, LANGUAGES } from "./daily.js";
import { cleanGift, runGifts } from "./gifts.js";

const API = "https://api.anthropic.com/v1/messages";
const DAYS = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];
const NOW = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d{1,9})?)?(Z|[+-]\d{2}:\d{2})$/;
const ZONE = /^[A-Za-z_]+(\/[A-Za-z0-9_+-]+){0,2}$/;
const MAX_CONTINUATIONS = 3;

class HttpError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

const oneLine = (s, max) => String(s ?? "").replace(/\s+/g, " ").trim().slice(0, max);

function common(b) {
  if (!b || typeof b !== "object") return null;
  const now = String(b.now ?? "");
  const zone = String(b.zone ?? "");
  if (!NOW.test(now) || !ZONE.test(zone) || zone.length > 40 || Number.isNaN(Date.parse(now))) return null;
  const language = String(b.language ?? "es");
  const country = String(b.country ?? "").toUpperCase();
  return {
    now, zone,
    language: language in spec.languages ? language : "es",
    country: /^[A-Z]{2}$/.test(country) ? country : "",
    // La app dice si es Premium (no se puede comprobar aquí): solo cambia el modelo; el abuso lo frena el límite por IP.
    premium: b.premium === true,
  };
}

// Datos válidos o null.
export function cleanAsk(b) {
  const c = common(b);
  const text = oneLine(b?.text, 600);
  if (!c || text.length === 0) return null;
  return { ...c, text, history: cleanHistory(b?.history) };
}

// Lo hablado antes en el chat (texto solo, como mucho 8 turnos): empieza por el usuario, alterna y acaba en el asistente.
export function cleanHistory(raw) {
  if (!Array.isArray(raw)) return [];
  const turns = [];
  for (const t of raw.slice(-8)) {
    const role = t?.role === "assistant" ? "assistant" : t?.role === "user" ? "user" : null;
    const text = String(t?.text ?? "").replace(/[ \t]+/g, " ").trim().slice(0, 1200);
    if (!role || !text) continue;
    const last = turns[turns.length - 1];
    if (last && last.role === role) last.content = `${last.content}\n${text}`.slice(0, 1600);
    else turns.push({ role, content: text });
  }
  while (turns.length && turns[0].role !== "user") turns.shift();
  while (turns.length && turns[turns.length - 1].role !== "assistant") turns.pop();
  return turns;
}

export function cleanCheck(b) {
  const c = common(b);
  const topic = oneLine(b?.topic, 200);
  if (!c || topic.length === 0) return null;
  return { ...c, topic, condition: oneLine(b?.condition, 200), premium: false };
}

export function cleanWatch(b) {
  const c = common(b);
  const topic = oneLine(b?.topic, 160);
  if (!c || topic.length === 0) return null;
  return { ...c, topic };
}

function fill(template, c, topic) {
  const date = c.now.slice(0, 10);
  const weekday = DAYS[new Date(`${date}T12:00:00Z`).getUTCDay()];
  return template
    .replaceAll("{weekday}", weekday)
    .replaceAll("{date}", date)
    .replaceAll("{time}", c.now.slice(11, 16))
    .replaceAll("{zone}", c.zone)
    .replaceAll("{country}", c.country || "desconocido")
    .replaceAll("{language}", spec.languages[c.language])
    .replaceAll("{topic}", topic);
}

function searchTool(c) {
  const tool = structuredClone(spec.web_search);
  if (c.country) tool.user_location = { type: "approximate", country: c.country, timezone: c.zone };
  return tool;
}

// Igual que AssistantSpec.askBody / watchBody / checkBody en la app.
export function buildBody(kind, c, search) {
  const tools = [];
  if (search) tools.push(searchTool(c));
  if (kind === "watch") {
    tools.push(...structuredClone(spec.tools_watch));
    return { model: spec.model, max_tokens: spec.max_tokens, system: fill(spec.system_watch, c, c.topic), tools, messages: [{ role: "user", content: c.topic }] };
  }
  if (kind === "check") {
    tools.push(...structuredClone(spec.tools_check));
    const system = fill(spec.system_check, c, c.topic).replaceAll("{condition}", c.condition || "");
    const ask = c.condition ? `${c.topic}. ¿Se cumple: ${c.condition}?` : c.topic;
    return { model: spec.model, max_tokens: spec.max_tokens, system, tools, messages: [{ role: "user", content: ask }] };
  }
  tools.push(...structuredClone(spec.tools_ask));
  return {
    model: c.premium ? spec.model_premium : spec.model,
    max_tokens: spec.max_tokens,
    system: fill(spec.system_ask, c, ""),
    tools,
    messages: [...(c.history ?? []), { role: "user", content: c.text }],
  };
}

// Solo lo que la app necesita: sin el contenido cifrado de la búsqueda.
export function sanitize(content) {
  const out = [];
  for (const b of content) {
    if (b.type === "text") {
      const citations = (b.citations ?? []).filter((x) => x?.url).map((x) => ({ url: x.url, title: x.title ?? "" }));
      out.push({ type: "text", text: String(b.text ?? ""), ...(citations.length ? { citations } : {}) });
    } else if (b.type === "tool_use") {
      out.push({ type: "tool_use", name: b.name, input: b.input ?? {} });
    } else if (b.type === "web_search_tool_result" && Array.isArray(b.content)) {
      out.push({
        type: "web_search_tool_result",
        content: b.content.filter((x) => x?.url).map((x) => ({ type: "web_search_result", title: x.title ?? "", url: x.url })),
      });
    }
  }
  return out;
}

// Si la API rechaza la búsqueda (400) se repite sin ella; si una búsqueda larga se corta (pause_turn) se continúa.
export async function runClaude(env, kind, c, fetchImpl = fetch) {
  const call = (body) => fetchImpl(API, {
    method: "POST",
    headers: { "content-type": "application/json", "anthropic-version": spec.anthropic_version, "x-api-key": env.ANTHROPIC_API_KEY },
    body: JSON.stringify(body),
  });
  let body = buildBody(kind, c, true);
  const first = body;
  let downgraded = false;
  let continuations = 0;
  const acc = [];
  for (;;) {
    const r = await call(body);
    if (r.status === 400 && !downgraded && continuations === 0) {
      downgraded = true;
      body = buildBody(kind, c, false);
      continue;
    }
    if (!r.ok) throw new HttpError(r.status === 429 || r.status === 529 ? 503 : 502, `api ${r.status}`);
    const data = await r.json();
    acc.push(...(data.content ?? []));
    if (data.stop_reason === "pause_turn" && continuations < MAX_CONTINUATIONS) {
      continuations++;
      body = { ...body, messages: [...first.messages, { role: "assistant", content: structuredClone(acc) }] };
      continue;
    }
    return { content: sanitize(acc), stop_reason: data.stop_reason ?? null };
  }
}

const json = (obj, status = 200) =>
  new Response(JSON.stringify(obj), { status, headers: { "content-type": "application/json; charset=utf-8" } });

const ROUTES = { "/asistente": ["ask", cleanAsk], "/vigilante": ["watch", cleanWatch], "/comprobar": ["check", cleanCheck] };

async function limited(request, env) {
  const limiter = env.ASSISTANT_IP;
  if (!limiter) return false;
  const ip = request.headers.get("cf-connecting-ip") || "?";
  const { success } = await limiter.limit({ key: ip });
  return !success;
}

async function daily(request, env, url, fetchImpl) {
  if (url.pathname === "/diario/generar") {
    if (request.method !== "POST") return json({ error: "solo POST" }, 405);
    const auth = request.headers.get("authorization") || "";
    if (!env.DAILY_TOKEN || auth !== `Bearer ${env.DAILY_TOKEN}`) return json({ error: "no autorizado" }, 401);
    const only = url.searchParams.get("lang");
    const languages = only && LANGUAGES.includes(only) ? [only] : LANGUAGES;
    return json(await generateAll(env, languages, new Date(), fetchImpl));
  }
  if (request.method !== "GET") return json({ error: "solo GET" }, 405);
  const text = await readLatest(env, url.searchParams.get("lang") || "es");
  if (!text) return json({ error: "aún no hay lote" }, 404);
  return new Response(text, {
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "public, max-age=1800" },
  });
}

export function cleanReport(b) {
  const kinds = ["assistant", "news", "gift", "question"];
  if (!b || typeof b !== "object" || !kinds.includes(b.kind)) return null;
  const content = oneLine(b.content, 1500);
  if (!content) return null;
  return { kind: b.kind, content, language: oneLine(b.language, 5) };
}

async function report(request, env) {
  if (request.method !== "POST") return json({ error: "solo POST" }, 405);
  if (await limited(request, env)) return json({ error: "demasiadas peticiones" }, 429);
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ error: "json no válido" }, 400);
  }
  const r = cleanReport(body);
  if (!r) return json({ error: "datos no válidos" }, 400);
  if (env.DAILY) {
    const key = `report:${new Date().toISOString()}:${crypto.randomUUID().slice(0, 8)}`;
    await env.DAILY.put(key, JSON.stringify(r), { expirationTtl: 180 * 86400 });
  }
  console.log("reporte", JSON.stringify(r));
  return json({ ok: true });
}

async function gifts(request, env, fetchImpl) {
  if (request.method !== "POST") return json({ error: "solo POST" }, 405);
  if (await limited(request, env)) return json({ error: "demasiadas peticiones" }, 429);
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ error: "json no válido" }, 400);
  }
  const c = cleanGift(body);
  if (!c) return json({ error: "datos no válidos" }, 400);
  if (!env.ANTHROPIC_API_KEY) return json({ error: "falta la clave en el servidor" }, 500);
  try {
    return json(await runGifts(env, c, fetchImpl));
  } catch (e) {
    return json({ error: String(e?.message || e) }, e?.status || 502);
  }
}

export default {
  async scheduled(event, env, ctx) {
    ctx.waitUntil(generateAll(env, languagesForCron(event.cron)).then((r) => console.log("lote diario", JSON.stringify(r))));
  },

  async fetch(request, env, _ctx, fetchImpl = fetch) {
    const url = new URL(request.url);
    if (url.pathname.startsWith("/diario")) return daily(request, env, url, fetchImpl);
    if (url.pathname === "/regalos") return gifts(request, env, fetchImpl);
    if (url.pathname === "/reportar") return report(request, env);
    const route = ROUTES[url.pathname];
    if (!route) return json({ error: "no existe" }, 404);
    if (request.method !== "POST") return json({ error: "solo POST" }, 405);
    if (await limited(request, env)) return json({ error: "demasiadas peticiones" }, 429);
    if (Number(request.headers.get("content-length") || 0) > 16000) return json({ error: "demasiado grande" }, 413);
    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: "json no válido" }, 400);
    }
    const [kind, clean] = route;
    const c = clean(body);
    if (!c) return json({ error: "datos no válidos" }, 400);
    if (!env.ANTHROPIC_API_KEY) return json({ error: "falta la clave en el servidor" }, 500);
    try {
      let out = await runClaude(env, kind, c, fetchImpl);
      // A veces la respuesta llega solo con resultados de búsqueda, sin texto ni acciones: se repite una vez.
      if (!out.content.some((b) => b.type === "text" || b.type === "tool_use")) out = await runClaude(env, kind, c, fetchImpl);
      return json(out);
    } catch (e) {
      return json({ error: String(e?.message || e) }, e?.status || 502);
    }
  },
};
