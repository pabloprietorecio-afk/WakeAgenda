package com.wakeagenda.app.tutor

import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.weather.PlaceInfoService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Ficha del tutor: qué o quién es el tema de la pregunta, con el texto de Wikipedia (es) tal cual, sin reescribir. */
data class TutorInfo(
    val title: String,
    /** Descripción corta de Wikipedia («político español», «novela de Miguel de Cervantes»…). */
    val description: String,
    val extract: String,
    val url: String,
    /** true si la ficha explica la respuesta correcta y no el tema de la pregunta (solo se enseña tras responder). */
    val aboutAnswer: Boolean,
)

sealed interface TutorResult {
    data class Found(val info: TutorInfo) : TutorResult
    /** Se buscó pero no hay un artículo fiable para este tema. */
    data object NotFound : TutorResult
    /** No se pudo consultar Wikipedia (sin conexión). */
    data object Offline : TutorResult
    /** La ficha parte de la respuesta y aún no ha respondido: se le pide responder antes para no chafar la pregunta. */
    data object AnswerFirst : TutorResult
}

/** Un posible tema que explicar, por orden de fiabilidad. */
data class TopicCandidate(val title: String, val aboutAnswer: Boolean)

object TutorTopics {

    // También las comillas japonesas: 「…」 y 『…』 (títulos de obras).
    private val quoted = Regex("«([^»]{2,80})»|“([^”]{2,80})”|„([^“”]{2,80})[“”]|「([^」]{1,80})」|『([^』]{1,80})』")

    /**
     * Temas posibles de una pregunta, del más fiable al menos:
     * 1. el tema indicado en el banco (artículo de Wikipedia exacto);
     * 2. los títulos entre «comillas» del enunciado (libros, cuadros, películas…);
     * 3. la respuesta correcta, si parece un nombre propio (se marca [TopicCandidate.aboutAnswer]).
     * Cálculo, lógica y lengua no tienen tema: no hay nada que explicar.
     */
    fun candidates(q: Question): List<TopicCandidate> {
        if (q.category == QuestionCategory.MATH || q.category == QuestionCategory.LOGIC || q.category == QuestionCategory.LANGUAGE) {
            return emptyList()
        }
        val out = LinkedHashMap<String, TopicCandidate>()
        q.topic?.takeIf { it.isNotBlank() }?.let { out[it.lowercase()] = TopicCandidate(it.trim(), false) }
        quoted.findAll(q.text).forEach { m ->
            val t = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty().trim()
            if (t.isNotEmpty()) out.putIfAbsent(t.lowercase(), TopicCandidate(t, false))
        }
        val answerKey = q.options.getOrNull(q.correctIndex).orEmpty().trim().lowercase()
        properNouns(q.text).forEach { if (it.lowercase() != answerKey) out.putIfAbsent(it.lowercase(), TopicCandidate(it, false)) }
        val answer = q.options.getOrNull(q.correctIndex).orEmpty().trim()
        if (looksLikeEntity(answer)) out.putIfAbsent(answer.lowercase(), TopicCandidate(answer, true))
        return out.values.toList()
    }

    private val connectors = setOf("de", "del", "la", "las", "los", "el", "y", "of", "the", "and", "von", "van", "da", "di", "du", "des", "le", "les", "della", "delle", "dei", "der", "die", "das")

    /**
     * Nombres propios del enunciado («Arabia Saudí», «Segunda Guerra Mundial»): secuencias de palabras con mayúscula que no
     * abren frase ni están entre comillas. Si no existe artículo con ese nombre el tutor no inventa nada (NotFound).
     */
    fun properNouns(text: String): List<String> {
        val clean = quoted.replace(text, " ")
        val out = LinkedHashSet<String>()
        val current = ArrayList<String>()
        var pendingConnectors = ArrayList<String>()
        fun flush() {
            if (current.isNotEmpty()) {
                val name = current.joinToString(" ")
                if (name.count { it.isLetter() } >= 3 && current.size <= 5) out += name
            }
            current.clear(); pendingConnectors = ArrayList()
        }
        var atStart = true
        for (raw in clean.split(Regex("\\s+"))) {
            val word = raw.trim { !it.isLetterOrDigit() }
            if (word.isEmpty()) { flush(); continue }
            val isFirst = atStart
            atStart = raw.endsWith("?") || raw.endsWith("!") || (raw.endsWith(".") && word.length > 3)
            if (word[0].isUpperCase() && !isFirst) {
                if (current.isNotEmpty()) current.addAll(pendingConnectors)
                pendingConnectors = ArrayList()
                current.add(word)
            } else if (current.isNotEmpty() && word.lowercase() in connectors) {
                pendingConnectors.add(word)
            } else {
                flush()
            }
            if (raw.last() in ",;:.?!") flush()
        }
        flush()
        return out.toList()
    }

    /** ¿Hay algo que explicar sin revelar la respuesta? */
    fun hasSpoilerFreeTopic(q: Question): Boolean = candidates(q).any { !it.aboutAnswer }

    /** Nombre propio probable: empieza por mayúscula, tiene letras y no es una cifra, año o frase larga. */
    fun looksLikeEntity(answer: String): Boolean {
        // En japonés no hay mayúsculas: vale un nombre corto en kanji o katakana que no sea una cifra.
        if (answer.any { isJapanese(it) }) return answer.length in 2..30 && answer.none { it.isDigit() }
        if (answer.length !in 3..60) return false
        if (!answer[0].isUpperCase()) return false
        if (answer.count { it.isLetter() } < 3) return false
        if (answer.split(' ').size > 6) return false
        return true
    }

    private fun isJapanese(c: Char): Boolean =
        c in '\u3040'..'\u30FF' || c in '\u4E00'..'\u9FFF' || c in '\u3400'..'\u4DBF'
}

/**
 * Consulta Wikipedia (es) por la API REST oficial. Nunca inventa: si no hay un artículo cuyo título coincida con el
 * tema, devuelve [TutorResult.NotFound]. Las fichas encontradas se guardan en memoria durante la sesión.
 */
object TutorService {

    private val cache = HashMap<String, TutorInfo>()

    /** Servidor de Wikipedia de cada idioma de la app. */
    fun host(language: AppLanguage): String = "${language.tag}.wikipedia.org"

    suspend fun explain(q: Question, answered: Boolean): TutorResult {
        val host = host(LanguageManager.currentOrDefault())
        val candidates = TutorTopics.candidates(q).filter { answered || !it.aboutAnswer }
        if (candidates.isEmpty()) {
            return if (TutorTopics.candidates(q).isNotEmpty()) TutorResult.AnswerFirst else TutorResult.NotFound
        }
        var failed = false
        for (c in candidates) {
            cache["$host:${c.title}"]?.let {
                if (!answered && revealsAnswer(it, q.options.getOrNull(q.correctIndex).orEmpty())) return TutorResult.AnswerFirst
                return TutorResult.Found(it.copy(aboutAnswer = c.aboutAnswer))
            }
            val info = withContext(Dispatchers.IO) {
                try {
                    lookup(c, host)
                } catch (_: java.io.IOException) {
                    failed = true
                    null
                } catch (_: org.json.JSONException) {
                    null
                }
            }
            if (info != null) {
                cache["$host:${c.title}"] = info
                // Si la ficha delata la respuesta (p. ej. la biografía dice el año que se pregunta) se guarda para después.
                if (!answered && revealsAnswer(info, q.options.getOrNull(q.correctIndex).orEmpty())) return TutorResult.AnswerFirst
                return TutorResult.Found(info)
            }
        }
        return if (failed) TutorResult.Offline else TutorResult.NotFound
    }

    private fun lookup(c: TopicCandidate, host: String): TutorInfo? {
        summary(host, c.title, c.aboutAnswer)?.let { return it }
        // El título exacto no existe o es una página de desambiguación: se busca y se acepta solo un artículo con ese nombre.
        val results = search(host, c.title)
        for (title in results) {
            if (!PlaceInfoService.namesMatch(c.title, title)) continue
            summary(host, title, c.aboutAnswer)?.let { return it }
        }
        return null
    }

    private fun summary(host: String, title: String, aboutAnswer: Boolean): TutorInfo? {
        val path = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
        val body = get("https://$host/api/rest_v1/page/summary/$path?redirect=true") ?: return null
        return parseSummary(body, aboutAnswer, host)
    }

    private fun search(host: String, query: String): List<String> {
        val body = get(
            "https://$host/w/api.php?action=query&list=search&srlimit=5&format=json&formatversion=2" +
                "&srsearch=${URLEncoder.encode(query, "UTF-8")}",
        ) ?: return emptyList()
        return parseSearch(body)
    }

    /** null = 404 (no existe); las demás respuestas erróneas lanzan IOException para distinguir «sin red» de «sin artículo». */
    private fun get(url: String): String? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "WakeAgenda/${BuildConfig.VERSION_NAME} (Android)")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            when (c.responseCode) {
                in 200..299 -> c.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                else -> throw java.io.IOException("HTTP ${c.responseCode}")
            }
        } finally {
            c.disconnect()
        }
    }

    // --- Funciones puras (probadas sin red) -------------------------------------------------

    /**
     * ¿La ficha contiene la respuesta correcta? Las respuestas de menos de 3 caracteres («3», «Na») no se comprueban:
     * aparecerían por casualidad en cualquier texto y la ficha nunca se podría abrir.
     */
    fun revealsAnswer(info: TutorInfo, answer: String): Boolean {
        val a = norm(answer)
        if (a.length < 3) return false
        val text = norm(info.title + " " + info.description + " " + info.extract)
        return Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(a) + "(?![\\p{L}\\p{N}])").containsMatchIn(text)
    }

    private fun norm(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private const val MAX_CHARS = 700

    /** Resumen REST de Wikipedia → ficha. Descarta desambiguaciones y artículos sin texto. */
    fun parseSummary(json: String, aboutAnswer: Boolean = false, host: String = "es.wikipedia.org"): TutorInfo? {
        val o = JSONObject(json)
        if (o.optString("type") == "disambiguation") return null
        val extract = o.optString("extract").trim()
        if (extract.length < 30) return null
        val title = o.optString("title").trim().ifEmpty { return null }
        val url = o.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page").orEmpty()
            .ifEmpty { "https://$host/wiki/" + URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20") }
        return TutorInfo(title, o.optString("description").trim(), shorten(extract), url, aboutAnswer)
    }

    /** Títulos de los resultados de una búsqueda de Wikipedia. */
    fun parseSearch(json: String): List<String> {
        val arr = JSONObject(json).optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("title")?.takeIf { t -> t.isNotBlank() } }
    }

    /** Recorta en el último punto antes del límite para no dejar frases cortadas. */
    fun shorten(text: String, max: Int = MAX_CHARS): String {
        if (text.length <= max) return text
        val cut = text.take(max)
        val dot = cut.lastIndexOf(". ")
        return if (dot >= max / 2) cut.take(dot + 1) else cut.substringBeforeLast(' ') + "…"
    }
}
