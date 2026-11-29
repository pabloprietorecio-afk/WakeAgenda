package com.wakeagenda.app.ui.podcast

import android.app.DownloadManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.podcast.DownloadStatus
import com.wakeagenda.app.podcast.EpisodeDownload
import com.wakeagenda.app.podcast.PodcastCountries
import com.wakeagenda.app.podcast.PodcastFiles
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.RemoteImage
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.appSwitchColors

// ───────────────────────────── Países ─────────────────────────────

/**
 * Fila de banderas para ver los pódcasts más escuchados de cada país (España, Italia, Alemania…), sea cual sea el
 * idioma de la app. La última, «Más países ▾», abre la lista completa por zonas.
 */
@Composable
internal fun CountryRow(home: String, selected: String, onPick: (String) -> Unit, onMore: () -> Unit) {
    val codes = remember(home, selected) { PodcastCountries.quickList(home, selected) }
    val locale = appLocale()
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        val i = codes.indexOf(selected.lowercase())
        if (i > 0) listState.animateScrollToItem((i - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(codes, key = { it }) { code ->
            CountryChip(
                flag = PodcastCountries.flag(code),
                label = PodcastCountries.name(code, locale),
                selected = code == selected.lowercase(),
                onClick = { onPick(code) },
            )
        }
        item(key = "more") {
            Surface(
                onClick = onMore,
                shape = RoundedCornerShape(22.dp),
                color = PodcastPurple.copy(alpha = 0.10f),
                contentColor = PodcastPurple,
            ) {
                Row(Modifier.height(44.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tr("Más países", "More countries", "Plus de pays", "Weitere Länder", "Altri paesi", "その他の国"),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    // Abre un desplegable: lo indica la flecha.
                    Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun CountryChip(flag: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (selected) PodcastPurple else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(Modifier.height(44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(flag, fontSize = 20.sp)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium), maxLines = 1)
        }
    }
}

/** Todos los países, por zonas y en orden alfabético del idioma de la app. */
@Composable
internal fun CountryPickerDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val locale = appLocale()
    val collator = remember(locale) { java.text.Collator.getInstance(locale) }
    val groups = remember(locale) {
        PodcastCountries.byRegion.map { (region, codes) ->
            region to codes.sortedWith(compareBy(collator) { PodcastCountries.name(it, locale) })
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(top = 18.dp, start = 18.dp, end = 10.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr("Pódcasts por país", "Podcasts by country", "Podcasts par pays", "Podcasts nach Land", "Podcast per paese", "国別のポッドキャスト"),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"))
                    }
                }
                Text(
                    tr(
                        "Lo más escuchado en cada país, en el idioma que sea.",
                        "The most listened to in each country, whatever the language.",
                        "Les plus écoutés de chaque pays, quelle que soit la langue.",
                        "Das Meistgehörte jedes Landes, egal in welcher Sprache.",
                        "I più ascoltati di ogni paese, in qualsiasi lingua.",
                        "各国で人気の番組（言語は問いません）。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp, bottom = 8.dp),
                )
                LazyColumn(Modifier.heightIn(max = 520.dp)) {
                    groups.forEach { (region, codes) ->
                        item(key = "h" + region.name) {
                            Text(
                                regionName(region),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = PodcastPurple,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp),
                            )
                        }
                        items(codes, key = { it }) { code ->
                            val isSel = code == selected.lowercase()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSel) PodcastPurple.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { onPick(code) }
                                    .height(52.dp)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(PodcastCountries.flag(code), fontSize = 26.sp)
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    PodcastCountries.name(code, locale),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSel) Icon(Icons.Rounded.Check, contentDescription = null, tint = PodcastPurple)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun regionName(region: PodcastCountries.Region): String = when (region) {
    PodcastCountries.Region.Europe -> tr("Europa", "Europe", "Europe", "Europa", "Europa", "ヨーロッパ")
    PodcastCountries.Region.America -> tr("América", "Americas", "Amériques", "Amerika", "America", "アメリカ大陸")
    PodcastCountries.Region.AsiaPacific -> tr("Asia y Oceanía", "Asia & Oceania", "Asie et Océanie", "Asien und Ozeanien", "Asia e Oceania", "アジア・オセアニア")
    PodcastCountries.Region.AfricaMiddleEast -> tr("África y Oriente Medio", "Africa & Middle East", "Afrique et Moyen-Orient", "Afrika und Naher Osten", "Africa e Medio Oriente", "アフリカ・中東")
}

// ───────────────────────────── Descargas ─────────────────────────────

private fun decimalComma(): Boolean = LanguageManager.currentOrDefault() in setOf(AppLanguage.ES, AppLanguage.FR, AppLanguage.DE, AppLanguage.IT)

private fun sizeText(bytes: Long) = PodcastFiles.sizeText(bytes, decimalComma())

/** «Descargando 45 %», «Esperando Wi-Fi», «Descargado · 48 MB», «No se pudo descargar: sin espacio». */
internal fun downloadStatusText(d: EpisodeDownload): String = when (d.status) {
    DownloadStatus.Queued -> tr("En cola para descargar", "Queued for download", "En attente de téléchargement", "Download wartet", "In coda per il download", "ダウンロード待ち")
    DownloadStatus.WaitingWifi -> tr("Esperando Wi-Fi para descargar", "Waiting for Wi-Fi to download", "En attente du Wi-Fi", "Wartet auf WLAN", "In attesa del Wi-Fi", "Wi-Fi 接続待ち")
    DownloadStatus.Running -> {
        val pct = d.progress?.let { " ${(it * 100).toInt()} %" }.orEmpty()
        tr("Descargando$pct", "Downloading$pct", "Téléchargement$pct", "Wird geladen$pct", "Download$pct", "ダウンロード中$pct")
    }
    DownloadStatus.Done -> {
        val size = d.bytesTotal.takeIf { it > 0 }?.let { " · " + sizeText(it) }.orEmpty()
        tr("Descargado$size", "Downloaded$size", "Téléchargé$size", "Heruntergeladen$size", "Scaricato$size", "ダウンロード済み$size")
    }
    DownloadStatus.Failed -> when (d.error) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> tr(
            "No se pudo descargar: no hay espacio en el móvil",
            "Couldn't download: not enough storage",
            "Échec : espace insuffisant",
            "Fehlgeschlagen: zu wenig Speicher",
            "Download non riuscito: spazio insufficiente",
            "ダウンロード失敗：空き容量が不足しています",
        )
        else -> tr(
            "No se pudo descargar. Toca para reintentar",
            "Couldn't download. Tap to try again",
            "Échec du téléchargement. Touchez pour réessayer",
            "Download fehlgeschlagen. Tippen zum Wiederholen",
            "Download non riuscito. Tocca per riprovare",
            "ダウンロードに失敗しました。タップして再試行",
        )
    }
}

/**
 * Botón de descarga de un episodio: ⬇ descargar · anillo con el progreso (tocar = cancelar) · ✓ descargado
 * (tocar = borrar, con confirmación) · ↻ reintentar si falló.
 */
@Composable
internal fun DownloadButton(download: EpisodeDownload?, onClick: () -> Unit) {
    val (bg, desc) = when {
        download == null -> PodcastPurple.copy(alpha = 0.12f) to tr("Descargar en el móvil", "Download to phone", "Télécharger sur le téléphone", "Aufs Handy laden", "Scarica sul telefono", "端末にダウンロード")
        download.status == DownloadStatus.Done -> PodcastPurple.copy(alpha = 0.18f) to tr("Descargado. Tocar para borrar", "Downloaded. Tap to delete", "Téléchargé. Touchez pour supprimer", "Heruntergeladen. Tippen zum Löschen", "Scaricato. Tocca per eliminare", "ダウンロード済み。タップで削除")
        download.status == DownloadStatus.Failed -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f) to tr("Reintentar la descarga", "Retry download", "Réessayer le téléchargement", "Download wiederholen", "Riprova il download", "ダウンロードを再試行")
        else -> Color.Transparent to tr("Cancelar la descarga", "Cancel download", "Annuler le téléchargement", "Download abbrechen", "Annulla il download", "ダウンロードをキャンセル")
    }
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(bg).clickable(onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            download == null -> Icon(Icons.Rounded.Download, contentDescription = desc, tint = PodcastPurple, modifier = Modifier.size(24.dp))
            download.status == DownloadStatus.Done -> Icon(Icons.Rounded.DownloadDone, contentDescription = desc, tint = PodcastPurple, modifier = Modifier.size(24.dp))
            download.status == DownloadStatus.Failed -> Icon(Icons.Rounded.Refresh, contentDescription = desc, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
            else -> {
                val p = download.progress
                if (p != null && download.status == DownloadStatus.Running) {
                    CircularProgressIndicator(
                        progress = { p },
                        color = PodcastPurple,
                        trackColor = PodcastPurple.copy(alpha = 0.15f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp),
                    )
                } else {
                    CircularProgressIndicator(color = PodcastPurple.copy(alpha = 0.6f), strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                }
                Icon(
                    if (download.status == DownloadStatus.WaitingWifi) Icons.Rounded.Wifi else Icons.Rounded.Close,
                    contentDescription = desc,
                    tint = PodcastPurple,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Cabecera de «Descargados»: cuántos y cuánto ocupan, y el interruptor «Solo con Wi-Fi». */
@Composable
internal fun DownloadsHeader(count: Int, bytes: Long, wifiOnly: Boolean, onWifiOnly: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                tr("Descargados", "Downloaded", "Téléchargés", "Heruntergeladen", "Scaricati", "ダウンロード済み"),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (count > 0) {
                Spacer(Modifier.width(8.dp))
                val episodes = tr(
                    if (count == 1) "1 episodio" else "$count episodios",
                    if (count == 1) "1 episode" else "$count episodes",
                    if (count == 1) "1 épisode" else "$count épisodes",
                    if (count == 1) "1 Folge" else "$count Folgen",
                    if (count == 1) "1 episodio" else "$count episodi",
                    "${count} 件",
                )
                Text(
                    "$episodes · ${sizeText(bytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onWifiOnly(!wifiOnly) }.padding(vertical = 2.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Wifi, contentDescription = null, tint = PodcastPurple, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                tr("Descargar solo con Wi-Fi", "Download on Wi-Fi only", "Télécharger uniquement en Wi-Fi", "Nur über WLAN laden", "Scarica solo con Wi-Fi", "Wi-Fi 接続時のみダウンロード"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = wifiOnly, onCheckedChange = onWifiOnly, colors = appSwitchColors(PodcastPurple))
        }
    }
}

/** Un episodio descargado en la lista principal: suena sin conexión aunque no se abra su pódcast. */
@Composable
internal fun DownloadRow(item: EpisodeDownload, playingNow: Boolean, startedMs: Long, onPlay: () -> Unit, onAction: () -> Unit) {
    val ready = item.status == DownloadStatus.Done
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = ready, onClick = onPlay)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteImage(
            url = item.episode.imageUrl ?: item.podcast.artworkUrl,
            size = 52.dp,
            shape = RoundedCornerShape(12.dp),
            background = PodcastPurple.copy(alpha = 0.14f),
            placeholder = Icons.Rounded.Headphones,
            placeholderTint = PodcastPurple,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.episode.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                item.podcast.title.takeIf { it.isNotBlank() },
                item.episode.durationSeconds?.let { durationText(it * 1000L) },
                startedMs.takeIf { it > 0 }?.let {
                    tr("a medias", "in progress", "en cours", "angefangen", "in corso", "途中")
                },
            ).joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!ready) {
                Text(
                    downloadStatusText(item),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (item.status == DownloadStatus.Failed) MaterialTheme.colorScheme.error else PodcastPurple,
                    maxLines = 1,
                )
            }
        }
        if (ready) {
            IconButton(onClick = onAction, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = tr("Borrar la descarga", "Delete download", "Supprimer le téléchargement", "Download löschen", "Elimina il download", "ダウンロードを削除"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(Brush.linearGradient(listOf(PodcastPurple, PodcastPurpleDeep))).clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playingNow) tr("Pausar", "Pause", "Pause", "Pause", "Pausa", "一時停止") else tr("Escuchar", "Play", "Écouter", "Abspielen", "Ascolta", "再生"),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        } else {
            DownloadButton(item, onAction)
        }
    }
}

/** «¿Borrar la descarga?»: el episodio deja de estar en el móvil, pero se puede seguir escuchando con conexión. */
@Composable
internal fun DeleteDownloadDialog(item: EpisodeDownload, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tr("¿Borrar la descarga?", "Delete the download?", "Supprimer le téléchargement ?", "Download löschen?", "Eliminare il download?", "ダウンロードを削除しますか？"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val t = item.episode.title
                Text(
                    tr(
                        "«$t» dejará de ocupar espacio en el móvil. Podrás seguir escuchándolo con conexión.",
                        "“$t” will be removed from your phone. You can still stream it when you're online.",
                        "« $t » sera retiré du téléphone. Vous pourrez toujours l’écouter en ligne.",
                        "„$t“ wird vom Handy entfernt. Online kannst du es weiter hören.",
                        "«$t» verrà rimosso dal telefono. Potrai ancora ascoltarlo online.",
                        "「$t」を端末から削除します。オンラインでは引き続き聴けます。",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BigButton(
                    text = tr("Borrar", "Delete", "Supprimer", "Löschen", "Elimina", "削除"),
                    onClick = onConfirm,
                    icon = Icons.Rounded.DeleteOutline,
                    style = ButtonStyle.Danger,
                    modifier = Modifier.fillMaxWidth(),
                )
                BigButton(
                    text = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"),
                    onClick = onDismiss,
                    style = ButtonStyle.Soft,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
