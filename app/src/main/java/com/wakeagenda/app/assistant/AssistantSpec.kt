package com.wakeagenda.app.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Construye las peticiones a la API de Claude a partir del contrato `assets/assistant_spec.json` (el mismo que usa el
 * servidor). Lógica pura.
 */
class AssistantSpec private constructor(private val root: JSONObject) {

    val model: String get() = root.getString("model")
    val modelPremium: String get() = root.optString("model_premium", "").ifBlank { model }
    val anthropicVersion: String get() = root.getString("anthropic_version")
    private val maxTokens: Int get() = root.optInt("max_tokens", 1500)

    fun languageName(code: String): String {
        val names = root.getJSONObject("languages")
        return names.optString(code, "").ifBlank { names.getString("en") }
    }

    /** Petición de «Pídeme lo que quieras». Con [search] = false no se ofrece la búsqueda web. */
    fun askBody(request: AssistantRequest, search: Boolean): JSONObject {
        val system = fill(
            root.getString("system_ask"),
            request.now, request.language, request.country, topic = "",
        )
        val tools = JSONArray()
        if (search) tools.put(searchTool(request.now, request.country))
        copyTools(root.getJSONArray("tools_ask"), tools)
        val body = body(system, tools, request.text, if (request.premium) modelPremium else model)
        val messages = JSONArray()
        for (turn in historyMessages(request.history)) messages.put(turn)
        messages.put(JSONObject().put("role", "user").put("content", request.text))
        return body.put("messages", messages)
    }

    /** Petición de la comprobación de un aviso inteligente (siempre el modelo económico). */
    fun checkBody(request: CheckRequest, search: Boolean): JSONObject {
        val system = fill(
            root.getString("system_check"),
            request.now, request.language, request.country, topic = request.topic,
        ).replace("{condition}", request.condition)
        val tools = JSONArray()
        if (search) tools.put(searchTool(request.now, request.country))
        copyTools(root.getJSONArray("tools_check"), tools)
        val ask = if (request.condition.isBlank()) request.topic else "${request.topic}. ¿Se cumple: ${request.condition}?"
        return body(system, tools, ask, model)
    }

    /** Petición de la comprobación semanal de una fecha vigilada. */
    fun watchBody(request: WatchRequest, search: Boolean): JSONObject {
        val system = fill(
            root.getString("system_watch"),
            request.now, request.language, request.country, topic = request.topic,
        )
        val tools = JSONArray()
        if (search) tools.put(searchTool(request.now, request.country))
        copyTools(root.getJSONArray("tools_watch"), tools)
        return body(system, tools, request.topic, model)
    }

    private fun body(system: String, tools: JSONArray, userText: String, modelId: String): JSONObject {
        val message = JSONObject().put("role", "user").put("content", userText)
        return JSONObject()
            .put("model", modelId)
            .put("max_tokens", maxTokens)
            .put("system", system)
            .put("tools", tools)
            .put("messages", JSONArray().put(message))
    }

    private fun searchTool(now: ZonedDateTime, country: String?): JSONObject {
        val tool = JSONObject(root.getJSONObject("web_search").toString())
        val code = country?.trim()?.uppercase().orEmpty()
        if (Regex("[A-Z]{2}").matches(code)) {
            tool.put(
                "user_location",
                JSONObject().put("type", "approximate").put("country", code).put("timezone", now.zone.id),
            )
        }
        return tool
    }

    private fun copyTools(from: JSONArray, into: JSONArray) {
        for (i in 0 until from.length()) into.put(JSONObject(from.getJSONObject(i).toString()))
    }

    private fun fill(template: String, now: ZonedDateTime, language: String, country: String?, topic: String): String {
        val weekday = now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es"))
        val code = country?.trim()?.uppercase().orEmpty()
        return template
            .replace("{weekday}", weekday)
            .replace("{date}", now.toLocalDate().toString())
            .replace("{time}", now.format(DateTimeFormatter.ofPattern("HH:mm")))
            .replace("{zone}", now.zone.id)
            .replace("{country}", if (Regex("[A-Z]{2}").matches(code)) code else "desconocido")
            .replace("{language}", languageName(language))
            .replace("{topic}", topic)
    }

    companion object {
        /**
         * Turnos anteriores para la API: como mucho los 8 últimos, empezando por el usuario, alternando (los seguidos del
         * mismo lado se unen) y acabando en el asistente. Igual que cleanHistory del servidor.
         */
        fun historyMessages(history: List<Turn>): List<JSONObject> {
            data class T(val user: Boolean, var text: String)
            val turns = mutableListOf<T>()
            for (turn in history.takeLast(8)) {
                val text = turn.text.replace(Regex("[ \\t]+"), " ").trim().take(1200)
                if (text.isEmpty()) continue
                val last = turns.lastOrNull()
                if (last != null && last.user == turn.fromUser) last.text = (last.text + "\n" + text).take(1600)
                else turns.add(T(turn.fromUser, text))
            }
            while (turns.isNotEmpty() && !turns.first().user) turns.removeAt(0)
            while (turns.isNotEmpty() && turns.last().user) turns.removeAt(turns.size - 1)
            return turns.map { JSONObject().put("role", if (it.user) "user" else "assistant").put("content", it.text) }
        }

        fun parse(json: String): AssistantSpec = AssistantSpec(JSONObject(json))
    }
}
