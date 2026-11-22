package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

/** Puntuación dictada en las notas: «punto», «coma», «punto y aparte»… → signos. */
class SpokenPunctuationTest {
    private fun es(text: String) = SpokenPunctuation.apply(text, AppLanguage.ES)

    @Test fun `signos basicos y mayusculas`() {
        assertEquals("Comprar pan.\nLlamar a Luis, Ana y Pedro", es("comprar pan punto y aparte llamar a Luis coma Ana y Pedro"))
        assertEquals("Leche, huevos, pan.", es("leche coma huevos coma pan punto"))
        assertEquals("Lista: leche, pan.\nDespués llamar a mamá", es("lista dos puntos leche coma pan punto y aparte después llamar a mamá"))
        assertEquals("Hola. Qué tal", es("hola punto y seguido qué tal"))
        assertEquals("Uno; dos", es("uno punto y coma dos"))
        assertEquals("Uno\nDos", es("nueva línea uno nueva línea dos"))
        assertEquals("¿Vienes?", es("abre interrogación vienes cierra interrogación"))
        assertEquals("¡Genial!", es("abre exclamación genial cierra exclamación"))
        assertEquals("(Ojo) vale.", es("abre paréntesis ojo cierra paréntesis vale punto final"))
        assertEquals("Hola… Qué tal", es("hola puntos suspensivos qué tal"))
    }

    @Test fun `punto y coma como palabras normales se respetan`() {
        assertEquals("Poner el coche a punto", es("poner el coche a punto"))
        assertEquals("Quedamos en el punto de encuentro", es("quedamos en el punto de encuentro"))
        assertEquals("La carne en su punto", es("la carne en su punto"))
        assertEquals("Estaba en coma", es("estaba en coma"))
        assertEquals("Desde su punto de vista", es("desde su punto de vista"))
    }

    @Test fun `no duplica ni rompe lo que ya trae signos`() {
        assertEquals("Comprar pan.\nLlamar", es("comprar pan. punto y aparte llamar"))
        assertEquals("Pagar 3,5 euros en wakeagenda.com.", es("pagar 3,5 euros en wakeagenda.com punto"))
        assertEquals("A las 17:30 en casa. Ya.", es("a las 17:30 en casa. ya."))
        assertEquals("Comprar pan", es("punto comprar pan"))
    }

    @Test fun `continuacion sin mayuscula`() {
        assertEquals("y luego leche.", SpokenPunctuation.apply("y luego leche punto", AppLanguage.ES, capitalizeStart = false))
    }

    @Test fun `otros idiomas`() {
        assertEquals("Buy bread, milk.\nCall Ann?", SpokenPunctuation.apply("buy bread comma milk full stop new line call Ann question mark", AppLanguage.EN))
        assertEquals("A trial period", SpokenPunctuation.apply("a trial period", AppLanguage.EN))
        assertEquals("Acheter du pain, du lait.\nAppeler Anne ?", SpokenPunctuation.apply("acheter du pain virgule du lait point à la ligne appeler Anne point d'interrogation", AppLanguage.FR))
        assertEquals("Brot kaufen, Milch.\nAnna anrufen?", SpokenPunctuation.apply("Brot kaufen Komma Milch Punkt neue Zeile Anna anrufen Fragezeichen", AppLanguage.DE))
        assertEquals("Comprare il pane, il latte.\nChiamare Anna?", SpokenPunctuation.apply("comprare il pane virgola il latte punto e a capo chiamare Anna punto interrogativo", AppLanguage.IT))
        assertEquals("パンを買う。\n牛乳、卵", SpokenPunctuation.apply("パンを買う句点改行牛乳読点卵", AppLanguage.JA))
    }
}
