package com.wakeagenda.app.morning

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/**
 * Lee textos en voz alta con el motor de voz del sistema, en el idioma de la app. Por defecto usa el canal de
 * alarma; el resumen de la mañana y las noticias lo usan por el canal multimedia para que los botones de volumen la controlen. Si el móvil no tiene voz en ese idioma, [speak] devuelve false
 * y la pantalla sigue mostrando el texto.
 */
class MorningSpeaker(context: Context, private val usage: Int = AudioAttributes.USAGE_ALARM) {

    private val ready = CompletableDeferred<Boolean>()
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val engine = tts
            if (status != TextToSpeech.SUCCESS || engine == null) {
                ready.complete(false)
            } else {
                val lang = engine.setLanguage(com.wakeagenda.app.i18n.appLocale())
                val ok = lang != TextToSpeech.LANG_MISSING_DATA && lang != TextToSpeech.LANG_NOT_SUPPORTED
                if (ok) {
                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    engine.setSpeechRate(0.95f)
                }
                ready.complete(ok)
            }
        }
    }

    /**
     * Habla y espera a terminar. Devuelve false si no hay voz disponible o falla.
     * [locale] fija el idioma de la voz para este texto (por ejemplo, titulares en inglés con la interfaz
     * en francés); sin él se usa el idioma de la app.
     */
    suspend fun speak(text: String, locale: Locale? = null): Boolean {
        if (!ready.await()) return false
        val engine = tts ?: return false
        engine.setLanguage(locale ?: com.wakeagenda.app.i18n.appLocale())
        val id = UUID.randomUUID().toString()
        return suspendCancellableCoroutine { cont ->
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == id && cont.isActive) cont.resume(false)
                }
            })
            val result = engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
            if (result != TextToSpeech.SUCCESS && cont.isActive) cont.resume(false)
            cont.invokeOnCancellation { engine.stop() }
        }
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
