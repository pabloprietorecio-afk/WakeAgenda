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
        return body(system, tools, request.text, if (request.premium) modelPremium else model)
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
        fun parse(json: String): AssistantSpec = AssistantSpec(JSONObject(json))
    }
}
