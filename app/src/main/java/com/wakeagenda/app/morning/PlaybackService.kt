package com.wakeagenda.app.morning

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.wakeagenda.app.R
import com.wakeagenda.app.ads.PremiumManager
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.tr
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Radio y TV con la app minimizada o el móvil bloqueado. Es la sesión multimedia estándar de Android (Media3):
 * el sistema muestra el aviso con carátula, título y botones (reproducir/pausar y parar) arriba, en la pantalla de
 * bloqueo, en los ajustes rápidos, en los auriculares y en la «isla» de los móviles que la tienen. Media3 lo
 * mantiene en primer plano mientras suena. Lo que suena lo decide [PlaybackHub]; sin nada, el servicio se cierra.
 *
 * Es también la biblioteca que explora Android Auto (solo la radio: favoritas, las de tu país y, con Premium, las
 * internacionales). La sesión existe siempre mientras el servicio vive, aunque no suene nada, porque el coche explora
 * antes de poner una emisora; sin emisión no hay aviso. Si nadie la tiene enlazada, el servicio se cierra.
 */
@AndroidEntryPoint
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    @Inject lateinit var radio: RadioPlayer
    @Inject lateinit var prefs: UserPrefs
    @Inject lateinit var premium: PremiumManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null

    private val stopCommand = SessionCommand(ACTION_STOP, Bundle.EMPTY)

    private val callback = object : MediaLibrarySession.Callback {
        // Los de biblioteca (raíz, carpetas, suscribirse) también: sin ellos Media3 rechaza al coche al pedir la raíz
        // y Android Auto se queda con la pantalla en negro al abrir la app (los mandos de abajo sí funcionan, porque
        // usan la sesión y no la biblioteca).
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(stopCommand).build(),
                )
                .build()

        // ▶ sin ninguna emisora puesta (p. ej. el coche, los auriculares o el sistema al reanudar): la que se ofrece.
        // La radio la sintoniza al recibirla (ver [LivePlayer]).
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val station = offeredStation()
                ?: return Futures.immediateFailedFuture(UnsupportedOperationException("Sin emisora que reanudar"))
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(listOf(stationItem(station)), 0, 0L))
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_STOP) session.player.stop()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folder(RadioLibrary.ROOT_ID, "WakeAgenda"), params))

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val item = RadioLibrary.stationName(mediaId)
                ?.let { name -> radio.findStation(name)?.takeIf { RadioLibrary.isAllowed(it, premium.isPremium.value) } }
                ?.let(::stationItem)
                ?: folderTitle(mediaId)?.let { folder(mediaId, it) }
            return Futures.immediateFuture(
                if (item != null) LibraryResult.ofItem(item, null)
                else LibraryResult.ofError<MediaItem>(LibraryResult.RESULT_ERROR_BAD_VALUE),
            )
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items = children(parentId)
                ?: return Futures.immediateFuture(LibraryResult.ofError<ImmutableList<MediaItem>>(LibraryResult.RESULT_ERROR_BAD_VALUE))
            return Futures.immediateFuture(
                LibraryResult.ofItemList(ImmutableList.copyOf(RadioLibrary.page(items, page, pageSize)), params),
            )
        }

        // Android Auto se suscribe a la carpeta antes de pedir su contenido; sin esto no llega a pedirlo.
        override fun onSubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = Futures.immediateFuture(LibraryResult.ofVoid())

        // El coche elige una emisora por su identificador. Aquí solo se comprueba que existe y que está permitida;
        // la emisión la busca la radio (ver [LivePlayer]).
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.mapNotNull { item ->
                RadioLibrary.stationName(item.mediaId)
                    ?.let { name -> radio.findStation(name)?.takeIf { RadioLibrary.isAllowed(it, premium.isPremium.value) } }
                    ?.let(::stationItem)
            }
            return if (resolved.isEmpty()) {
                Futures.immediateFailedFuture(UnsupportedOperationException("Emisora no disponible"))
            } else {
                Futures.immediateFuture(resolved.toMutableList())
            }
        }
    }

    // --- Biblioteca para el coche ---

    private fun homeCountry(): String = prefs.homePlace.value?.countryCode ?: "ES"

    private fun countryStations(): List<RadioStation> = RadioStations.forCountry(homeCountry()).orEmpty()

    /** La emisora que el coche ofrece sin elegir (ver [RadioLibrary.resumeStation]). */
    private fun offeredStation(): RadioStation? =
        RadioLibrary.resumeStation(radio.lastStation(), radio.favoriteStations(), countryStations(), premium.isPremium.value)

    /** Reproductor sin nada sonando, con la emisora ofrecida puesta para que la tarjeta del coche no salga vacía. */
    private fun idlePlayer(): Player = radio.idleSessionPlayer(offeredStation())

    /** Contenido de la carpeta [parentId], o null si no existe. */
    private fun children(parentId: String): List<MediaItem>? {
        val isPremium = premium.isPremium.value
        return when (parentId) {
            RadioLibrary.ROOT_ID -> RadioLibrary.rootFolders(
                hasFavorites = radio.favoriteStations().any { RadioLibrary.isAllowed(it, isPremium) },
                hasCountry = countryStations().isNotEmpty(),
                premium = isPremium,
            ).map { id -> folder(id, folderTitle(id)!!) }
            RadioLibrary.FAVORITES_ID ->
                radio.favoriteStations().filter { RadioLibrary.isAllowed(it, isPremium) }.map(::stationItem)
            RadioLibrary.COUNTRY_ID -> countryStations().map(::stationItem)
            RadioLibrary.INTERNATIONAL_ID ->
                if (isPremium) RadioInternationalData.stations.map(::stationItem) else emptyList()
            else -> null
        }
    }

    private fun folderTitle(id: String): String? = when (id) {
        RadioLibrary.ROOT_ID -> "WakeAgenda"
        RadioLibrary.FAVORITES_ID -> tr("Favoritas", "Favourites", "Favorites", "Favoriten", "Preferite", "お気に入り")
        RadioLibrary.COUNTRY_ID -> tr("Emisoras de tu país", "Stations in your country", "Stations de ton pays", "Sender deines Landes", "Emittenti del tuo paese", "あなたの国の放送局")
        RadioLibrary.INTERNATIONAL_ID -> tr("Internacionales", "International", "Internationales", "International", "Internazionali", "海外")
        else -> null
    }

    private fun folder(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build(),
            )
            .build()

    private fun stationItem(station: RadioStation): MediaItem =
        MediaItem.Builder()
            .setMediaId(RadioLibrary.stationId(station))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setSubtitle(station.tagline)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .build(),
            )
            .build()

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_wakeagenda) },
        )
        // La sesión se crea ya, con la tele o la radio si suena, o con la radio en reposo: el coche explora sin que suene nada.
        val created = MediaLibrarySession.Builder(this, PlaybackHub.current.value ?: idlePlayer(), callback)
            .setId("wakeagenda")
            .setCustomLayout(listOf(stopButton()))
            .apply { openApp()?.let { setSessionActivity(it) } }
            .build()
        session = created
        // Imprescindible: construir la sesión no la añade al servicio. Sin esto Media3 no muestra el aviso ni pasa a
        // primer plano al sonar (sin icono arriba, y la radio se corta al salir de la app o bloquear el móvil).
        addSession(created)
        scope.launch {
            PlaybackHub.current.collect { player ->
                val current = session ?: return@collect
                val target = player ?: idlePlayer()
                if (current.player !== target) current.player = target
                // Sin nada sonando el servicio se da por terminado; si el coche sigue enlazado, vive hasta que se desenlace.
                if (player == null) shutDown()
            }
        }
        // Si cambian las favoritas, el país o Premium con el coche conectado, sus listas se actualizan solas.
        scope.launch {
            combine(prefs.favoriteRadio, prefs.homePlace, premium.isPremium) { _, _, _ -> }
                .drop(1)
                .collect { refreshLibrary() }
        }
    }

    private fun refreshLibrary() {
        val current = session ?: return
        for (id in listOf(RadioLibrary.ROOT_ID, RadioLibrary.FAVORITES_ID, RadioLibrary.COUNTRY_ID, RadioLibrary.INTERNATIONAL_ID)) {
            current.notifyChildrenChanged(id, children(id)?.size ?: 0, null)
        }
    }

    /**
     * Cierra el servicio sin dejar pendiente un `startForegroundService()` de Media3. Si Media3 acaba de pedir el primer
     * plano (al empezar a sonar) y el servicio se cierra antes de que llegue su aviso, Android mata la app con
     * «did not then call Service.startForeground()». Un aviso mínimo, puesto y quitado al instante, cumple ese
     * compromiso. Si Android no lo permite (no había nada pendiente), se ignora y el servicio se cierra igualmente.
     */
    private fun shutDown() {
        runCatching {
            val notification = NotificationCompat.Builder(this, AlarmConstants.CHANNEL_ALARMS_QUIET)
                .setSmallIcon(R.drawable.ic_stat_wakeagenda)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setSilent(true)
                .build()
            startForeground(SHUTDOWN_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        scope.cancel()
        // La sesión se libera; los reproductores son de la radio y de la tele, que los liberan ellas.
        session?.release()
        session = null
        super.onDestroy()
    }

    private fun stopButton(): CommandButton =
        CommandButton.Builder()
            .setDisplayName(tr("Parar", "Stop", "Arrêter", "Stopp", "Ferma", "停止"))
            .setIconResId(R.drawable.ic_media_stop)
            .setSessionCommand(stopCommand)
            .build()

    private fun openApp(): PendingIntent? =
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

    companion object {
        private const val ACTION_STOP = "com.wakeagenda.app.action.STOP_PLAYBACK"
        private const val SHUTDOWN_NOTIFICATION_ID = 7421

        /** Arranca el servicio (con la app delante). Si Android no lo permite, suena igual, sin aviso. */
        fun start(context: Context) {
            runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
        }
    }
}
