package com.wakeagenda.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.morning.NewsResult
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.NewsItemRow
import com.wakeagenda.app.ui.components.SoftCard

/** Titulares de portada de tu zona; [result] null mientras se descargan. */
@Composable
fun NewsDialog(result: NewsResult?, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Noticias", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                when (result) {
                    null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is NewsResult.Unavailable -> Text(result.message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    is NewsResult.Headlines -> Column(
                        Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        result.items.forEach { NewsItemRow(it) }
                        Text(
                            "Toca una noticia para abrirla en el navegador.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                BigButton("Cerrar", onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}
