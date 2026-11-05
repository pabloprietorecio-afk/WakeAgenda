package com.wakeagenda.app.morning

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Radio y TV con la app minimizada o el móvil bloqueado. Es la sesión multimedia estándar de Android (Media3):
 * el sistema muestra el aviso con carátula, título y botones (reproducir/pausar y parar) arriba, en la pantalla de
 * bloqueo, en los ajustes rápidos, en los auriculares y en la «isla» de los móviles que la tienen. Media3 lo
 * mantiene en primer plano mientras suena. Lo que suena lo decide [PlaybackHub]; sin nada, el servicio se cierra.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null

    private val stopCommand = SessionCommand(ACTION_STOP, Bundle.EMPTY)

    private val callback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(stopCommand).build(),
                )
                .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_STOP) session.player.stop()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_wakeagenda) },
        )
        scope.launch {
            PlaybackHub.current.collect { player ->
                val current = session
                when {
                    player == null -> {
                        current?.let {
                            removeSession(it)
                            it.release()
                        }
                        session = null
                        stopSelf()
                    }
                    current == null -> {
                        val created = MediaSession.Builder(this@PlaybackService, player)
                            .setId("wakeagenda")
                            .setCallback(callback)
                            .setCustomLayout(listOf(stopButton()))
                            .apply { openApp()?.let { setSessionActivity(it) } }
                            .build()
                        session = created
                        addSession(created)
                    }
                    current.player !== player -> current.player = player
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        scope.cancel()
        // La sesión se libera; los reproductores son de la radio y de la tele, que los liberan ellas.
        session?.release()
        session = null
        super.onDestroy()
    }

    private fun stopButton(): CommandButton =
        CommandButton.Builder()
            .setDisplayName(tr("Parar", "Stop", "Arrêter", "Stopp", "Ferma"))
            .setIconResId(R.drawable.ic_media_stop)
            .setSessionCommand(stopCommand)
            .build()

    private fun openApp(): PendingIntent? =
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

    companion object {
        private const val ACTION_STOP = "com.wakeagenda.app.action.STOP_PLAYBACK"

        /** Arranca el servicio (con la app delante). Si Android no lo permite, suena igual, sin aviso. */
        fun start(context: Context) {
            runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
        }
    }
}
