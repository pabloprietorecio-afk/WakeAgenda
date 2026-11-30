package com.wakeagenda.app.assistant

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.AiBadge
import com.wakeagenda.app.ui.components.AiPurple
import com.wakeagenda.app.ui.components.AiPurpleLight
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Ventana emergente sobre fondo semitransparente con el texto completo de un aviso del asistente (o del tiempo), sin
 * abrir la app: se toca la notificación, se lee y se cierra. Si el aviso creó un evento, lleva un botón para verlo; si
 * el usuario quería mandarlo a alguien, otro para compartirlo.
 */
@AndroidEntryPoint
class AiNoticeActivity : ComponentActivity() {

    @Inject lateinit var userPrefs: com.wakeagenda.app.data.prefs.UserPrefs

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        val i = intent
        val notice = Notice(
            title = i.getStringExtra(EXTRA_TITLE).orEmpty(),
            text = i.getStringExtra(EXTRA_TEXT).orEmpty(),
            shareText = i.getStringExtra(EXTRA_SHARE),
            shareLabel = i.getStringExtra(EXTRA_SHARE_LABEL),
            eventId = i.getLongExtra(EXTRA_EVENT, -1L),
            weather = i.getBooleanExtra(EXTRA_WEATHER, false),
        )
        val notificationId = i.getIntExtra(EXTRA_NOTIFICATION, -1)
        if (notificationId >= 0) getSystemService(NotificationManager::class.java)?.cancel(notificationId)
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            WakeAgendaTheme(darkTheme = mode.isDark(), themeMode = mode) {
                NoticeScreen(
                    notice,
                    onClose = { finish() },
                    onShare = { text ->
                        runCatching {
                            startActivity(
                                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), notice.shareLabel)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    onOpenEvent = {
                        startActivity(com.wakeagenda.app.agenda.openEventIntent(this, notice.eventId, 0L))
                        finish()
                    },
                )
            }
        }
    }

    data class Notice(
        val title: String,
        val text: String,
        val shareText: String?,
        val shareLabel: String?,
        val eventId: Long,
        val weather: Boolean,
    )

    companion object {
        private const val EXTRA_TITLE = "notice_title"
        private const val EXTRA_TEXT = "notice_text"
        private const val EXTRA_SHARE = "notice_share"
        private const val EXTRA_SHARE_LABEL = "notice_share_label"
        private const val EXTRA_EVENT = "notice_event"
        private const val EXTRA_NOTIFICATION = "notice_notification"
        private const val EXTRA_WEATHER = "notice_weather"

        fun intent(
            context: Context,
            title: String,
            text: String,
            notificationId: Int,
            shareText: String? = null,
            shareLabel: String? = null,
            eventId: Long? = null,
            weather: Boolean = false,
        ): Intent = Intent(context, AiNoticeActivity::class.java)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_TEXT, text)
            .putExtra(EXTRA_NOTIFICATION, notificationId)
            .putExtra(EXTRA_SHARE, shareText)
            .putExtra(EXTRA_SHARE_LABEL, shareLabel)
            .putExtra(EXTRA_EVENT, eventId ?: -1L)
            .putExtra(EXTRA_WEATHER, weather)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

@Composable
private fun NoticeScreen(
    notice: AiNoticeActivity.Notice,
    onClose: () -> Unit,
    onShare: (String) -> Unit,
    onOpenEvent: () -> Unit,
) {
    val none = remember { MutableInteractionSource() }
    val top = if (notice.weather) Color(0xFF5B9BFF) else AiPurpleLight
    val bottom = if (notice.weather) Color(0xFF2F7BF5) else AiPurple
    // Fondo semitransparente: tocar fuera de la tarjeta la cierra.
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = none, indication = null, onClick = onClose)
            .systemBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clickable(interactionSource = none, indication = null) { /* tocar dentro no cierra */ },
        ) {
            Column {
                Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(top, bottom))).padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (notice.weather) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                                Text("⛈", fontSize = 26.sp)
                            }
                        } else {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                                AiBadge(size = 42.dp)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            notice.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClose),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), tint = Color.White)
                        }
                    }
                }
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                ) {
                    Text(
                        notice.text,
                        style = MaterialTheme.typography.bodyLarge,
                        lineHeight = 25.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val share = notice.shareText
                    if (share != null) {
                        BigButton(
                            text = notice.shareLabel ?: tr("Compartir", "Share", "Partager", "Teilen", "Condividi", "共有"),
                            onClick = { onShare(share) },
                            icon = Icons.Rounded.Share,
                            style = ButtonStyle.Orange,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (notice.eventId >= 0) {
                        BigButton(
                            text = tr("Ver en la agenda", "View in calendar", "Voir dans l’agenda", "Im Kalender ansehen", "Vedi in agenda", "予定で見る"),
                            onClick = onOpenEvent,
                            icon = Icons.Rounded.CalendarMonth,
                            style = ButtonStyle.Blue,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BigButton(
                        text = tr("Entendido", "Got it", "Compris", "Verstanden", "Capito", "了解"),
                        onClick = onClose,
                        style = ButtonStyle.Soft,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
