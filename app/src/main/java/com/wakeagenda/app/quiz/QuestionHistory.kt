package com.wakeagenda.app.quiz

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Lógica pura del historial de preguntas vistas: qué se mostró y cuándo. */
object SeenQuestions {
    const val WINDOW_MILLIS = 7L * 24 * 60 * 60 * 1000

    /** Entradas «marca|enunciado». Devuelve los enunciados vistos dentro de la ventana. */
    fun recent(entries: Collection<String>, now: Long, window: Long = WINDOW_MILLIS): Set<String> =
        entries.mapNotNull { parse(it) }.filter { now - it.first < window }.map { it.second }.toSet()

    fun encode(text: String, now: Long): String = "$now|$text"

    /** Descarta las entradas caducadas para que el almacenamiento no crezca sin límite. */
    fun prune(entries: Collection<String>, now: Long, window: Long = WINDOW_MILLIS): Set<String> =
        entries.filter { e -> parse(e)?.let { now - it.first < window } == true }.toSet()

    private fun parse(entry: String): Pair<Long, String>? {
        val i = entry.indexOf('|')
        if (i <= 0) return null
        val ts = entry.substring(0, i).toLongOrNull() ?: return null
        return ts to entry.substring(i + 1)
    }
}

/** Guarda las preguntas mostradas (alarma y Trivial) para no repetirlas en al menos una semana. */
@Singleton
class QuestionHistory @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("wakeagenda_question_history", Context.MODE_PRIVATE)

    @Synchronized
    fun recentTexts(now: Long = System.currentTimeMillis()): Set<String> =
        SeenQuestions.recent(prefs.getStringSet(KEY, emptySet()).orEmpty(), now)

    @Synchronized
    fun markSeen(text: String, now: Long = System.currentTimeMillis()) {
        val current = prefs.getStringSet(KEY, emptySet()).orEmpty()
        val updated = SeenQuestions.prune(current, now) + SeenQuestions.encode(text, now)
        prefs.edit().putStringSet(KEY, updated).apply()
    }

    private companion object {
        const val KEY = "seen"
    }
}
