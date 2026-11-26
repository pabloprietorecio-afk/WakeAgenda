package com.wakeagenda.app.assistant

import android.content.Context
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.ads.PremiumManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cómo llega la app a Claude y cuánto puede usarse (docs/ASISTENTE_IA.md).
 *
 *  1. Con `AI_ENDPOINT` (variable del repositorio, entra en BuildConfig al compilar): el servidor propio (worker/), que
 *     guarda la clave de la API. Es lo que debe llevar una versión publicada.
 *  2. Sin servidor y solo en compilaciones de depuración: una clave de la API pegada en la pantalla del asistente
 *     (se guarda en el móvil; una clave dentro de un APK publicado la puede sacar cualquiera).
 *  3. Si no hay ninguna de las dos, el asistente no está disponible y la voz funciona como siempre.
 */
@Singleton
class AssistantConfig @Inject constructor(
    @ApplicationContext context: Context,
    private val premium: PremiumManager,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _testKey = MutableStateFlow(prefs.getString(KEY_TEST_KEY, "").orEmpty())
    val testKey: StateFlow<String> = _testKey.asStateFlow()

    /** Se puede pegar una clave de prueba (compilación de depuración y sin servidor configurado). */
    val canPasteKey: Boolean get() = BuildConfig.DEBUG && BuildConfig.AI_ENDPOINT.isBlank()

    fun setTestKey(value: String) {
        val clean = value.trim().take(300)
        prefs.edit().putString(KEY_TEST_KEY, clean).apply()
        _testKey.value = clean
    }

    fun endpoint(): AssistantEndpoint = when {
        BuildConfig.AI_ENDPOINT.isNotBlank() -> AssistantEndpoint.Server(BuildConfig.AI_ENDPOINT.trim().trimEnd('/'))
        BuildConfig.DEBUG && _testKey.value.isNotBlank() -> AssistantEndpoint.Direct(_testKey.value)
        else -> AssistantEndpoint.None
    }

    val isAvailable: Boolean get() = endpoint() != AssistantEndpoint.None

    // ---------- Límite diario ----------
    // Con el servidor propio, quien no es Premium tiene [FREE_DAILY_REQUESTS] preguntas al día (el servidor no sabe quién
    // es Premium: este límite y el de peticiones por minuto de worker/ son lo que protege el gasto). Con la clave de
    // prueba de uno mismo no hay límite.

    // Premium también tiene un tope (alto) porque usa el modelo caro con búsqueda web: protege el gasto de un uso abusivo.

    val isPremium: Boolean get() = premium.isPremium.value

    private fun limited(): Boolean = endpoint() is AssistantEndpoint.Server

    private fun dailyLimit(): Int = if (isPremium) PREMIUM_DAILY_REQUESTS else FREE_DAILY_REQUESTS

    /** Preguntas que quedan hoy; null si no hay límite. */
    fun remainingToday(): Int? {
        if (!limited()) return null
        val used = if (prefs.getLong(KEY_QUOTA_DAY, -1L) == LocalDate.now().toEpochDay()) prefs.getInt(KEY_QUOTA_USED, 0) else 0
        return (dailyLimit() - used).coerceAtLeast(0)
    }

    fun countRequest() {
        if (!limited()) return
        val today = LocalDate.now().toEpochDay()
        val used = if (prefs.getLong(KEY_QUOTA_DAY, -1L) == today) prefs.getInt(KEY_QUOTA_USED, 0) else 0
        prefs.edit().putLong(KEY_QUOTA_DAY, today).putInt(KEY_QUOTA_USED, used + 1).apply()
    }

    companion object {
        /** Preguntas gratis al día sin Premium (con el servidor propio). Cambiarlo aquí es todo lo que hace falta. */
        const val FREE_DAILY_REQUESTS = 5
        /** Tope diario de Premium (modelo más capaz y búsqueda web). */
        const val PREMIUM_DAILY_REQUESTS = 40
        private const val PREFS = "wakeagenda_assistant"
        private const val KEY_TEST_KEY = "test_key"
        private const val KEY_QUOTA_DAY = "quota_day"
        private const val KEY_QUOTA_USED = "quota_used"
    }
}
