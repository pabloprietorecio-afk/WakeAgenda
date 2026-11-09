package com.wakeagenda.app.tv

import com.wakeagenda.app.i18n.tr
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Un canal con una o más emisiones (m3u8 https) para probar en orden.
 * Si no hay emisión directa pero su web oficial sí la ofrece (etiqueta EXTA de TDTChannels, p. ej. los
 * canales de Mediaset), [urls] va vacío y el canal se muestra abriendo esa [web] dentro de la app.
 */
data class TvChannel(val name: String, val web: String?, val urls: List<String>) {
    val webOnly: Boolean get() = urls.isEmpty() && web != null
}

/** Grupo de canales (Generalistas, Informativos, Deportivos…). [international]: de la parte internacional (Premium). */
data class TvAmbit(val name: String, val channels: List<TvChannel>, val international: Boolean = false)

sealed interface TvChannelsResult {
    data class Ready(val ambits: List<TvAmbit>) : TvChannelsResult
    data class Error(val detail: String = "") : TvChannelsResult
}

/** Lectura (pura y comprobable) de la lista de canales de TDTChannels: países → ámbitos → canales → opciones. */
object TvChannelsParser {
    /** Nombre del bloque internacional en la lista («International»). */
    private fun isInternational(name: String) = name.startsWith("Internacional", ignoreCase = true) || name.startsWith("International", ignoreCase = true)

    private fun isSpain(name: String) = name.startsWith("Spa", ignoreCase = true) || name.startsWith("Espa", ignoreCase = true)

    /**
     * Primero los canales de España («Spain»; si no, el primer país que no sea el bloque internacional) y, detrás,
     * los del bloque internacional (Europa, América, Asia… marcados como [TvAmbit.international]).
     */
    fun parse(text: String): List<TvAmbit> {
        val countries = JSONObject(text).optJSONArray("countries") ?: return emptyList()
        val all = (0 until countries.length()).mapNotNull { countries.optJSONObject(it) }
        val spain = all.firstOrNull { isSpain(it.optString("name")) } ?: all.firstOrNull { !isInternational(it.optString("name")) }
        val result = ArrayList<TvAmbit>()
        if (spain != null) result += parseCountry(spain, international = false)
        all.filter { it !== spain && isInternational(it.optString("name")) }.forEach { result += parseCountry(it, international = true) }
        return result
    }

    private fun parseCountry(country: JSONObject, international: Boolean): List<TvAmbit> {
        val ambits = country.optJSONArray("ambits") ?: return emptyList()
        val result = ArrayList<TvAmbit>()
        for (i in 0 until ambits.length()) {
            val ambit = ambits.optJSONObject(i) ?: continue
            val channels = ambit.optJSONArray("channels") ?: continue
            val list = ArrayList<TvChannel>()
            for (j in 0 until channels.length()) {
                val ch = channels.optJSONObject(j) ?: continue
                val name = ch.optString("name").trim()
                if (name.isEmpty()) continue
                val options = ch.optJSONArray("options")
                val urls = ArrayList<String>()
                if (options != null) {
                    for (k in 0 until options.length()) {
                        val o = options.optJSONObject(k) ?: continue
                        val url = o.optString("url")
                        if (o.optString("format").equals("m3u8", ignoreCase = true) && url.startsWith("https://")) urls += url
                    }
                }
                val web = ch.optString("web").ifBlank { null }?.takeIf { it.startsWith("https://") }
                val extra = ch.optJSONArray("extra_info")
                val viaWeb = (0 until (extra?.length() ?: 0)).any { extra?.optString(it) == "EXTA" }
                when {
                    urls.isNotEmpty() -> list += TvChannel(name, ch.optString("web").ifBlank { null }, urls.distinct())
                    // Sin emisión directa pero con su web oficial como vía (EXTA): se abrirá la web.
                    viaWeb && web != null -> list += TvChannel(name, web, emptyList())
                    // Si no, no hay nada que reproducir y el canal no se muestra.
                }
            }
            if (list.isNotEmpty()) result += TvAmbit(ambit.optString("name").trim().ifEmpty { tr(
                "Canales",
                "Channels",
                "Chaînes",
                "Sender",
                "Canali",
                "チャンネル",
            ) }, list, international)
        }
        return result
    }
}

/** Descarga la lista de canales de TV de TDTChannels (se guarda 30 min en memoria). */
@Singleton
class TvChannelsService @Inject constructor() {
    private var cached: Pair<Long, List<TvAmbit>>? = null

    suspend fun load(now: Long = System.currentTimeMillis()): TvChannelsResult = withContext(Dispatchers.IO) {
        cached?.let { (at, list) -> if (now - at < 30 * 60_000L) return@withContext TvChannelsResult.Ready(list) }
        try {
            val c = (URL(LIST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "WakeAgenda/1.0 (Android)")
            }
            try {
                if (c.responseCode !in 200..299) return@withContext TvChannelsResult.Error("HTTP ${c.responseCode}")
                val ambits = TvChannelsParser.parse(c.inputStream.bufferedReader().use { it.readText() })
                if (ambits.isEmpty()) return@withContext TvChannelsResult.Error()
                cached = now to ambits
                TvChannelsResult.Ready(ambits)
            } finally {
                c.disconnect()
            }
        } catch (e: Exception) {
            TvChannelsResult.Error(e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: ""))
        }
    }

    companion object {
        const val LIST_URL = "https://www.tdtchannels.com/lists/tv.json"
    }
}
