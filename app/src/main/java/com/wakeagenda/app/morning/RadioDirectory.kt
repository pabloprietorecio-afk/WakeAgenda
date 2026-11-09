package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Emisoras de cualquier otro país (Premium): las más escuchadas de ese país en el directorio comunitario Radio Browser
 * (radio-browser.info), el mismo que la app usa de respaldo. Solo emisiones https que el directorio da por buenas.
 * Se guardan en memoria mientras la app está abierta.
 */
object RadioDirectory {
    private const val LIMIT = 120
    private val SERVERS = listOf(
        "https://de1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )
    private val cache = HashMap<String, List<RadioStation>>()

    /** Nombre del país en el idioma de la app («Portugal», «Reino Unido»…). */
    fun countryName(code: String): String =
        Locale("", code.uppercase(Locale.ROOT)).getDisplayCountry(appLocale()).ifBlank { code.uppercase(Locale.ROOT) }

    /** Las emisoras más escuchadas de [countryCode]; lista vacía si no hay conexión o el directorio no responde. */
    suspend fun topStations(countryCode: String): List<RadioStation> {
        val code = countryCode.uppercase(Locale.ROOT)
        synchronized(cache) { cache[code] }?.let { return it }
        val found = withContext(Dispatchers.IO) {
            val path = "/json/stations/search?countrycode=${URLEncoder.encode(code, "UTF-8")}" +
                "&hidebroken=true&order=clickcount&reverse=true&limit=$LIMIT"
            for (server in SERVERS) {
                try {
                    val conn = URL(server + path).openConnection() as HttpURLConnection
                    conn.connectTimeout = 8_000
                    conn.readTimeout = 10_000
                    conn.setRequestProperty("User-Agent", "WakeAgenda/1.0")
                    if (conn.responseCode != 200) continue
                    return@withContext parse(conn.inputStream.bufferedReader().use { it.readText() }, code)
                } catch (_: Exception) {
                    // se prueba el siguiente servidor
                }
            }
            emptyList()
        }
        if (found.isNotEmpty()) synchronized(cache) { cache[code] = found }
        return found
    }

    /** Lectura (pura y comprobable) de la respuesta del directorio. */
    fun parse(json: String, countryCode: String): List<RadioStation> {
        val arr = JSONArray(json)
        val out = ArrayList<RadioStation>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim().replace(Regex("\\s+"), " ")
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
            if (name.isEmpty() || !url.startsWith("https://") || o.optInt("lastcheckok", 0) != 1) continue
            // Una sola vez cada emisora (el directorio repite nombres con emisiones distintas).
            val key = name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
            if (key.isEmpty() || !seen.add(key)) continue
            val tags = o.optString("tags").split(',').map { it.trim() }.filter { it.isNotEmpty() && it.length <= 20 }
            out += RadioStation(
                name = name,
                tagline = tags.take(2).joinToString(" · ") { t -> t.replaceFirstChar { it.titlecase(appLocale()) } }
                    .ifEmpty { tr("Emisora de ", "Station from ", "Station de ", "Sender aus ", "Emittente da ", "放送地域：") + countryName(countryCode) },
                url = o.optString("homepage").trim(),
                search = name,
                kind = kindOf(tags),
                country = countryCode,
                streams = listOf(url),
                directory = false,
            )
        }
        return out
    }

    private fun kindOf(tags: List<String>): RadioKind {
        val t = tags.joinToString(" ").lowercase(Locale.ROOT)
        return when {
            "news" in t || "noticias" in t || "nachrichten" in t || "info" in t -> RadioKind.News
            "talk" in t -> RadioKind.Talk
            "sport" in t || "football" in t || "futbol" in t -> RadioKind.Sports
            "classical" in t || "klassik" in t || "clasica" in t -> RadioKind.Classical
            "public" in t -> RadioKind.Public
            else -> RadioKind.Music
        }
    }
}
