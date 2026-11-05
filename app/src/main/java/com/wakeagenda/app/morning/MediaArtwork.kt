package com.wakeagenda.app.morning

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.wakeagenda.app.scenery.SceneryRepository
import com.wakeagenda.app.ui.components.renderMediaArtwork
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.ByteArrayOutputStream
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/** Carátulas del aviso de radio y TV, en PNG, con el paisaje actual. Se guardan por paisaje, franja del día y tipo. */
@Singleton
class MediaArtwork @Inject constructor(private val scenery: SceneryRepository) {
    private val cache = HashMap<String, ByteArray>()

    @Synchronized
    fun png(tv: Boolean): ByteArray {
        val hour = LocalTime.now().hour
        val scene = scenery.scene.value
        // Mismos cortes que los colores del cielo: mañana, tarde, atardecer (desde las 19) y noche.
        val key = "${scene.scenery}:${scene.terrain}:${com.wakeagenda.app.ui.util.dayPeriodFor(hour)}:${hour >= 19}:$tv"
        return cache.getOrPut(key) {
            val bitmap = renderMediaArtwork(scene, tv, hour).asAndroidBitmap()
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun mediaArtwork(): MediaArtwork
    }

    companion object {
        /** Para quien no recibe inyección (el reproductor de la tele). */
        fun from(context: Context): MediaArtwork =
            EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).mediaArtwork()
    }
}
