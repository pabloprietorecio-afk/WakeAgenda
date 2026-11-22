package com.wakeagenda.app.podcast

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** «Mis pódcasts»: los marcados con la estrella, guardados en el móvil (salen arriba, antes que los destacados). */
@Singleton
class PodcastFavorites @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("wakeagenda_podcasts", Context.MODE_PRIVATE)
    private val _list = MutableStateFlow(read())
    val list: StateFlow<List<Podcast>> = _list

    fun isFavorite(podcast: Podcast): Boolean = _list.value.any { it.feedUrl == podcast.feedUrl }

    fun toggle(podcast: Podcast) {
        val now = _list.value
        val next = if (now.any { it.feedUrl == podcast.feedUrl }) now.filterNot { it.feedUrl == podcast.feedUrl } else listOf(podcast) + now
        _list.value = next
        write(next)
    }

    private fun read(): List<Podcast> = runCatching {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val feed = o.optString("feed").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Podcast(
                id = o.optLong("id"),
                title = o.optString("title"),
                author = o.optString("author"),
                artworkUrl = o.optString("art").takeIf { it.isNotBlank() },
                feedUrl = feed,
                genre = o.optString("genre").takeIf { it.isNotBlank() },
            )
        }
    }.getOrDefault(emptyList())

    private fun write(list: List<Podcast>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("title", p.title)
                    .put("author", p.author)
                    .put("art", p.artworkUrl.orEmpty())
                    .put("feed", p.feedUrl)
                    .put("genre", p.genre.orEmpty()),
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object {
        const val KEY = "favorites"
    }
}
