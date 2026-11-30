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

    // ---------- Cupos ----------
    // Con el servidor propio el asistente tiene cupo (el servidor no sabe quién paga: estos límites y el de peticiones por
    // minuto de worker/ son lo que protege el gasto). Con la clave de prueba de uno mismo no hay límite.
    //  - Gratis (y «Sin anuncios»): [FREE_DAILY_REQUESTS] al día con el modelo económico.
    //  - Premium IA (suscripción): [AI_MONTHLY_REQUESTS] al mes; las [AI_ADVANCED_MONTHLY] primeras con el modelo avanzado.
    //  - Packs: cuando se acaba lo anterior, se gasta una pregunta comprada (modelo económico).

    /** Sin anuncios y funciones Premium (compra única o suscripción). */
    val isPremium: Boolean get() = premium.isPremium.value

    /** Suscripción Premium IA. */
    val isAiPremium: Boolean get() = premium.isAiPremium.value

    private fun limited(): Boolean = endpoint() is AssistantEndpoint.Server

    private fun today(): Long = LocalDate.now().toEpochDay()
    private fun month(): Int = LocalDate.now().let { it.year * 12 + it.monthValue }

    private fun usedToday(): Int = if (prefs.getLong(KEY_QUOTA_DAY, -1L) == today()) prefs.getInt(KEY_QUOTA_USED, 0) else 0
    private fun usedThisMonth(): Int = if (prefs.getInt(KEY_MONTH, -1) == month()) prefs.getInt(KEY_MONTH_USED, 0) else 0

    /** Lo que queda del cupo propio (hoy o este mes, según el plan), sin contar los packs. */
    private fun ownLeft(): Int =
        if (isAiPremium) (AI_MONTHLY_REQUESTS - usedThisMonth()).coerceAtLeast(0) else (FREE_DAILY_REQUESTS - usedToday()).coerceAtLeast(0)

    /** Preguntas que quedan ahora (cupo + packs); null si no hay límite. */
    fun remainingToday(): Int? = if (!limited()) null else ownLeft() + premium.credits.value

    /** El cupo propio es mensual (Premium IA) y no diario. */
    val quotaIsMonthly: Boolean get() = isAiPremium

    /** Una pregunta concedida; [advanced] = con el modelo más capaz. */
    class Ticket(val advanced: Boolean)

    /** Gasta una pregunta del cupo (o de un pack). null si no queda ninguna. */
    @Synchronized
    fun take(): Ticket? {
        if (!limited()) return Ticket(advanced = isAiPremium)
        if (ownLeft() > 0) {
            if (isAiPremium) {
                val used = usedThisMonth()
                prefs.edit().putInt(KEY_MONTH, month()).putInt(KEY_MONTH_USED, used + 1).apply()
                return Ticket(advanced = used < AI_ADVANCED_MONTHLY)
            }
            prefs.edit().putLong(KEY_QUOTA_DAY, today()).putInt(KEY_QUOTA_USED, usedToday() + 1).apply()
            return Ticket(advanced = false)
        }
        return if (premium.useCredit()) Ticket(advanced = false) else null
    }

    /** Avisos inteligentes que se pueden tener a la vez. */
    val maxSmartAlerts: Int get() = if (isAiPremium) MAX_SMART_PREMIUM else MAX_SMART_FREE

    companion object {
        /** Preguntas gratis al día (también con «Sin anuncios»). Cambiarlo aquí es todo lo que hace falta. */
        const val FREE_DAILY_REQUESTS = 3
        /** Cupo mensual de la suscripción Premium IA y, de él, cuántas van con el modelo avanzado. */
        const val AI_MONTHLY_REQUESTS = 300
        const val AI_ADVANCED_MONTHLY = 30
        const val MAX_SMART_FREE = 1
        const val MAX_SMART_PREMIUM = 10
        private const val PREFS = "wakeagenda_assistant"
        private const val KEY_TEST_KEY = "test_key"
        private const val KEY_QUOTA_DAY = "quota_day"
        private const val KEY_QUOTA_USED = "quota_used"
        private const val KEY_MONTH = "quota_month"
        private const val KEY_MONTH_USED = "quota_month_used"
    }
}
