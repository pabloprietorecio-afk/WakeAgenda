package com.wakeagenda.app.daily

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Lo que piensa el usuario de un tema: le interesa, le da igual o no quiere verlo. */
enum class TopicChoice { LIKED, NEUTRAL, MUTED }

/**
 * Gustos del usuario para ordenar las noticias del día. Todo se queda en el móvil: no se envía a ningún servidor.
 *  - Gustos declarados: los temas que marca en Ajustes ([TopicChoice]).
 *  - Gustos aprendidos: cada noticia que abre suma puntos a su tema; cada semana los puntos se reducen un poco para
 *    que los gustos puedan cambiar.
 */
object InterestProfile {
    private const val PREFS = "wakeagenda_interests"
    private const val KEY_DECAY_WEEK = "decay_week"
    private const val OPEN_POINTS = 2f
    private const val MAX_POINTS = 20f
    private const val WEEKLY_DECAY = 0.85f

    private val _choices = MutableStateFlow<Map<NewsTopic, TopicChoice>>(emptyMap())
    val choices: StateFlow<Map<NewsTopic, TopicChoice>> = _choices.asStateFlow()
    @Volatile private var loaded = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        val p = prefs(context)
        _choices.value = NewsTopic.entries.associateWith { topic ->
            runCatching { TopicChoice.valueOf(p.getString("choice_${topic.key}", null) ?: "NEUTRAL") }.getOrDefault(TopicChoice.NEUTRAL)
        }
        loaded = true
    }

    fun setChoice(context: Context, topic: NewsTopic, choice: TopicChoice) {
        load(context)
        prefs(context).edit().putString("choice_${topic.key}", choice.name).apply()
        _choices.value = _choices.value + (topic to choice)
    }

    fun choice(context: Context, topic: NewsTopic): TopicChoice {
        load(context)
        return _choices.value[topic] ?: TopicChoice.NEUTRAL
    }

    /** El usuario abrió una noticia de este tema. */
    fun recordOpen(context: Context, topic: NewsTopic) {
        val p = prefs(context)
        val now = p.getFloat("points_${topic.key}", 0f)
        p.edit().putFloat("points_${topic.key}", (now + OPEN_POINTS).coerceAtMost(MAX_POINTS)).apply()
    }

    fun points(context: Context): Map<NewsTopic, Float> {
        decayIfDue(context)
        val p = prefs(context)
        return NewsTopic.entries.associateWith { p.getFloat("points_${it.key}", 0f) }
    }

    private fun decayIfDue(context: Context) {
        val p = prefs(context)
        val week = System.currentTimeMillis() / (7L * 24 * 60 * 60 * 1000)
        val last = p.getLong(KEY_DECAY_WEEK, week)
        if (last == week) {
            if (!p.contains(KEY_DECAY_WEEK)) p.edit().putLong(KEY_DECAY_WEEK, week).apply()
            return
        }
        val factor = Math.pow(WEEKLY_DECAY.toDouble(), (week - last).coerceIn(1, 52).toDouble()).toFloat()
        val edit = p.edit().putLong(KEY_DECAY_WEEK, week)
        NewsTopic.entries.forEach { edit.putFloat("points_${it.key}", p.getFloat("points_${it.key}", 0f) * factor) }
        edit.apply()
    }

    fun rank(context: Context, news: List<DailyNews>, max: Int): List<DailyNews> {
        load(context)
        return InterestRanking.rank(news, _choices.value, points(context), max)
    }
}

/** Orden de las noticias según los gustos (función pura, con pruebas). */
object InterestRanking {
    private const val LIKED_BONUS = 6f
    /** El servidor pone primero lo más importante: cada puesto más abajo resta un poco. */
    private const val POSITION_COST = 0.5f
    /** Como mucho estas noticias del mismo tema, para que el resumen no sea monótono. */
    private const val MAX_PER_TOPIC = 3

    fun rank(
        news: List<DailyNews>,
        choices: Map<NewsTopic, TopicChoice>,
        points: Map<NewsTopic, Float>,
        max: Int,
    ): List<DailyNews> {
        val visible = news.filter { choices[it.topic] != TopicChoice.MUTED }
        // Si ha silenciado todo lo que hay hoy, mejor enseñar algo que nada.
        val pool = visible.ifEmpty { news }
        val scored = pool.mapIndexed { index, item ->
            val bonus = if (choices[item.topic] == TopicChoice.LIKED) LIKED_BONUS else 0f
            item to (bonus + (points[item.topic] ?: 0f) - index * POSITION_COST)
        }.sortedByDescending { it.second }
        val perTopic = HashMap<NewsTopic, Int>()
        val picked = mutableListOf<DailyNews>()
        for ((item, _) in scored) {
            val count = perTopic[item.topic] ?: 0
            if (count >= MAX_PER_TOPIC) continue
            perTopic[item.topic] = count + 1
            picked += item
            if (picked.size >= max) break
        }
        return picked
    }
}
