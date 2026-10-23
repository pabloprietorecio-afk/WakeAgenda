package com.wakeagenda.app.alarm

import java.io.File

/** Carga en QuestionBank los mismos archivos de assets que carga la app al arrancar (las pruebas corren en la carpeta app/). */
internal object TestBanks {

    private fun assetFile(name: String) = File("src/main/assets/$name")

    fun load(name: String): Map<QuestionCategory, List<BankItem>> =
        assetFile(name).takeIf { it.exists() }?.let { BankLoader.parse(it.readLines().asSequence()) }.orEmpty()

    fun installAll() {
        QuestionBank.install(BankLoader.merge(BankLoader.ASSET_FILES.map { load(it) }))
    }
}
