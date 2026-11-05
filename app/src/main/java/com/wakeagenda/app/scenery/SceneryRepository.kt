package com.wakeagenda.app.scenery

import android.content.Context
import com.wakeagenda.app.data.prefs.HomePlace
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.ui.components.SkyKind
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** El tiempo de ahora en «Mi ciudad» (lo actualiza Inicio) para que el paisaje de todas las pestañas lo refleje. */
@Singleton
class SkyNow @Inject constructor() {
    /** Cielo y si hace viento. */
    val state = MutableStateFlow(SkyKind.CLEAR to false)
}

/**
 * Paisaje de fondo. Por defecto «Automático»: el más adecuado para «Mi ciudad» según su población y su terreno
 * (datos de assets/scenery, sin conexión y sin enviar la ubicación a nadie). En Ajustes se puede fijar otro a mano.
 */
@Singleton
class SceneryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    userPrefs: UserPrefs,
) {
    private val prefs = context.getSharedPreferences("wakeagenda_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Paisaje elegido a mano; null = automático. */
    private val _manual = MutableStateFlow(readManual())
    val manual: StateFlow<Scenery?> = _manual.asStateFlow()

    /** Paisaje detectado para «Mi ciudad»; null si no hay ciudad o aún no se ha calculado. */
    private val _detected = MutableStateFlow(readCachedDetected())
    val detected: StateFlow<SceneSpec?> = _detected.asStateFlow()

    /** Lo que se dibuja. */
    val scene: StateFlow<SceneSpec> = combine(_manual, _detected) { manual, detected ->
        if (manual != null) SceneSpec.manual(manual, detected?.terrain) else detected ?: SceneSpec.DEFAULT
    }.stateIn(scope, SharingStarted.Eagerly, currentScene())

    private var places: PlaceIndex? = null
    private var terrain: TerrainGrid? = null

    init {
        scope.launch {
            userPrefs.homePlace.collectLatest { home -> _detected.value = home?.let { detect(it) } }
        }
    }

    fun setManual(scenery: Scenery?) {
        prefs.edit().apply {
            if (scenery == null) remove(KEY_MANUAL) else putString(KEY_MANUAL, scenery.name)
        }.apply()
        _manual.value = scenery
    }

    private fun currentScene(): SceneSpec {
        val manual = _manual.value
        val detected = _detected.value
        return if (manual != null) SceneSpec.manual(manual, detected?.terrain) else detected ?: SceneSpec.DEFAULT
    }

    private suspend fun detect(home: HomePlace): SceneSpec? = withContext(Dispatchers.IO) {
        val key = cacheKey(home)
        if (prefs.getString(KEY_DETECTED_FOR, null) == key) readCachedDetected()?.let { return@withContext it }
        val result = runCatching {
            val p = places ?: PlaceIndex.parse(context.assets.open("scenery/places.bin").use { it.readBytes() }).also { places = it }
            val t = terrain ?: TerrainGrid.parse(context.assets.open("scenery/terrain.bin").use { it.readBytes() }).also { terrain = it }
            SceneryClassifier.classify(home.latitude, home.longitude, p, t.terrainAt(home.latitude, home.longitude))
        }.getOrNull() ?: return@withContext null
        prefs.edit()
            .putString(KEY_DETECTED_FOR, key)
            .putString(KEY_DETECTED, "${result.scenery.name}:${result.terrain.name}")
            .apply()
        // Ya no hacen falta en memoria: se vuelven a leer solo si cambia la ciudad.
        places = null
        terrain = null
        result
    }

    private fun readManual(): Scenery? =
        prefs.getString(KEY_MANUAL, null)?.let { runCatching { Scenery.valueOf(it) }.getOrNull() }

    private fun readCachedDetected(): SceneSpec? {
        val raw = prefs.getString(KEY_DETECTED, null) ?: return null
        val (s, t) = raw.split(':').takeIf { it.size == 2 } ?: return null
        return runCatching { SceneSpec(Scenery.valueOf(s), Terrain.valueOf(t)) }.getOrNull()
    }

    private fun cacheKey(home: HomePlace): String =
        "v$DATA_VERSION:" + String.format(java.util.Locale.US, "%.3f,%.3f", home.latitude, home.longitude)

    private companion object {
        const val KEY_MANUAL = "scenery_manual"
        const val KEY_DETECTED = "scenery_detected"
        const val KEY_DETECTED_FOR = "scenery_detected_for"

        /** Súbelo si cambian los datos o las reglas, para que se vuelva a calcular. */
        const val DATA_VERSION = 1
    }
}
