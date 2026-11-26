package com.wakeagenda.app.daily

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * «Reportar» contenido hecho con IA (lo exige la política de contenido generado por IA de Google Play): se manda al
 * servidor (POST /reportar) el texto señalado y de dónde sale, sin nada que identifique al usuario. Se revisan en
 * Cloudflare (almacén KV «wakeagenda-diario», claves report:…).
 */
object AiReport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val available: Boolean get() = BuildConfig.AI_ENDPOINT.isNotBlank()

    fun send(context: Context, kind: String, content: String) {
        Toast.makeText(
            context.applicationContext,
            tr("Gracias. Lo revisaremos.", "Thanks. We’ll review it.", "Merci. Nous allons vérifier.", "Danke. Wir prüfen das.", "Grazie. Lo controlleremo.", "ありがとうございます。確認します。"),
            Toast.LENGTH_SHORT,
        ).show()
        if (!available) return
        val body = JSONObject()
            .put("kind", kind)
            .put("content", content.take(1500))
            .put("language", LanguageManager.currentOrDefault().tag)
            .toString()
        scope.launch {
            runCatching {
                val c = (URL("${BuildConfig.AI_ENDPOINT.trim().trimEnd('/')}/reportar").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    setRequestProperty("content-type", "application/json")
                }
                try {
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    c.responseCode
                } finally {
                    c.disconnect()
                }
            }
        }
    }
}

/** Botón pequeño de bandera para reportar un contenido hecho con IA. */
@Composable
fun AiReportButton(kind: String, content: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    IconButton(onClick = { AiReport.send(context, kind, content) }, modifier = modifier.size(40.dp)) {
        Icon(
            Icons.Rounded.Flag,
            contentDescription = tr(
                "Reportar contenido inapropiado",
                "Report inappropriate content",
                "Signaler un contenu inapproprié",
                "Unangemessene Inhalte melden",
                "Segnala contenuto inappropriato",
                "不適切な内容を報告",
            ),
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp),
        )
    }
}
