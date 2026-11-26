// Ideas de regalo con IA (Premium). La app manda solo lo que el usuario escribe sobre la persona (sin nombre), la ocasión
// y el presupuesto. Claude devuelve ideas con una búsqueda para encontrarlas en la tienda: nunca enlaces inventados.

import spec from "../../app/src/main/assets/assistant_spec.json" with { type: "json" };

const OCCASIONS = ["birthday", "anniversary", "christmas", "other"];
const one = (s, max) => String(s ?? "").replace(/\s+/g, " ").trim().slice(0, max);

export function cleanGift(b) {
  if (!b || typeof b !== "object") return null;
  const about = one(b.about, 400);
  if (!about) return null;
  const language = String(b.language ?? "es");
  return {
    about,
    relation: one(b.relation, 60),
    age: Number.isInteger(b.age) && b.age > 0 && b.age < 120 ? b.age : null,
    occasion: OCCASIONS.includes(b.occasion) ? b.occasion : "other",
    budget: one(b.budget, 40),
    language: language in spec.languages ? language : "es",
    country: /^[A-Z]{2}$/.test(String(b.country ?? "")) ? b.country : "",
  };
}

const TOOL = {
  name: "gift_ideas",
  description: "Propone ideas de regalo.",
  input_schema: {
    type: "object",
    properties: {
      ideas: {
        type: "array",
        minItems: 3,
        maxItems: 6,
        items: {
          type: "object",
          properties: {
            title: { type: "string", description: "La idea, máximo 60 caracteres." },
            why: { type: "string", description: "Por qué encaja con esta persona, una frase, máximo 160 caracteres." },
            price: { type: "string", description: "Rango de precio orientativo en la moneda del país." },
            search: { type: "string", description: "Texto para buscarlo en una tienda online, máximo 60 caracteres." },
          },
          required: ["title", "why", "price", "search"],
        },
      },
    },
    required: ["ideas"],
  },
};

export function giftBody(c) {
  const details = [
    `Sobre la persona: ${c.about}`,
    c.relation && `Relación: ${c.relation}`,
    c.age && `Edad: ${c.age}`,
    `Ocasión: ${c.occasion}`,
    c.budget && `Presupuesto: ${c.budget}`,
    c.country && `País: ${c.country}`,
  ].filter(Boolean).join("\n");
  return {
    model: spec.model_premium ?? spec.model,
    max_tokens: 1200,
    system:
      `Eres un asesor de regalos de la app WakeAgenda. Responde SIEMPRE en ${spec.languages[c.language]}. ` +
      `Propón entre 4 y 6 ideas variadas y concretas (algún objeto, alguna experiencia, algo hecho a mano o personal), ` +
      `ajustadas a lo que se cuenta de la persona y al presupuesto. No inventes tiendas, marcas raras ni enlaces. ` +
      `Usa la herramienta gift_ideas.`,
    tools: [TOOL],
    tool_choice: { type: "tool", name: "gift_ideas" },
    messages: [{ role: "user", content: details }],
  };
}

export function cleanIdeas(input) {
  return (Array.isArray(input?.ideas) ? input.ideas : [])
    .map((i) => ({ title: one(i?.title, 80), why: one(i?.why, 200), price: one(i?.price, 40), search: one(i?.search, 80) }))
    .filter((i) => i.title && i.search)
    .slice(0, 6);
}

export async function runGifts(env, c, fetchImpl = fetch) {
  const r = await fetchImpl("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: { "content-type": "application/json", "anthropic-version": spec.anthropic_version, "x-api-key": env.ANTHROPIC_API_KEY },
    body: JSON.stringify(giftBody(c)),
  });
  if (!r.ok) {
    const e = new Error(`api ${r.status}`);
    e.status = r.status === 429 || r.status === 529 ? 503 : 502;
    throw e;
  }
  const data = await r.json();
  const use = (data.content ?? []).find((b) => b.type === "tool_use");
  return { ideas: cleanIdeas(use?.input) };
}
