package com.wakeagenda.app.daily

import com.wakeagenda.app.i18n.tr
import org.json.JSONObject
import java.time.LocalDate

/**
 * Lote diario que prepara el servidor (worker/src/daily.js, docs/IA_DIARIA.md): las noticias del día resumidas y
 * etiquetadas por tema, y preguntas de actualidad en el formato del banco de la alarma (alarm/BankLoader.kt).
 * Es el mismo para todos los usuarios de un idioma; la personalización se hace en el móvil ([InterestProfile]).
 */
data class DailyBatch(
    val language: String,
    val date: LocalDate,
    val news: List<DailyNews>,
    /** Líneas TSV del banco de preguntas (categoría CURRENT). */
    val questionLines: List<String>,
)

data class DailyNews(
    val title: String,
    val summary: String,
    val topic: NewsTopic,
    val source: String,
    val url: String,
)

/** Temas de las noticias. [key] es el que usa el servidor. */
enum class NewsTopic(val key: String, private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    POLITICS("politics", "Política", "Politics", "Politique", "Politik", "Politica", "政治"),
    WORLD("world", "Internacional", "World", "International", "Ausland", "Esteri", "国際"),
    ECONOMY("economy", "Economía", "Economy", "Économie", "Wirtschaft", "Economia", "経済"),
    SOCIETY("society", "Sociedad", "Society", "Société", "Gesellschaft", "Società", "社会"),
    SCIENCE_TECH("science_tech", "Ciencia y tecnología", "Science & tech", "Sciences et tech", "Wissenschaft & Technik", "Scienza e tecnologia", "科学・技術"),
    HEALTH("health", "Salud", "Health", "Santé", "Gesundheit", "Salute", "健康"),
    ENVIRONMENT("environment", "Medio ambiente", "Environment", "Environnement", "Umwelt", "Ambiente", "環境"),
    CULTURE("culture", "Cultura", "Culture", "Culture", "Kultur", "Cultura", "文化"),
    SPORTS("sports", "Deportes", "Sports", "Sport", "Sport", "Sport", "スポーツ"),
    ;

    val label: String get() = tr(es, en, fr, de, ita, ja)

    companion object {
        fun fromKey(key: String?): NewsTopic = entries.firstOrNull { it.key == key } ?: SOCIETY
    }
}

object DailyParser {
    /** Lee el JSON del servidor. Devuelve null si no es válido (nunca lanza). */
    fun parse(text: String): DailyBatch? = runCatching {
        val root = JSONObject(text)
        val date = LocalDate.parse(root.getString("date"))
        val newsArray = root.optJSONArray("news")
        val news = buildList {
            for (i in 0 until (newsArray?.length() ?: 0)) {
                val n = newsArray!!.optJSONObject(i) ?: continue
                val url = n.optString("url")
                val title = n.optString("title").trim()
                if (title.isEmpty() || !(url.startsWith("https://") || url.startsWith("http://"))) continue
                add(DailyNews(title, n.optString("summary").trim(), NewsTopic.fromKey(n.optString("topic")), n.optString("source").trim(), url))
            }
        }
        val questionsArray = root.optJSONArray("questions")
        val lines = buildList {
            for (i in 0 until (questionsArray?.length() ?: 0)) {
                val line = questionsArray!!.optJSONObject(i)?.optString("line").orEmpty()
                if (line.startsWith("CURRENT\t")) add(line)
            }
        }
        DailyBatch(root.optString("language"), date, news, lines)
    }.getOrNull()
}
