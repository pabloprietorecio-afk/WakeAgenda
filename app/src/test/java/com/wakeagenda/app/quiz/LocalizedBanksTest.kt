package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.BankItem
import com.wakeagenda.app.alarm.BankLoader
import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.QuestionBank
import com.wakeagenda.app.alarm.QuestionBankEn
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.QuestionGenerator
import com.wakeagenda.app.alarm.TestBanks
import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.tutor.TutorService
import com.wakeagenda.app.tutor.TutorTopics
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * Bancos de preguntas de la alarma en francés, alemán, italiano y japonés: los de política y actualidad son reflejo línea a
 * línea de los ingleses (mismas categorías, fechas límite y vigencias), el curado reproduce el inglés más preguntas
 * de lengua propias, y el generador usa de verdad el banco del idioma elegido.
 */
class LocalizedBanksTest {

    private val languages = listOf(AppLanguage.FR, AppLanguage.DE, AppLanguage.IT, AppLanguage.JA)
    private val nbsp = ' '

    @Before fun install() {
        languages.forEach { QuestionBank.installFor(it, BankLoader.merge(BankLoader.assetFilesFor(it).map { f -> TestBanks.load(f) })) }
    }

    @After fun reset() = LanguageManager.overrideForTests(null)

    private fun lines(name: String): List<List<String>> =
        File("src/main/assets/$name").also { assumeTrue("falta $name", it.exists()) }
            .readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('\t') }

    private fun parity(en: String, other: String) {
        val a = lines(en)
        val b = lines(other)
        assertEquals("distinto número de preguntas en $other", a.size, b.size)
        assertEquals("$other: líneas mal formadas", b.size, TestBanks.load(other).values.sumOf { it.size })
        a.zip(b).forEachIndexed { i, (x, y) ->
            val where = "$other línea ${i + 1}: ${y.getOrNull(1)}"
            assertEquals("categoría distinta en $where", x[0], y[0])
            assertEquals("fecha límite distinta en $where", x.getOrElse(6) { "" }, y.getOrElse(6) { "" })
            assertEquals("vigencia distinta en $where", x.getOrElse(8) { "" }, y.getOrElse(8) { "" })
        }
    }

    @Test fun politicsMirrorEnglish() = languages.forEach { parity("questions_politica_en.tsv", "questions_politica_${it.tag}.tsv") }

    @Test fun currentAffairsMirrorEnglish() = languages.forEach { parity("questions_actualidad_en.tsv", "questions_actualidad_${it.tag}.tsv") }

    @Test
    fun curatedBankHasTheSameCategoriesAsEnglishPlusLanguageQuestions() {
        languages.forEach { language ->
            val bank = TestBanks.load("questions_curated_${language.tag}.tsv")
            QuestionBankEn.all.forEach { (category, items) ->
                if (category == QuestionCategory.LANGUAGE) {
                    assertTrue("${language.tag}: pocas preguntas de lengua (${bank[category]?.size})", (bank[category]?.size ?: 0) >= 25)
                } else {
                    assertEquals("${language.tag} $category", items.size, bank[category]?.size ?: 0)
                }
            }
        }
    }

    @Test
    fun everyQuestionIsWellFormedAndLooksTranslated() {
        val englishStarts = Regex("^(Which|What|Who|Whom|Whose|How|When|Where|Why|In which|On which|Complete|Is|Are)\\b")
        languages.forEach { language ->
            BankLoader.assetFilesFor(language).forEach { file ->
                val raw = lines(file)
                val parsed = TestBanks.load(file).values.flatten()
                assertEquals("$file: líneas descartadas por mal formadas", raw.size, parsed.size)
                // Entre archivos puede haber un enunciado repetido (como en inglés): el banco lo deja una sola vez. Dentro de un archivo, no.
                assertEquals("$file: enunciados repetidos", parsed.size, parsed.map { it.text }.toSet().size)
                parsed.forEach { item ->
                    val where = "$file: ${item.text}"
                    assertEquals("opciones repetidas en $where", 4, (item.wrong + item.correct).map { it.lowercase() }.toSet().size)
                    assertTrue("enunciado demasiado largo en $where", item.text.length <= 160)
                    assertTrue("opción demasiado larga en $where", (item.wrong + item.correct).all { it.length <= 80 })
                    assertFalse("restos de español en $where", item.text.contains('¿') || item.text.contains('¡'))
                    assertFalse("empieza en inglés: $where", englishStarts.containsMatchIn(item.text))
                    assertFalse("queda un marcador ~ en $where", item.text.contains('~') || (item.wrong + item.correct).any { it.contains('~') })
                    assertFalse("queda un \\n sin convertir en $where", item.text.contains("\\n"))
                    assertTrue("sin tema: la ficha del tutor sale de la respuesta", item.topic == null)
                }
            }
        }
    }

    @Test
    fun frenchUsesNonBreakingSpacesBeforeHighPunctuation() {
        BankLoader.assetFilesFor(AppLanguage.FR).forEach { file ->
            TestBanks.load(file).values.flatten().forEach { item ->
                val all = listOf(item.text, item.correct) + item.wrong
                all.forEach { s ->
                    assertFalse("espacio normal antes de signo alto en «$s»", Regex("\\S [?!:;%]").containsMatchIn(s))
                }
                if (item.text.endsWith("?")) assertTrue("falta el espacio duro antes de «?» en ${item.text}", item.text.endsWith("$nbsp?"))
            }
        }
    }

    @Test
    fun logicQuestionsKeepTheirLineBreaks() {
        languages.forEach { language ->
            val logic = TestBanks.load("questions_curated_${language.tag}.tsv")[QuestionCategory.LOGIC].orEmpty()
            assertTrue("${language.tag}: ninguna pregunta de lógica con salto de línea", logic.any { it.text.contains('\n') })
        }
    }

    @Test
    fun datedItemsKeepTheirDeadlines() {
        languages.forEach { language ->
            val politics = TestBanks.load("questions_politica_${language.tag}.tsv").values.flatten()
            assertTrue("${language.tag}: faltan fechas límite en política", politics.count { it.expires != null } >= 4)
            val current = TestBanks.load("questions_actualidad_${language.tag}.tsv").values.flatten()
            assertTrue("${language.tag}: faltan fechas límite en actualidad", current.count { it.expires != null } >= 15)
            assertTrue("${language.tag}: faltan vigencias", current.count { it.asOf != null } >= 15)
        }
    }

    @Test
    fun everyLanguageGetsItsOwnBankForEveryCategory() {
        languages.forEach { language ->
            val bank = QuestionBank.bankFor(language)
            val english = QuestionBank.bankFor(AppLanguage.EN)
            QuestionCategory.entries.filter { it != QuestionCategory.MATH }.forEach { c ->
                assertTrue("${language.tag}: $c sin preguntas", bank[c].orEmpty().isNotEmpty())
            }
            assertTrue("${language.tag} sigue usando el banco inglés", bank !== english)
            val englishTexts = english.values.flatten().map { it.text }.toSet()
            val shared = bank.values.flatten().count { it.text in englishTexts }
            assertTrue("${language.tag}: demasiadas preguntas idénticas a las inglesas ($shared)", shared < 20)
        }
    }

    @Test
    fun generatorServesQuestionsInTheChosenLanguage() {
        val start = LocalDate.of(2026, 10, 26)
        languages.forEach { language ->
            LanguageManager.overrideForTests(language)
            val texts = QuestionBank.byCategory.values.flatten().map { it.text }.toSet()
            for (d in 0L until 120L) {
                val day = start.plusDays(d)
                val qs: List<Question> = QuestionGenerator.generate(day, 7)
                assertEquals(3, qs.size)
                qs.forEach { q ->
                    assertEquals("opciones distintas: ${q.text}", 4, q.options.toSet().size)
                    assertTrue(q.correctIndex in q.options.indices)
                    // El cálculo y parte de la lógica se generan con código (no salen del banco): el resto, sí.
                    if (q.category != QuestionCategory.MATH && q.category != QuestionCategory.LOGIC) {
                        assertTrue("${language.tag}: «${q.text}» no está en su banco", q.text in texts)
                    }
                }
            }
        }
    }

    @Test
    fun tutorUsesTheWikipediaOfEachLanguage() {
        AppLanguage.entries.forEach { assertEquals("${it.tag}.wikipedia.org", TutorService.host(it)) }
    }

    @Test
    fun germanAndFrenchQuotedTitlesAreTutorTopics() {
        val de = Question(QuestionCategory.ARTS, "Wer schrieb „Faust“?", listOf("Goethe", "Schiller", "Heine", "Lessing"), 0)
        assertTrue(TutorTopics.candidates(de).any { it.title == "Faust" && !it.aboutAnswer })
        val fr = Question(QuestionCategory.ARTS, "Qui a écrit «${nbsp}Les Misérables${nbsp}»${nbsp}?", listOf("Victor Hugo", "Zola", "Balzac", "Flaubert"), 0)
        assertTrue(TutorTopics.candidates(fr).any { it.title == "Les Misérables" && !it.aboutAnswer })
        // En japonés: títulos entre 『』 y respuestas en kanji o katakana (sin mayúsculas).
        val ja = Question(QuestionCategory.ARTS, "『ドン・キホーテ』を書いたのは？", listOf("セルバンテス", "ロペ・デ・ベガ", "ロルカ", "マルケス"), 0)
        val found = TutorTopics.candidates(ja)
        assertTrue(found.any { it.title == "ドン・キホーテ" && !it.aboutAnswer })
        assertTrue(found.any { it.title == "セルバンテス" && it.aboutAnswer })
    }

    @Test
    fun assetFilesAreListedPerLanguage() {
        assertEquals(BankLoader.ASSET_FILES, BankLoader.assetFilesFor(AppLanguage.ES))
        assertEquals(BankLoader.ASSET_FILES_EN, BankLoader.assetFilesFor(AppLanguage.EN))
        assertEquals(
            listOf("questions_curated_fr.tsv", "questions_politica_fr.tsv", "questions_actualidad_fr.tsv"),
            BankLoader.assetFilesFor(AppLanguage.FR),
        )
    }

    @Test
    fun unknownLanguageFallsBackToEnglishInsteadOfBreaking() {
        // Si un archivo falta o el banco de un idioma no se ha cargado, la alarma sigue funcionando con el inglés.
        val empty: Map<QuestionCategory, List<BankItem>> = emptyMap()
        QuestionBank.installFor(AppLanguage.IT, empty)
        assertTrue(QuestionBank.bankFor(AppLanguage.IT).values.flatten().isNotEmpty())
        QuestionBank.installFor(AppLanguage.IT, BankLoader.merge(BankLoader.assetFilesFor(AppLanguage.IT).map { TestBanks.load(it) }))
    }
}
