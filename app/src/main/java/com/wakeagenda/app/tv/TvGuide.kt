package com.wakeagenda.app.tv

import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Un programa o película de la parrilla. Las horas son segundos desde 1970 (UTC). */
data class TvProgram(
    val channel: String,
    val startSec: Long,
    val endSec: Long,
    val title: String,
    val description: String,
    val genre: String?,
)

sealed interface TvResult {
    data class Success(val picks: List<TvProgram>) : TvResult
    data object Empty : TvResult
    data class NetworkError(val detail: String = "") : TvResult
}

/** Elección (pura y comprobable) de qué ver hoy a partir de la parrilla completa. */
object TvSelection {

    /** Canales nacionales de la parrilla de TDTChannels (id en el fichero → nombre para mostrar). */
    val channels: Map<String, String> = mapOf(
        "La1.TV" to "La 1",
        "La2.TV" to "La 2",
        "Cuatro.TV" to "Cuatro",
        "Telecinco.TV" to "Telecinco",
        "FDF.TV" to "FDF",
        "Energy.TV" to "Energy",
        "Divinity.TV" to "Divinity",
        "Bemad.TV" to "Be Mad",
        "DMax.TV" to "DMAX",
        "13.TV" to "13 TV",
    )

    private val goodGenres = mapOf("FILM" to 4, "SERIES" to 3, "DOCUMENTARY" to 3, "CULTURE" to 2, "ENTERTAINMENT" to 2, "MUSIC" to 1)
    private val skipGenres = setOf("NEWS", "KIDS", "SPORTS")
    private val skipWords = listOf(
        "telediario", "noticias", "informativo", "teletienda", "shopping", "meteo", "el tiempo", "sorteo", "loteria",
        "programa de venta", "publicidad", "cierre", "carta de ajuste", "debate", "actualidad",
    )

    /** Lee el JSON de TDTChannels: lista de canales `{name, events:[{hi, hf, t, d, g}]}`. Solo guarda los canales de [channels]. */
    fun parse(json: String): List<TvProgram> {
        val result = mutableListOf<TvProgram>()
        val root = JSONArray(json)
        for (i in 0 until root.length()) {
            val channel = root.optJSONObject(i) ?: continue
            val id = channel.optString("name")
            val label = channels[id] ?: continue
            val events = channel.optJSONArray("events") ?: continue
            for (j in 0 until events.length()) {
                val e = events.optJSONObject(j) ?: continue
                val title = e.optString("t").trim()
                val start = e.optLong("hi", 0L)
                val end = e.optLong("hf", 0L)
                if (title.isEmpty() || start <= 0L || end <= start) continue
                val genre = e.optString("g", "").ifBlank { null }
                result += TvProgram(label, start, end, title, e.optString("d", "").trim(), genre)
            }
        }
        return result
    }

    private fun plain(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /**
     * Qué ver hoy: de ahora hasta las 3:00 de la madrugada siguiente. Gana lo que más suele apetecer
     * (películas, series, documentales) y lo emitido en horario de máxima audiencia; se descartan
     * informativos, infantiles, deportes, teletienda y programas que ya empezaron hace más de 20 minutos.
     */
    fun pick(programs: List<TvProgram>, nowSec: Long, zone: ZoneId, max: Int = 10): List<TvProgram> {
        val today = LocalDate.ofInstant(Instant.ofEpochSecond(nowSec), zone)
        val limit = today.plusDays(1).atTime(3, 0).atZone(zone).toEpochSecond()
        val scored = programs.mapNotNull { p ->
            if (p.endSec <= nowSec || p.startSec >= limit) return@mapNotNull null
            if (nowSec - p.startSec > 20 * 60) return@mapNotNull null
            if (p.endSec - p.startSec < 20 * 60) return@mapNotNull null
            if (p.genre in skipGenres) return@mapNotNull null
            val text = plain(p.title + " " + p.description.take(80))
            if (skipWords.any { it in text }) return@mapNotNull null
            val hour = Instant.ofEpochSecond(p.startSec).atZone(zone).hour
            val primeTime = hour in 20..23 || hour == 0
            var score = goodGenres[p.genre] ?: if (p.genre == null && primeTime) 1 else return@mapNotNull null
            score += when (hour) {
                in 21..22 -> 3
                20, 23, 0 -> 2
                else -> 0
            }
            p to score
        }
        return scored
            .sortedWith(compareByDescending<Pair<TvProgram, Int>> { it.second }.thenBy { it.first.startSec })
            .map { it.first }
            .distinctBy { plain(it.title) }
            .take(max)
    }

    fun genreLabel(genre: String?): String = when (genre) {
        "FILM" -> tr("Película", "Film", "Film", "Film", "Film", "映画")
        "SERIES" -> tr("Serie", "Series", "Série", "Serie", "Serie", "ドラマ")
        "DOCUMENTARY" -> tr("Documental", "Documentary", "Documentaire", "Dokumentarfilm", "Documentario", "ドキュメンタリー")
        "MUSIC" -> tr("Música", "Music", "Musique", "Musik", "Musica", "音楽")
        "CULTURE" -> tr("Cultura", "Culture", "Culture", "Kultur", "Cultura", "文化")
        else -> tr("Programa", "Show", "Émission", "Sendung", "Programma", "バラエティ")
    }
}

/** Parrilla de TV de hoy. Fuente: TDTChannels (guía en JSON, se renueva varias veces al día). */
@Singleton
class TvGuideService @Inject constructor() {
    private var cached: Pair<Long, List<TvProgram>>? = null

    suspend fun suggestions(nowSec: Long = System.currentTimeMillis() / 1000, zone: ZoneId = ZoneId.systemDefault()): TvResult =
        withContext(Dispatchers.IO) {
            val programs = try {
                load(nowSec)
            } catch (e: Exception) {
                return@withContext TvResult.NetworkError(e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: ""))
            }
            val picks = TvSelection.pick(programs, nowSec, zone)
            if (picks.isEmpty()) TvResult.Empty else TvResult.Success(picks)
        }

    private fun load(nowSec: Long): List<TvProgram> {
        cached?.let { (at, list) -> if (nowSec - at < 15 * 60) return list }
        val c = (URL(GUIDE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "WakeAgenda/1.0 (Android)")
        }
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val text = c.inputStream.bufferedReader().use { it.readText() }
            val list = TvSelection.parse(text)
            cached = nowSec to list
            return list
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val GUIDE_URL = "https://www.tdtchannels.com/epg/TV.json"
    }
}
