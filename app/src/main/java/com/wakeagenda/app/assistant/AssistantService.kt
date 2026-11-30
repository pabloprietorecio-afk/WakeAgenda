package com.wakeagenda.app.assistant

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.format.DateTimeFormatter

/** Respuesta HTTP en bruto. `status` 0 = no hubo conexión. */
data class HttpReply(val status: Int, val body: String)

/** Un POST con JSON (bloqueante). Se separa para poder probar el servicio sin red. */
interface AssistantTransport {
    fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpReply
}

/** Transporte real, con lo que trae Java (sin dependencias). */
class UrlConnectionTransport : AssistantTransport {
    override fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpReply {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            return HttpReply(0, e.message.orEmpty())
        }
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = timeoutMs
            connection.doOutput = true
            for ((name, value) in headers) connection.setRequestProperty(name, value)
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpReply(status, text)
        } catch (e: IOException) {
            HttpReply(0, e.message.orEmpty())
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * Habla con Claude y devuelve respuestas ya validadas. Bloqueante: quien lo llame lo hace fuera del hilo principal.
 *
 *  - [AssistantEndpoint.Server]: el servidor propio (worker/) recibe solo el texto, la fecha, el idioma y el país, y
 *    construye él la petición (el prompt y la clave nunca salen del servidor).
 *  - [AssistantEndpoint.Direct]: clave de prueba pegada en la app (solo en compilaciones de depuración); la petición
 *    se construye aquí con el mismo contrato que usa el servidor.
 */
class AssistantService(
    private val transport: AssistantTransport,
    private val spec: AssistantSpec,
) {

    fun ask(endpoint: AssistantEndpoint, request: AssistantRequest): AssistantOutcome<AssistantReply> {
        val local = request.now.toLocalDateTime()
        return when (endpoint) {
            AssistantEndpoint.None -> AssistantOutcome.Failure(FailureKind.NOT_CONFIGURED)
            is AssistantEndpoint.Server -> {
                val payload = JSONObject()
                    .put("text", request.text)
                    .put("premium", request.premium)
                    .put("now", request.now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                    .put("zone", request.now.zone.id)
                    .put("language", request.language)
                    .put("country", request.country.orEmpty())
                    .put("history", JSONArray().apply {
                        for (t in request.history.takeLast(8)) {
                            put(JSONObject().put("role", if (t.fromUser) "user" else "assistant").put("text", t.text.take(1200)))
                        }
                    })
                parse(post(endpoint.baseUrl + "/asistente", serverHeaders(), payload)) { AssistantParser.parseReply(it, local) }
            }
            is AssistantEndpoint.Direct -> {
                parse(direct(endpoint.apiKey, spec.askBody(request, search = true)) { spec.askBody(request, search = false) }) {
                    AssistantParser.parseReply(it, local)
                }
            }
        }
    }

    fun checkWatch(endpoint: AssistantEndpoint, request: WatchRequest): AssistantOutcome<WatchOutcome> {
        val local = request.now.toLocalDateTime()
        return when (endpoint) {
            AssistantEndpoint.None -> AssistantOutcome.Failure(FailureKind.NOT_CONFIGURED)
            is AssistantEndpoint.Server -> {
                val payload = JSONObject()
                    .put("topic", request.topic)
                    .put("now", request.now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                    .put("zone", request.now.zone.id)
                    .put("language", request.language)
                    .put("country", request.country.orEmpty())
                parse(post(endpoint.baseUrl + "/vigilante", serverHeaders(), payload)) { AssistantParser.parseWatch(it, local) }
            }
            is AssistantEndpoint.Direct -> {
                parse(direct(endpoint.apiKey, spec.watchBody(request, search = true)) { spec.watchBody(request, search = false) }) {
                    AssistantParser.parseWatch(it, local)
                }
            }
        }
    }

    fun check(endpoint: AssistantEndpoint, request: CheckRequest): AssistantOutcome<CheckOutcome> =
        when (endpoint) {
            AssistantEndpoint.None -> AssistantOutcome.Failure(FailureKind.NOT_CONFIGURED)
            is AssistantEndpoint.Server -> {
                val payload = JSONObject()
                    .put("topic", request.topic)
                    .put("condition", request.condition)
                    .put("now", request.now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                    .put("zone", request.now.zone.id)
                    .put("language", request.language)
                    .put("country", request.country.orEmpty())
                parse(post(endpoint.baseUrl + "/comprobar", serverHeaders(), payload)) { AssistantParser.parseCheck(it) }
            }
            is AssistantEndpoint.Direct -> {
                parse(direct(endpoint.apiKey, spec.checkBody(request, search = true)) { spec.checkBody(request, search = false) }) {
                    AssistantParser.parseCheck(it)
                }
            }
        }

    // ---------- Conexión ----------

    private sealed interface Raw {
        data class Ok(val json: JSONObject) : Raw
        data class Fail(val kind: FailureKind, val detail: String) : Raw
    }

    private fun serverHeaders(): Map<String, String> = mapOf("content-type" to "application/json")

    private fun post(url: String, headers: Map<String, String>, body: JSONObject): Raw =
        interpret(transport.post(url, headers, body.toString(), READ_TIMEOUT_MS))

    /**
     * Llamada directa a la API. Si rechaza la herramienta de búsqueda (400), se repite sin ella: el asistente sigue
     * sirviendo para crear alarmas y eventos aunque no pueda buscar. Si la respuesta pide continuar
     * («pause_turn», cuando una búsqueda larga se corta), se continúa hasta [MAX_CONTINUATIONS] veces.
     */
    private fun direct(apiKey: String, first: JSONObject, withoutSearch: () -> JSONObject): Raw {
        val headers = mapOf(
            "content-type" to "application/json",
            "x-api-key" to apiKey,
            "anthropic-version" to spec.anthropicVersion,
        )
        var body = first
        var downgraded = false
        var continuations = 0
        val accumulated = JSONArray()
        while (true) {
            val raw = post(ANTHROPIC_URL, headers, body)
            if (raw is Raw.Fail) {
                if (raw.kind == FailureKind.SERVER && raw.detail.startsWith("400") && !downgraded && continuations == 0) {
                    downgraded = true
                    body = withoutSearch()
                    continue
                }
                return raw
            }
            val json = (raw as Raw.Ok).json
            val content = json.optJSONArray("content") ?: JSONArray()
            for (i in 0 until content.length()) accumulated.put(content.get(i))
            if (json.optString("stop_reason") == "pause_turn" && continuations < MAX_CONTINUATIONS) {
                continuations++
                // Se devuelve a la API lo que ya dijo para que siga por donde iba.
                val messages = JSONArray(first.getJSONArray("messages").toString())
                messages.put(JSONObject().put("role", "assistant").put("content", JSONArray(accumulated.toString())))
                body = JSONObject(body.toString()).put("messages", messages)
                continue
            }
            return Raw.Ok(JSONObject().put("content", accumulated).put("stop_reason", json.optString("stop_reason")))
        }
    }

    private fun interpret(reply: HttpReply): Raw {
        if (reply.status == 0) return Raw.Fail(FailureKind.OFFLINE, reply.body)
        if (reply.status in 200..299) {
            return try {
                Raw.Ok(JSONObject(reply.body))
            } catch (e: JSONException) {
                Raw.Fail(FailureKind.BAD_RESPONSE, "json")
            }
        }
        val kind = when (reply.status) {
            401, 403 -> FailureKind.UNAUTHORIZED
            429 -> FailureKind.RATE_LIMITED
            else -> FailureKind.SERVER
        }
        return Raw.Fail(kind, "${reply.status} ${errorMessage(reply.body)}".trim())
    }

    private fun errorMessage(body: String): String = try {
        val json = JSONObject(body)
        val nested = json.optJSONObject("error")
        (nested?.optString("message") ?: json.optString("error")).take(200)
    } catch (e: JSONException) {
        ""
    }

    private fun <T> parse(raw: Raw, build: (JSONObject) -> T): AssistantOutcome<T> = when (raw) {
        is Raw.Fail -> AssistantOutcome.Failure(raw.kind, raw.detail)
        is Raw.Ok -> try {
            AssistantOutcome.Success(build(raw.json))
        } catch (e: JSONException) {
            AssistantOutcome.Failure(FailureKind.BAD_RESPONSE, "parse")
        }
    }

    companion object {
        const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"
        /** Una búsqueda web puede tardar; el móvil espera hasta este tiempo. */
        const val READ_TIMEOUT_MS = 90_000
        const val MAX_CONTINUATIONS = 3
    }
}
