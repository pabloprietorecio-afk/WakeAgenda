// Asistente IA de WakeAgenda (docs/ASISTENTE_IA.md).
//   POST /asistente  {text, now, zone, language, country}  →  {content: [...], stop_reason}
//   POST /vigilante  {topic, now, zone, language, country} →  {content: [...], stop_reason}
// La app manda solo datos; el prompt y las herramientas salen del contrato app/src/main/assets/assistant_spec.json (el
// mismo que usa la app en modo de prueba), y la clave de la API nunca sale de aquí. La respuesta se limpia: solo texto,
// citas, llamadas a herramientas y enlaces de búsqueda (sin el contenido cifrado de la búsqueda web).

import spec from "../../app/src/main/assets/assistant_spec.json" with { type: "json" };

const API = "https://api.anthropic.com/v1/messages";
const DAYS = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];
const NOW = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2})?(Z|[+-]\d{2}:\d{2})$/;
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
  };
}

// Datos válidos o null.
export function cleanAsk(b) {
  const c = common(b);
  const text = oneLine(b?.text, 600);
  if (!c || text.length === 0) return null;
  return { ...c, text };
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

// Igual que AssistantSpec.askBody / watchBody en la app.
export function buildBody(kind, c, search) {
  const watch = kind === "watch";
  const tools = [];
  if (search) tools.push(searchTool(c));
  tools.push(...structuredClone(watch ? spec.tools_watch : spec.tools_ask));
  return {
    model: spec.model,
    max_tokens: spec.max_tokens,
    system: fill(watch ? spec.system_watch : spec.system_ask, c, watch ? c.topic : ""),
    tools,
    messages: [{ role: "user", content: watch ? c.topic : c.text }],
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

const ROUTES = { "/asistente": ["ask", cleanAsk], "/vigilante": ["watch", cleanWatch] };

export default {
  async fetch(request, env, _ctx, fetchImpl = fetch) {
    const url = new URL(request.url);
    const route = ROUTES[url.pathname];
    if (!route) return json({ error: "no existe" }, 404);
    if (request.method !== "POST") return json({ error: "solo POST" }, 405);
    const limiter = env.ASSISTANT_IP;
    if (limiter) {
      const ip = request.headers.get("cf-connecting-ip") || "?";
      const { success } = await limiter.limit({ key: ip });
      if (!success) return json({ error: "demasiadas peticiones" }, 429);
    }
    if (Number(request.headers.get("content-length") || 0) > 4000) return json({ error: "demasiado grande" }, 413);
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
      return json(await runClaude(env, kind, c, fetchImpl));
    } catch (e) {
      return json({ error: String(e?.message || e) }, e?.status || 502);
    }
  },
};
