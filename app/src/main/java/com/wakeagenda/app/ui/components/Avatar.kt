package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.tr
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.ui.theme.Blue
import java.io.File

/** Imágenes de perfil prediseñadas (emojis) agrupadas por tema. */
object AvatarCatalog {
    val categories: List<Pair<String, List<String>>> get() = listOf(
        tr(
            "Personas",
            "People",
            "Personnes",
            "Personen",
            "Persone",
            "人物",
        ) to listOf("😀", "😎", "🤓", "🥳", "😇", "🤠", "🧑‍🚀", "🧑‍🍳", "🧑‍🎨", "🧑‍🔬", "🧑‍💻", "🦸", "🧙", "🥷", "👩‍⚕️", "👨‍🚒"),
        tr(
            "Animales",
            "Animals",
            "Animaux",
            "Tiere",
            "Animali",
            "動物",
        ) to listOf("🐶", "🐱", "🐼", "🦊", "🦁", "🐯", "🐸", "🐵", "🐧", "🦉", "🐢", "🐬", "🦄", "🐨", "🐰", "🐻"),
        tr("Paisajes", "Landscapes", "Paysages", "Landschaften", "Paesaggi", "風景") to listOf("🏔️", "🌅", "🌄", "🏝️", "🌋", "🌲", "🌸", "🌊", "🏜️", "🌌", "🌈", "🍂"),
        tr("Vehículos", "Vehicles", "Véhicules", "Fahrzeuge", "Veicoli", "乗り物") to listOf("🚗", "🏎️", "🚲", "🏍️", "🚀", "✈️", "⛵", "🚁", "🚂", "🛵", "🚜", "🚒"),
        tr("Deportes", "Sports", "Sports", "Sport", "Sport", "スポーツ") to listOf("⚽", "🏀", "🎾", "🏐", "🏈", "⚾", "🏓", "🥊", "⛳", "🏊", "🚴", "🧗"),
    )

    const val EMOJI_PREFIX = "emoji:"
    const val PHOTO_PREFIX = "photo:"
    fun emoji(e: String) = EMOJI_PREFIX + e
}

/** Foto de perfil elegida de la galería: se reduce y se guarda dentro de la app. */
object AvatarPhoto {
    private const val FILE_NAME = "avatar.jpg"
    private const val MAX_SIDE = 512

    fun file(context: Context) = File(context.filesDir, FILE_NAME)

    /** Devuelve true si se pudo guardar. */
    fun save(context: Context, uri: Uri): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > MAX_SIDE * 2 || bounds.outHeight / sample > MAX_SIDE * 2) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching false
        // Recorte cuadrado centrado para que quede bien en el círculo.
        val side = minOf(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, minOf(side, MAX_SIDE), minOf(side, MAX_SIDE), true)
        file(context).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        true
    }.getOrDefault(false)
}

/** Imagen de perfil redonda: foto, emoji o, si no hay nada elegido, el icono de persona. */
@Composable
fun Avatar(
    avatar: String,
    size: Dp,
    modifier: Modifier = Modifier,
    background: Color = Color.Transparent,
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        when {
            avatar.startsWith(AvatarCatalog.PHOTO_PREFIX) -> {
                val bitmap = remember(avatar) {
                    runCatching { BitmapFactory.decodeFile(AvatarPhoto.file(context).path) }.getOrNull()
                }
                if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), contentDescription = tr(
                        "Foto de perfil",
                        "Profile photo",
                        "Photo de profil",
                        "Profilbild",
                        "Foto del profilo",
                        "プロフィール写真",
                    ), contentScale = ContentScale.Crop, modifier = Modifier.size(size))
                } else {
                    Icon(Icons.Rounded.Person, contentDescription = tr(
                        "Perfil",
                        "Profile",
                        "Profil",
                        "Profil",
                        "Profilo",
                        "プロフィール",
                    ), tint = Blue, modifier = Modifier.size(size * 0.58f))
                }
            }
            avatar.startsWith(AvatarCatalog.EMOJI_PREFIX) ->
                Text(avatar.removePrefix(AvatarCatalog.EMOJI_PREFIX), fontSize = (size.value * 0.56f).sp)
            else -> Icon(Icons.Rounded.Person, contentDescription = tr(
                "Perfil",
                "Profile",
                "Profil",
                "Profil",
                "Profilo",
                "プロフィール",
            ), tint = Blue, modifier = Modifier.size(size * 0.58f))
        }
    }
}
