package com.wakeagenda.app.weather

import com.wakeagenda.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import javax.inject.Inject
import javax.inject.Singleton

/** Qué es un sitio sugerido. [fromWikipedia] indica si el texto viene de un artículo real. */
data class PlaceInfo(val text: String, val fromWikipedia: Boolean)

/**
 * Descripción de un lugar sugerido. Busca en Wikipedia (es) un artículo cuyo punto esté cerca del sitio
 * y cuyo título coincida con su nombre; si no hay ninguno fiable, devuelve una frase genérica del tipo de
 * plan, sin inventar nada del sitio concreto.
 */
@Singleton
class PlaceInfoService @Inject constructor() {

    private val cache = HashMap<String, PlaceInfo>()

    suspend fun describe(place: NearbyPlace, kind: PlaceKind): PlaceInfo {
        val key = "${place.name}|${place.latitude}|${place.longitude}"
        cache[key]?.let { return it }
        val wiki = withContext(Dispatchers.IO) { runCatching { fromWikipedia(place) }.getOrNull() }
        val info = wiki?.let { PlaceInfo(it, true) } ?: PlaceInfo(generic(kind), false)
        // Solo se guarda lo encontrado: un fallo de red no debe quedarse fijado.
        if (wiki != null) cache[key] = info
        return info
    }

    private fun fromWikipedia(place: NearbyPlace): String? {
        val geo = getJson(
            "https://es.wikipedia.org/w/api.php?action=query&list=geosearch&gscoord=${place.latitude}%7C${place.longitude}" +
                "&gsradius=1500&gslimit=15&format=json&formatversion=2",
        ) ?: return null
        val results = geo.optJSONObject("query")?.optJSONArray("geosearch") ?: return null
        val titles = (0 until results.length()).map { results.getJSONObject(it).optString("title") }
        val title = titles.firstOrNull { namesMatch(place.name, it) } ?: return null
        val page = getJson(
            "https://es.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&exsentences=3" +
                "&redirects=1&format=json&formatversion=2&titles=${URLEncoder.encode(title, "UTF-8")}",
        ) ?: return null
        val extract = page.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0)?.optString("extract").orEmpty().trim()
        if (extract.length < 40) return null
        return if (extract.length <= MAX_CHARS) extract else extract.take(MAX_CHARS).substringBeforeLast(' ') + "…"
    }

    private fun getJson(url: String): JSONObject? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "WakeAgenda/${BuildConfig.VERSION_NAME} (Android)")
        }
        return try {
            if (c.responseCode !in 200..299) null else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private const val MAX_CHARS = 420

        private val generic = setOf(
            "de", "del", "la", "las", "el", "los", "y", "en", "al", "a", "parque", "museo", "restaurante", "cafeteria",
            "cafe", "bar", "cine", "cines", "hotel", "teatro", "bolera", "spa", "pasteleria", "floristeria", "avenida", "calle",
        )

        private fun normalize(s: String): String =
            Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

        private fun significantTokens(name: String): Set<String> =
            normalize(name.substringBefore(" - ").substringBefore(" – ").substringBefore(" ("))
                .split(Regex("[^a-z0-9]+")).filter { it.length >= 2 && it !in generic }.toSet()

        /**
         * ¿El título del artículo es este sitio? Todas las palabras distintivas del nombre (sin «parque»,
         * «de»…) deben aparecer en el título, o al revés. Nunca coincide si solo quedan palabras genéricas.
         */
        fun namesMatch(placeName: String, articleTitle: String): Boolean {
            val a = significantTokens(placeName)
            val b = significantTokens(articleTitle)
            if (a.isEmpty() || b.isEmpty()) return false
            return b.containsAll(a) || a.containsAll(b)
        }

        fun generic(kind: PlaceKind): String = when (kind) {
            PlaceKind.CAFE -> "Un sitio para tomar un café o algo dulce con calma."
            PlaceKind.CULTURE -> "Un lugar de arte o historia para visitar y aprender algo nuevo."
            PlaceKind.NATURE -> "Una zona verde para pasear, respirar aire libre y desconectar."
            PlaceKind.RESTAURANT -> "Un restaurante cercano para comer o cenar fuera."
            PlaceKind.LEISURE -> "Un plan de ocio: cine, teatro o juegos para pasar un buen rato."
            PlaceKind.GETAWAY -> "Un alojamiento cercano, por si te apetece una escapada."
            PlaceKind.WELLNESS -> "Un lugar para relajarte y cuidarte."
            PlaceKind.GIFTS -> "Una tienda donde buscar un detalle especial."
            PlaceKind.NIGHTLIFE -> "Un local para tomar algo y salir de noche."
        } + " No tengo más datos de este sitio; ábrelo en el mapa para ver fotos y opiniones."
    }
}
