package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenNumbersTest {
    private fun es(text: String) = SpokenNumbers.toDigits(text, AppLanguage.ES)

    @Test fun addressNumbersBecomeDigits() {
        assertEquals("calle Alcalá 45, Madrid", es("calle Alcalá cuarenta y cinco, Madrid"))
        assertEquals("avenida de América 13", es("avenida de América trece"))
        assertEquals("portal 2 piso 3 letra B", es("portal dos piso tres letra B"))
    }

    @Test fun compoundNumbers() {
        assertEquals("2026", es("dos mil veintiséis"))
        assertEquals("1999", es("mil novecientos noventa y nueve"))
        assertEquals("101", es("ciento uno"))
        assertEquals("100", es("cien"))
        assertEquals("31 de octubre", es("treinta y uno de octubre"))
        assertEquals("21 invitados", es("veintiún invitados"))
        assertEquals("250000", es("doscientos cincuenta mil"))
        assertEquals("2300000", es("dos millones trescientos mil"))
        assertEquals("1000000", es("un millón"))
        assertEquals("planta 0", es("planta cero"))
    }

    @Test fun articlesAndPlainWordsStay() {
        assertEquals("una reunión con un cliente", es("una reunión con un cliente"))
        assertEquals("30 y tantos", es("treinta y tantos"))
        assertEquals("todos los días", es("todos los días"))
        assertEquals("Hola", es("Hola"))
    }

    @Test fun placeNamesWithNumbersAreKept() {
        assertEquals("calle Mayor 5, Tres Cantos", es("calle Mayor cinco, Tres Cantos"))
        assertEquals("tres cantos", es("tres cantos"))
        assertEquals("Dos Hermanas", es("Dos Hermanas"))
        // Al principio con mayúscula pero seguido de minúscula: es un número.
        assertEquals("13 de agosto", es("Trece de agosto"))
    }

    @Test fun otherLanguagesAreUntouched() {
        assertEquals("forty five", SpokenNumbers.toDigits("forty five", AppLanguage.EN))
    }
}
