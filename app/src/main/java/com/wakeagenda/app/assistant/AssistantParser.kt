package com.wakeagenda.app.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Convierte la respuesta de la API de Claude (el JSON de /v1/messages, tal cual o ya limpiado por el servidor) en un
 * [AssistantReply] o un [WatchOutcome]. Es la frontera de confianza de la app: lo que sale de aquí ya está validado
 * (rangos, fechas futuras, textos recortados); lo que no pasa se descarta y se cuenta en `dropped`.
 *
 * Lógica pura.
 */
object AssistantParser {
    const val MAX_ACTIONS = 4
    private const val MAX_SOURCES = 4
    private const val MAX_TEXT = 1200
    private val TIME = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")

    fun parseReply(json: JSONObject, now: LocalDateTime): AssistantReply {
        val content = json.optJSONArray("content") ?: JSONArray()
        val lastSearch = lastIndexOfType(content, "web_search_tool_result")
        val text = StringBuilder()
        val actions = mutableListOf<AssistantAction>()
        var dropped = 0
        val sources = mutableListOf<Source>()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            when (str(block, "type")) {
                "text" -> {
                    // Con búsqueda web, lo que va antes del último resultado es «voy a buscar…»: solo vale lo de después.
                    if (i > lastSearch) text.append(str(block, "text"))
                    collectCitations(block.optJSONArray("citations"), sources)
                }
                "web_search_tool_result" -> collectResults(block.optJSONArray("content"), sources)
                "tool_use" -> {
                    val action = parseAction(str(block, "name"), block.optJSONObject("input"), now)
                    if (action == null) dropped++ else if (actions.size < MAX_ACTIONS) actions.add(action) else dropped++
                }
            }
        }
        val clean = text.toString().replace(Regex("\\s+"), " ").trim().take(MAX_TEXT)
        return AssistantReply(clean, actions, distinct(sources), dropped)
    }

    fun parseWatch(json: JSONObject, now: LocalDateTime): WatchOutcome {
        val content = json.optJSONArray("content") ?: JSONArray()
        val sources = mutableListOf<Source>()
        var outcome: WatchOutcome? = null
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            when (str(block, "type")) {
                "text" -> collectCitations(block.optJSONArray("citations"), sources)
                "web_search_tool_result" -> collectResults(block.optJSONArray("content"), sources)
                "tool_use" -> if (str(block, "name") == "report_date") {
                    val input = block.optJSONObject("input") ?: JSONObject()
                    val date = parseDate(str(input, "date"))
                    // «Encontrada» solo con fecha válida y futura; si no, es que todavía no hay fecha fiable.
                    val found = input.optBoolean("found", false) && date != null && !date.isBefore(now.toLocalDate())
                    outcome = WatchOutcome(found, if (found) date else null, clean(str(input, "note"), 300), emptyList())
                }
            }
        }
        val base = outcome ?: WatchOutcome(false, null, "", emptyList())
        return base.copy(sources = distinct(sources))
    }

    fun parseCheck(json: JSONObject): CheckOutcome {
        val content = json.optJSONArray("content") ?: JSONArray()
        val sources = mutableListOf<Source>()
        var outcome: CheckOutcome? = null
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            when (str(block, "type")) {
                "text" -> collectCitations(block.optJSONArray("citations"), sources)
                "web_search_tool_result" -> collectResults(block.optJSONArray("content"), sources)
                "tool_use" -> if (str(block, "name") == "report_check") {
                    val input = block.optJSONObject("input") ?: JSONObject()
                    outcome = CheckOutcome(
                        met = input.optBoolean("met", false),
                        settled = input.optBoolean("settled", false),
                        summary = AssistantText.cutAtSentence(clean(str(input, "summary"), 1500), 1200),
                        sources = emptyList(),
                    )
                }
            }
        }
        // Sin report_check no se sabe nada: se trata como «no se cumple» y se vuelve a comprobar.
        val base = outcome ?: CheckOutcome(false, false, "", emptyList())
        return base.copy(sources = distinct(sources))
    }

    internal fun parseAction(name: String, input: JSONObject?, now: LocalDateTime): AssistantAction? {
        if (input == null) return null
        return try {
            when (name) {
                "create_alarm" -> alarm(input, now)
                "create_event" -> event(input, now)
                "create_reminder" -> reminder(input, now)
                "watch_date" -> watch(input)
                "smart_alert" -> smart(input, now)
                "open_in_app" -> openInApp(input, now)
                else -> null
            }
        } catch (e: DateTimeException) {
            null
        } catch (e: NumberFormatException) {
            null
        }
    }

    private fun alarm(input: JSONObject, now: LocalDateTime): AssistantAction? {
        val time = parseTime(str(input, "time")) ?: return null
        val dateText = str(input, "date")
        val date = if (dateText.isBlank()) null else (parseDate(dateText) ?: return null)
        if (date != null && date.isBefore(now.toLocalDate())) return null
        if (date != null && date == now.toLocalDate() && !time.isAfter(now.toLocalTime())) return null
        val repeat = when (str(input, "repeat").lowercase()) {
            "daily" -> AssistantRepeat.DAILY
            "weekdays" -> AssistantRepeat.WEEKDAYS
            "weekends" -> AssistantRepeat.WEEKENDS
            "custom" -> AssistantRepeat.CUSTOM
            else -> AssistantRepeat.ONCE
        }
        var mask = 0
        if (repeat == AssistantRepeat.CUSTOM) {
            val days = input.optJSONArray("days") ?: JSONArray()
            for (i in 0 until days.length()) {
                val d = days.optInt(i, 0)
                if (d in 1..7) mask = mask or (1 shl (d - 1))
            }
            if (mask == 0) return null
        }
        return AssistantAction.CreateAlarm(
            hour = time.hour,
            minute = time.minute,
            // Una alarma repetida no lleva día fijo.
            date = if (repeat == AssistantRepeat.ONCE) date else null,
            repeat = repeat,
            daysMask = mask,
            label = clean(str(input, "label"), 80),
        )
    }

    private fun event(input: JSONObject, now: LocalDateTime): AssistantAction? {
        val title = clean(str(input, "title"), 100)
        if (title.isEmpty()) return null
        val date = parseDate(str(input, "date")) ?: return null
        if (date.isBefore(now.toLocalDate())) return null
        val timeText = str(input, "time")
        val time = if (timeText.isBlank()) null else (parseTime(timeText) ?: return null)
        if (time != null && LocalDateTime.of(date, time).isBefore(now)) return null
        val duration = input.optInt("duration_minutes", 60).coerceIn(5, 1440)
        val reminders = if (input.has("remind_before_minutes")) {
            val raw = input.optJSONArray("remind_before_minutes") ?: JSONArray()
            val list = mutableListOf<Int>()
            for (i in 0 until raw.length()) {
                val m = raw.optInt(i, -1)
                if (m in 0..43200 && m !in list && list.size < 4) list.add(m)
            }
            list.sortedDescending()
        } else {
            listOf(15)
        }
        return AssistantAction.CreateEvent(
            title = title,
            date = date,
            time = time,
            durationMinutes = duration,
            location = clean(str(input, "location"), 120),
            remindBeforeMinutes = reminders,
            category = category(str(input, "category")),
        )
    }

    private fun reminder(input: JSONObject, now: LocalDateTime): AssistantAction? {
        val text = clean(str(input, "text"), 100)
        if (text.isEmpty()) return null
        val at = LocalDateTime.parse(str(input, "at").trim())
        if (!at.isAfter(now) || at.isAfter(now.plusDays(400))) return null
        return AssistantAction.CreateReminder(at.withSecond(0).withNano(0), text)
    }

    private fun watch(input: JSONObject): AssistantAction? {
        val topic = clean(str(input, "topic"), 160)
        val title = clean(str(input, "event_title"), 100)
        if (topic.isEmpty() || title.isEmpty()) return null
        return AssistantAction.WatchDate(topic, title, input.optInt("remind_before_days", 0).coerceIn(0, 60))
    }

    /** Como mucho una semana de comprobaciones: cada una cuesta (búsqueda web). */
    const val SMART_MAX_DAYS = 7L

    private fun smart(input: JSONObject, now: LocalDateTime): AssistantAction? {
        val check = if (str(input, "check").trim().equals("rain", ignoreCase = true)) SmartCheck.RAIN else SmartCheck.WEB
        val topic = clean(str(input, "topic"), 200)
        if (topic.isEmpty() && check == SmartCheck.WEB) return null
        val condition = clean(str(input, "condition"), 200)
        val from = LocalDateTime.parse(str(input, "from").trim()).withSecond(0).withNano(0)
        val untilText = str(input, "until").trim()
        var until = if (untilText.isEmpty()) from else LocalDateTime.parse(untilText).withSecond(0).withNano(0)
        if (until.isBefore(from)) until = from
        if (!until.isAfter(now)) return null
        if (from.isAfter(now.plusDays(SMART_MAX_DAYS + 1))) return null
        // «Desde ahora»: la primera comprobación, en un minuto.
        val start = if (from.isAfter(now)) from else now.plusMinutes(1).withSecond(0).withNano(0)
        val end = minOf(until, start.plusDays(SMART_MAX_DAYS))
        val eventInput = input.optJSONObject("event")
        val event = if (eventInput == null) null else (event(eventInput, now) as? AssistantAction.CreateEvent ?: return null)
        val message = clean(str(input, "message"), 120).ifEmpty { topic }
        if (message.isEmpty()) return null
        return AssistantAction.SmartAlert(
            check = check,
            topic = topic,
            condition = condition,
            from = start,
            until = maxOf(end, start),
            message = message,
            event = event,
            shareWith = clean(str(input, "share_with"), 80),
        )
    }

    private fun openInApp(input: JSONObject, now: LocalDateTime): AssistantAction? {
        val target = AppTarget.entries.firstOrNull { it.name.equals(str(input, "target").trim(), ignoreCase = true) } ?: return null
        val value = clean(str(input, "value"), 100)
        if ((target == AppTarget.NAVIGATE || target == AppTarget.PLACES) && value.isEmpty()) return null
        val atText = str(input, "at").trim()
        val at = if (atText.isEmpty()) null else LocalDateTime.parse(atText).withSecond(0).withNano(0)
        if (at != null && (!at.isAfter(now) || at.isAfter(now.plusDays(400)))) return null
        return AssistantAction.OpenInApp(target, value, at)
    }

    /** Texto de un campo; ausente o null, vacío (org.json devolvería la palabra «null»). */
    private fun str(o: JSONObject, key: String): String = if (o.isNull(key)) "" else o.optString(key)

    private fun category(value: String): AssistantCategory =
        AssistantCategory.entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) } ?: AssistantCategory.PERSONAL

    private fun parseTime(value: String): LocalTime? {
        val m = TIME.matchEntire(value.trim()) ?: return null
        return LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt())
    }

    private fun parseDate(value: String): LocalDate? =
        if (value.isBlank()) null else try {
            LocalDate.parse(value.trim())
        } catch (e: DateTimeException) {
            null
        }

    /** Una sola línea, sin espacios de más y con tope: el texto viene de un modelo (y de la web). */
    private fun clean(value: String, max: Int): String =
        value.replace(Regex("\\s+"), " ").trim().take(max)

    private fun lastIndexOfType(content: JSONArray, type: String): Int {
        var last = -1
        for (i in 0 until content.length()) {
            if (content.optJSONObject(i)?.optString("type") == type) last = i
        }
        return last
    }

    private fun collectCitations(citations: JSONArray?, into: MutableList<Source>) {
        if (citations == null) return
        for (i in 0 until citations.length()) {
            val c = citations.optJSONObject(i) ?: continue
            source(str(c, "title"), str(c, "url"))?.let { into.add(it) }
        }
    }

    private fun collectResults(results: JSONArray?, into: MutableList<Source>) {
        if (results == null) return
        for (i in 0 until results.length()) {
            val r = results.optJSONObject(i) ?: continue
            source(str(r, "title"), str(r, "url"))?.let { into.add(it) }
        }
    }

    /** Solo enlaces https y de tamaño razonable; sin título se enseña el dominio. */
    private fun source(title: String, url: String): Source? {
        val u = url.trim()
        if (!u.startsWith("https://") || u.length > 500 || u.any { it.isWhitespace() }) return null
        val host = u.removePrefix("https://").substringBefore('/').removePrefix("www.")
        if (host.isEmpty()) return null
        return Source(clean(title, 90).ifEmpty { host }, u)
    }

    private fun distinct(list: List<Source>): List<Source> = list.distinctBy { it.url }.take(MAX_SOURCES)
}
