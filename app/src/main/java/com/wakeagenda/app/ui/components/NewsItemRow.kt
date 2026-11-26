package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.tr
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.morning.NewsItem

/** Un titular; si tiene enlace se puede pulsar para abrir la noticia en el navegador. */
@Composable
fun NewsItemRow(item: NewsItem, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    val context = LocalContext.current
    val url = item.url
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (highlighted) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) else Modifier)
            .then(
                if (url != null) Modifier.clickable {
                    // Abrir una noticia enseña a la app qué temas interesan (solo se guarda en el móvil).
                    item.topic?.let { com.wakeagenda.app.daily.InterestProfile.recordOpen(context, it) }
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                } else Modifier,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(
                item.text,
                style = if (item.summary != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            item.summary?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (item.summary != null) com.wakeagenda.app.daily.AiReportButton("news", "${item.text}\n${item.summary}")
        if (url != null) {
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = tr("Abrir la noticia", "Open the story", "Ouvrir l’article", "Artikel öffnen", "Apri la notizia", "記事を開く"),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 10.dp).size(22.dp),
            )
        }
    }
}
