package com.wakeagenda.app.alarm

import android.content.Context
import com.wakeagenda.app.daily.DailyStore
import com.wakeagenda.app.i18n.AppLanguage

/**
 * Instala los bancos de preguntas de cada idioma: los archivos de assets/ (ver [BankLoader]) más las preguntas de
 * actualidad del lote diario guardado (daily/DailyRepository.kt), si lo hay. Se llama al arrancar y cada vez que llega
 * un lote nuevo. Cada archivo que falte o falle se salta; se sigue con lo que haya.
 */
object BankInstaller {
    fun load(context: Context) {
        val assets = context.assets
        AppLanguage.entries.forEach { language ->
            val loaded = BankLoader.assetFilesFor(language).mapNotNull { name ->
                runCatching { assets.open(name).bufferedReader().use { BankLoader.parse(it.lineSequence()) } }.getOrNull()
            }.toMutableList()
            val daily = DailyStore.questionLines(context, language.tag)
            if (daily.isNotEmpty()) loaded += BankLoader.parse(daily.asSequence())
            if (loaded.isNotEmpty()) runCatching { QuestionBank.installFor(language, BankLoader.merge(loaded)) }
        }
    }
}
