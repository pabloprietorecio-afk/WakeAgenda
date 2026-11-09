package com.wakeagenda.app.weather

import com.wakeagenda.app.i18n.tr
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

/** Datos opcionales de la ficha de OpenStreetMap. */
data class OsmExtras(
    val openingHours: String = "", val phone: String = "", val terrace: Boolean = false, val takeaway: Boolean = false,
    val delivery: Boolean = false, val wheelchair: Boolean = false, val vegetarian: Boolean = false, val vegan: Boolean = false,
    val description: String = "",
)

/** Qué es un sitio sugerido. [fromWikipedia] indica si el texto viene de un artículo real. */
data class PlaceInfo(val text: String, val fromWikipedia: Boolean, val source: String = if (fromWikipedia) "Wikipedia" else "")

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
        val osm = if (wiki == null) withContext(Dispatchers.IO) { runCatching { fromOpenStreetMap(place) }.getOrNull() } else null
        val info = when {
            wiki != null -> PlaceInfo(wiki, true)
            osm != null -> PlaceInfo(osm, false, "OpenStreetMap")
            else -> PlaceInfo(generic(kind), false)
        }
        // Solo se guarda lo encontrado: un fallo de red no debe quedarse fijado.
        if (wiki != null || osm != null) cache[key] = info
        return info
    }

    private fun fromWikipedia(place: NearbyPlace): String? {
        val geo = getJson(
            "https://${com.wakeagenda.app.i18n.LanguageManager.currentOrDefault().tag}.wikipedia.org/w/api.php?action=query&list=geosearch&gscoord=${place.latitude}%7C${place.longitude}" +
                "&gsradius=1500&gslimit=15&format=json&formatversion=2",
        ) ?: return null
        val results = geo.optJSONObject("query")?.optJSONArray("geosearch") ?: return null
        val titles = (0 until results.length()).map { results.getJSONObject(it).optString("title") }
        val title = titles.firstOrNull { namesMatch(place.name, it) } ?: return null
        val page = getJson(
            "https://${com.wakeagenda.app.i18n.LanguageManager.currentOrDefault().tag}.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&exsentences=3" +
                "&redirects=1&format=json&formatversion=2&titles=${URLEncoder.encode(title, "UTF-8")}",
        ) ?: return null
        val extract = page.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0)?.optString("extract").orEmpty().trim()
        if (extract.length < 40) return null
        return if (extract.length <= MAX_CHARS) extract else extract.take(MAX_CHARS).substringBeforeLast(' ') + "…"
    }

    /** Ficha del sitio en OpenStreetMap (tipo, cocina, dirección con número, web): datos reales, sin inventar. */
    private fun fromOpenStreetMap(place: NearbyPlace): String? {
        val d = 0.003
        val box = "${place.longitude - d},${place.latitude + d},${place.longitude + d},${place.latitude - d}"
        val arr = getJsonArray(
            "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&bounded=1&addressdetails=1&extratags=1" +
                "&viewbox=$box&q=${URLEncoder.encode(place.name.substringBefore(" - "), "UTF-8")}",
        ) ?: return null
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (!namesMatch(place.name, o.optString("name"))) continue
            val addr = o.optJSONObject("address")
            val tags = o.optJSONObject("extratags")
            return describeOsm(
                name = place.name,
                type = o.optString("type"),
                cuisine = tags?.optString("cuisine").orEmpty(),
                road = addr?.optString("road").orEmpty(),
                houseNumber = addr?.optString("house_number").orEmpty(),
                town = listOf("city", "town", "village", "municipality").firstNotNullOfOrNull { addr?.optString(it)?.takeIf { v -> v.isNotBlank() } }.orEmpty(),
                website = tags?.optString("website").orEmpty(),
                extras = OsmExtras(
                    openingHours = tags?.optString("opening_hours").orEmpty(),
                    phone = (tags?.optString("phone").orEmpty().ifBlank { tags?.optString("contact:phone").orEmpty() }),
                    terrace = tags?.optString("outdoor_seating") == "yes",
                    takeaway = tags?.optString("takeaway") in setOf("yes", "only"),
                    delivery = tags?.optString("delivery") == "yes",
                    wheelchair = tags?.optString("wheelchair") == "yes",
                    vegetarian = tags?.optString("diet:vegetarian") in setOf("yes", "only"),
                    vegan = tags?.optString("diet:vegan") in setOf("yes", "only"),
                    description = tags?.optString("description:es").orEmpty().ifBlank { tags?.optString("description").orEmpty() },
                ),
            )
        }
        return null
    }

    private fun getJsonArray(url: String): org.json.JSONArray? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "WakeAgenda/${BuildConfig.VERSION_NAME} (Android)")
        }
        return try {
            if (c.responseCode !in 200..299) null else org.json.JSONArray(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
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

        private val osmTypes = mapOf(
            "cafe" to ("una cafetería" to true), "bar" to ("un bar" to false), "restaurant" to ("un restaurante" to false),
            "pub" to ("un pub" to false), "fast_food" to ("un local de comida rápida" to false), "ice_cream" to ("una heladería" to true),
            "bakery" to ("una panadería" to true), "pastry" to ("una pastelería" to true), "confectionery" to ("una tienda de dulces" to true),
            "cinema" to ("un cine" to false), "theatre" to ("un teatro" to false), "museum" to ("un museo" to false),
            "gallery" to ("una galería de arte" to true), "park" to ("un parque" to false), "garden" to ("un jardín" to false),
            "nature_reserve" to ("una reserva natural" to true), "hotel" to ("un hotel" to false), "hostel" to ("un hostal" to false),
            "guest_house" to ("una casa de huéspedes" to true), "spa" to ("un spa" to false), "bowling_alley" to ("una bolera" to true),
            "nightclub" to ("una discoteca" to true), "biergarten" to ("una cervecería con terraza" to true),
            "florist" to ("una floristería" to true), "gift" to ("una tienda de regalos" to true), "books" to ("una librería" to true),
        )

        private val cuisines = mapOf(
            "spanish" to "española", "regional" to "regional", "italian" to "italiana", "mediterranean" to "mediterránea",
            "japanese" to "japonesa", "chinese" to "china", "mexican" to "mexicana", "indian" to "india", "french" to "francesa",
            "american" to "americana", "asian" to "asiática", "tapas" to "de tapas", "burger" to "de hamburguesas", "pizza" to "de pizza",
            "sushi" to "de sushi", "vegetarian" to "vegetariana", "seafood" to "de mar", "steak_house" to "de carnes", "greek" to "griega",
        )

        private val osmTypesEn = mapOf(
            "cafe" to "a café", "bar" to "a bar", "restaurant" to "a restaurant", "pub" to "a pub",
            "fast_food" to "a fast-food place", "ice_cream" to "an ice-cream shop", "bakery" to "a bakery",
            "pastry" to "a pastry shop", "confectionery" to "a sweet shop", "cinema" to "a cinema",
            "theatre" to "a theatre", "museum" to "a museum", "gallery" to "an art gallery", "park" to "a park",
            "garden" to "a garden", "nature_reserve" to "a nature reserve", "hotel" to "a hotel", "hostel" to "a hostel",
            "guest_house" to "a guest house", "spa" to "a spa", "bowling_alley" to "a bowling alley",
            "nightclub" to "a nightclub", "biergarten" to "a beer garden", "florist" to "a florist",
            "gift" to "a gift shop", "books" to "a bookshop",
        )

        private fun describeOsmEn(name: String, type: String, cuisine: String, road: String, houseNumber: String, town: String, website: String, extras: OsmExtras): String? {
            val label = osmTypesEn[type] ?: return null
            val kind = cuisine.substringBefore(';').trim().replace('_', ' ')
            val kitchen = if (kind.isNotBlank()) " serving $kind cuisine" else ""
            val street = listOf(listOf(road, houseNumber).filter { it.isNotBlank() }.joinToString(" "), town).filter { it.isNotBlank() }.joinToString(", ")
            val where = if (street.isNotBlank()) ", located at $street" else ""
            val site = website.takeIf { it.startsWith("http") }?.let { "Website: ${it.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')}." }.orEmpty()
            val features = listOfNotNull(
                "a terrace".takeIf { extras.terrace }, "takeaway".takeIf { extras.takeaway },
                "home delivery".takeIf { extras.delivery }, "vegetarian options".takeIf { extras.vegetarian },
                "vegan options".takeIf { extras.vegan }, "wheelchair access".takeIf { extras.wheelchair },
            )
            val parts = mutableListOf("$name is $label$kitchen$where.")
            if (extras.description.length in 20..300) parts += extras.description.trim().let { if (it.endsWith(".")) it else "$it." }
            if (features.isNotEmpty()) parts += "It has ${features.joinToString(", ")}."
            if (extras.openingHours.isNotBlank()) parts += "Opening hours: ${extras.openingHours.replace("PH", "public holidays").replace("; ", " · ").trim().trimEnd('.')}."
            if (extras.phone.isNotBlank()) parts += "Phone: ${extras.phone}."
            if (site.isNotBlank()) parts += site
            return parts.joinToString(" ")
        }

        /** Horario de OpenStreetMap («Mo-Fr 08:00-20:00; Sa off») con los días en español. */
        fun spanishHours(raw: String): String {
            val days = mapOf("Mo" to "L", "Tu" to "M", "We" to "X", "Th" to "J", "Fr" to "V", "Sa" to "S", "Su" to "D", "PH" to "festivos", "off" to "cerrado")
            return raw.replace(Regex("\\b(Mo|Tu|We|Th|Fr|Sa|Su|PH|off)\\b")) { days[it.value] ?: it.value }
                .replace("; ", " · ").trim().trimEnd('.')
        }

        /** Frase con lo que dice OpenStreetMap del sitio; null si no se conoce ni su tipo. */
        fun describeOsm(name: String, type: String, cuisine: String, road: String, houseNumber: String, town: String, website: String, extras: OsmExtras = OsmExtras()): String? {
            val language = com.wakeagenda.app.i18n.LanguageManager.currentOrDefault()
            when (language) {
                com.wakeagenda.app.i18n.AppLanguage.EN -> return describeOsmEn(name, type, cuisine, road, houseNumber, town, website, extras)
                com.wakeagenda.app.i18n.AppLanguage.ES -> Unit
                else -> return OsmDescriptions.describe(language, name, type, cuisine, road, houseNumber, town, website, extras)
            }
            val (label, feminine) = osmTypes[type] ?: return null
            val kitchen = cuisines[cuisine.substringBefore(';').trim()]?.let { if (it.startsWith("de ")) " $it" else " de cocina $it" }.orEmpty()
            val street = listOf(listOf(road, houseNumber).filter { it.isNotBlank() }.joinToString(" "), town).filter { it.isNotBlank() }.joinToString(", ")
            val where = if (street.isNotBlank()) " ${if (feminine) "ubicada" else "ubicado"} en $street" else ""
            val site = website.takeIf { it.startsWith("http") }?.let { " Web: ${it.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')}." }.orEmpty()
            val features = listOfNotNull(
                "terraza".takeIf { extras.terrace }, "comida para llevar".takeIf { extras.takeaway },
                "reparto a domicilio".takeIf { extras.delivery }, "opciones vegetarianas".takeIf { extras.vegetarian },
                "opciones veganas".takeIf { extras.vegan }, "acceso para silla de ruedas".takeIf { extras.wheelchair },
            )
            val parts = mutableListOf("$name es $label$kitchen$where.")
            if (extras.description.length in 20..300) parts += extras.description.trim().let { if (it.endsWith(".")) it else "$it." }
            if (features.isNotEmpty()) parts += "Dispone de ${features.joinToString(", ")}."
            if (extras.openingHours.isNotBlank()) parts += "Horario: ${spanishHours(extras.openingHours)}."
            if (extras.phone.isNotBlank()) parts += "Teléfono: ${extras.phone}."
            if (site.isNotBlank()) parts += site.trim()
            return parts.joinToString(" ")
        }

        fun generic(kind: PlaceKind): String = tr(
            when (kind) {
                PlaceKind.CAFE -> "Un sitio para tomar un café o algo dulce con calma."
                PlaceKind.CULTURE -> "Un lugar de arte o historia para visitar y aprender algo nuevo."
                PlaceKind.NATURE -> "Una zona verde para pasear, respirar aire libre y desconectar."
                PlaceKind.RESTAURANT -> "Un restaurante cercano para comer o cenar fuera."
                PlaceKind.LEISURE -> "Un plan de ocio: cine, teatro o juegos para pasar un buen rato."
                PlaceKind.GETAWAY -> "Un alojamiento cercano, por si te apetece una escapada."
                PlaceKind.WELLNESS -> "Un lugar para relajarte y cuidarte."
                PlaceKind.GIFTS -> "Una tienda donde buscar un detalle especial."
                PlaceKind.NIGHTLIFE -> "Un local para tomar algo y salir de noche."
            } + " No tengo más datos de este sitio; pulsa «Google» para ver más información, fotos y opiniones.",
            when (kind) {
                PlaceKind.CAFE -> "A place to enjoy a coffee or something sweet at your own pace."
                PlaceKind.CULTURE -> "A place of art or history to visit and learn something new."
                PlaceKind.NATURE -> "A green space to stroll, breathe fresh air and unwind."
                PlaceKind.RESTAURANT -> "A nearby restaurant for a meal out."
                PlaceKind.LEISURE -> "A leisure plan: cinema, theatre or games for a good time."
                PlaceKind.GETAWAY -> "Nearby accommodation, in case you fancy a getaway."
                PlaceKind.WELLNESS -> "A place to relax and look after yourself."
                PlaceKind.GIFTS -> "A shop to find something special."
                PlaceKind.NIGHTLIFE -> "A venue for a drink and a night out."
            } + " I don't have more details about this place; tap “Google” for more information, photos and reviews.",
            when (kind) {
                PlaceKind.CAFE -> "Un endroit pour savourer un café ou une douceur, sans se presser."
                PlaceKind.CULTURE -> "Un lieu d’art ou d’histoire à visiter pour apprendre quelque chose de nouveau."
                PlaceKind.NATURE -> "Un espace vert pour se promener, respirer l’air frais et décompresser."
                PlaceKind.RESTAURANT -> "Un restaurant à proximité pour déjeuner ou dîner dehors."
                PlaceKind.LEISURE -> "Une sortie de loisirs : cinéma, théâtre ou jeux pour passer un bon moment."
                PlaceKind.GETAWAY -> "Un hébergement à proximité, si l’envie d’une escapade vous prend."
                PlaceKind.WELLNESS -> "Un endroit pour se détendre et prendre soin de soi."
                PlaceKind.GIFTS -> "Une boutique pour trouver un petit cadeau original."
                PlaceKind.NIGHTLIFE -> "Un lieu pour boire un verre et sortir le soir."
            } + " Je n’ai pas plus d’informations sur cet endroit ; appuie sur « Google » pour voir plus de détails, de photos et d’avis.",
            when (kind) {
                PlaceKind.CAFE -> "Ein Ort für einen Kaffee oder etwas Süßes in aller Ruhe."
                PlaceKind.CULTURE -> "Ein Ort voller Kunst oder Geschichte, an dem man etwas Neues lernt."
                PlaceKind.NATURE -> "Eine Grünfläche zum Spazieren, Durchatmen und Abschalten."
                PlaceKind.RESTAURANT -> "Ein Restaurant in der Nähe zum Essengehen."
                PlaceKind.LEISURE -> "Ein Freizeitplan: Kino, Theater oder Spiele für eine schöne Zeit."
                PlaceKind.GETAWAY -> "Eine Unterkunft in der Nähe, falls du Lust auf einen Kurztrip hast."
                PlaceKind.WELLNESS -> "Ein Ort zum Entspannen und Auftanken."
                PlaceKind.GIFTS -> "Ein Laden, in dem du etwas Besonderes findest."
                PlaceKind.NIGHTLIFE -> "Ein Lokal für einen Drink und einen Abend in der Stadt."
            } + " Zu diesem Ort habe ich keine weiteren Infos; tippe auf „Google“ für mehr Informationen, Fotos und Bewertungen.",
            when (kind) {
                PlaceKind.CAFE -> "Un posto dove gustare un caffè o qualcosa di dolce con calma."
                PlaceKind.CULTURE -> "Un luogo d’arte o di storia da visitare per imparare qualcosa di nuovo."
                PlaceKind.NATURE -> "Uno spazio verde per passeggiare, respirare aria aperta e staccare."
                PlaceKind.RESTAURANT -> "Un ristorante vicino per pranzare o cenare fuori."
                PlaceKind.LEISURE -> "Un’idea di svago: cinema, teatro o giochi per passare un bel momento."
                PlaceKind.GETAWAY -> "Un alloggio vicino, se ti va una breve fuga."
                PlaceKind.WELLNESS -> "Un posto per rilassarti e prenderti cura di te."
                PlaceKind.GIFTS -> "Un negozio dove trovare un pensiero speciale."
                PlaceKind.NIGHTLIFE -> "Un locale dove bere qualcosa e uscire la sera."
            } + " Non ho altre informazioni su questo posto; tocca «Google» per vedere più dettagli, foto e recensioni.",
            when (kind) {
                PlaceKind.CAFE -> "コーヒーや甘いものをゆっくり楽しめる場所。"
                PlaceKind.CULTURE -> "アートや歴史に触れ、新しいことを学べる場所。"
                PlaceKind.NATURE -> "散歩して新鮮な空気を吸い、くつろげる緑の空間。"
                PlaceKind.RESTAURANT -> "外食にぴったりの近くのレストラン。"
                PlaceKind.LEISURE -> "映画、演劇、ゲームなどで楽しめるレジャースポット。"
                PlaceKind.GETAWAY -> "小旅行をしたくなったときの近くの宿泊施設。"
                PlaceKind.WELLNESS -> "リラックスして自分をいたわれる場所。"
                PlaceKind.GIFTS -> "特別な贈り物を探せるお店。"
                PlaceKind.NIGHTLIFE -> "一杯飲んで夜を楽しめるお店。"
            } + "この場所についてこれ以上の情報はありません。「Google」をタップすると、詳しい情報や写真、レビューを見られます。",
        )
    }
}
