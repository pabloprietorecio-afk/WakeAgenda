package com.wakeagenda.app.assistant

import android.content.Context
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Puerta de la app al asistente: pone el idioma, el país y la hora del móvil, aplica el límite diario y hace la llamada
 * fuera del hilo principal. Nada personal sale del móvil: el texto pedido, la fecha, el idioma y el país de casa.
 */
@Singleton
class AssistantRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val config: AssistantConfig,
    private val userPrefs: UserPrefs,
) {
    private val service: AssistantService by lazy {
        val text = context.assets.open("assistant_spec.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        AssistantService(UrlConnectionTransport(), AssistantSpec.parse(text))
    }

    suspend fun ask(text: String, history: List<Turn> = emptyList()): AssistantOutcome<AssistantReply> = withContext(Dispatchers.IO) {
        if (config.endpoint() == AssistantEndpoint.None) return@withContext AssistantOutcome.Failure(FailureKind.NOT_CONFIGURED)
        if (config.remainingToday() == 0) return@withContext AssistantOutcome.Failure(FailureKind.RATE_LIMITED, QUOTA)
        config.countRequest()
        val request = AssistantRequest(text.trim().take(600), ZonedDateTime.now(), language(), country(), config.isPremium, history)
        service.ask(config.endpoint(), request)
    }

    /** Comprobación semanal de una fecha vigilada (la hace un trabajo en segundo plano; no cuenta para el límite). */
    suspend fun checkWatch(topic: String): AssistantOutcome<WatchOutcome> = withContext(Dispatchers.IO) {
        service.checkWatch(config.endpoint(), WatchRequest(topic, ZonedDateTime.now(), language(), country()))
    }

    /** Comprobación de un aviso inteligente (en segundo plano; no cuenta para el límite diario). */
    suspend fun check(topic: String, condition: String): AssistantOutcome<CheckOutcome> = withContext(Dispatchers.IO) {
        service.check(config.endpoint(), CheckRequest(topic, condition, ZonedDateTime.now(), language(), country()))
    }

    private fun language(): String = LanguageManager.currentOrDefault().tag

    private fun country(): String? = userPrefs.homePlace.value?.countryCode?.takeIf { it.length == 2 }

    companion object {
        /** `detail` de un RATE_LIMITED que viene del límite diario de la app (no del servidor). */
        const val QUOTA = "quota"
    }
}
