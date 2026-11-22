package com.wakeagenda.app.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Caché en memoria de imágenes de internet (carátulas), ya reducidas. */
private object RemoteImageCache {
    val cache = object : LruCache<String, ImageBitmap>(80) {}

    suspend fun load(url: String, maxPx: Int): ImageBitmap? {
        val key = "$maxPx:$url"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                var current = com.wakeagenda.app.podcast.PodcastUrls.secure(url)
                var bytes: ByteArray? = null
                for (i in 0 until 5) {
                    val conn = URL(current).openConnection() as HttpURLConnection
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 8_000
                    conn.readTimeout = 10_000
                    conn.setRequestProperty("User-Agent", "WakeAgenda/1.0")
                    try {
                        val code = conn.responseCode
                        if (code in 300..399) {
                            current = com.wakeagenda.app.podcast.PodcastUrls.secure(URL(URL(current), conn.getHeaderField("Location") ?: break).toString())
                            continue
                        }
                        if (code == 200) bytes = conn.inputStream.use { it.readBytes() }
                    } finally {
                        conn.disconnect()
                    }
                    break
                }
                val data = bytes ?: return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
                BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }?.also { cache.put(key, it) }
    }
}

/**
 * Imagen de internet (p. ej. la carátula de un pódcast) en un hueco de [size] con forma [shape]. Mientras llega, o si
 * no hay, se ve [placeholder] sobre [background].
 */
@Composable
fun RemoteImage(
    url: String?,
    size: Dp,
    shape: Shape,
    background: Color,
    placeholder: ImageVector,
    placeholderTint: Color,
    modifier: Modifier = Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = with(density) { size.roundToPx() }.coerceIn(48, 600)
    val image by produceState<ImageBitmap?>(url?.let { RemoteImageCache.cache.get("$px:$it") }, url, px) {
        if (url != null && value == null) value = RemoteImageCache.load(url, px)
    }
    Box(modifier.size(size).clip(shape).background(background), contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Icon(placeholder, contentDescription = null, tint = placeholderTint, modifier = Modifier.size(size * 0.5f))
        }
    }
}
