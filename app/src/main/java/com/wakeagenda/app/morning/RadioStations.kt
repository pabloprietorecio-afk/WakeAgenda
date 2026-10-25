package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.tr

/** Tipo de cadena: decide el icono que se muestra junto a ella. */
enum class RadioKind { News, Talk, Music, Public, Sports, Classical }

/** Una emisora; [search] es el nombre con el que se busca su emisión en el directorio. */
data class RadioStation(
    val name: String,
    val tagline: String,
    val url: String,
    val search: String = name,
    val kind: RadioKind = RadioKind.Music,
)

/** Emisoras principales por país. Solo hay lista de España; para el resto devuelve null. */
object RadioStations {
    private val spain get() = listOf(
        RadioStation("Cadena SER", tr(
            "Información y tertulias",
            "News and talk shows",
            "Informations et débats",
            "Nachrichten und Talkshows",
            "Notizie e talk show",
        ), "https://cadenaser.com/", "Cadena SER", RadioKind.News),
        RadioStation("COPE", tr(
            "Información y actualidad",
            "News and current affairs",
            "Informations et actualité",
            "Nachrichten und Aktuelles",
            "Notizie e attualità",
        ), "https://www.cope.es/", "COPE", RadioKind.News),
        RadioStation("Onda Cero", tr(
            "Noticias y entretenimiento",
            "News and entertainment",
            "Informations et divertissement",
            "Nachrichten und Unterhaltung",
            "Notizie e intrattenimento",
        ), "https://www.ondacero.es/", "Onda Cero", RadioKind.News),
        RadioStation("Radio Nacional (RNE)", tr(
            "La radio pública",
            "Public radio",
            "La radio publique",
            "Öffentlich-rechtlicher Rundfunk",
            "La radio pubblica",
        ), "https://www.rtve.es/radio/", "Radio Nacional", RadioKind.Public),
        RadioStation("esRadio", tr(
            "Información y opinión",
            "News and opinion",
            "Informations et opinions",
            "Nachrichten und Meinung",
            "Notizie e opinioni",
        ), "https://esradio.libertaddigital.com/", "esRadio", RadioKind.Talk),
        RadioStation("RAC1", tr(
            "Información en catalán",
            "News in Catalan",
            "Informations en catalan",
            "Nachrichten auf Katalanisch",
            "Notizie in catalano",
        ), "https://www.rac1.cat/", "RAC1", RadioKind.News),
        RadioStation("Radio Marca", tr(
            "Deporte y fútbol",
            "Sport and football",
            "Sport et football",
            "Sport und Fußball",
            "Sport e calcio",
        ), "https://www.marca.com/radio.html", "Radio Marca", RadioKind.Sports),
        RadioStation("LOS40", tr(
            "Música: éxitos del momento",
            "Music: today's hits",
            "Musique\u00A0: les tubes du moment",
            "Musik: aktuelle Hits",
            "Musica: i successi del momento",
        ), "https://los40.com/", "LOS40", RadioKind.Music),
        RadioStation("Cadena 100", tr(
            "Música en español",
            "Spanish-language music",
            "Musique en espagnol",
            "Spanischsprachige Musik",
            "Musica in lingua spagnola",
        ), "https://www.cadena100.es/", "Cadena 100", RadioKind.Music),
        RadioStation("Europa FM", tr(
            "Música y actualidad",
            "Music and current affairs",
            "Musique et actualité",
            "Musik und Aktuelles",
            "Musica e attualità",
        ), "https://www.europafm.com/", "Europa FM", RadioKind.Music),
        RadioStation("Cadena Dial", tr(
            "Música en español",
            "Spanish-language music",
            "Musique en espagnol",
            "Spanischsprachige Musik",
            "Musica in lingua spagnola",
        ), "https://www.cadenadial.com/", "Cadena Dial", RadioKind.Music),
        RadioStation("Kiss FM", tr(
            "Pop y rock de siempre",
            "Classic pop and rock",
            "Pop et rock classiques",
            "Klassischer Pop und Rock",
            "Pop e rock classici",
        ), "https://kissfm.es/", "Kiss FM", RadioKind.Music),
        RadioStation("Rock FM", "Rock", "https://rockfm.fm/", "Rock FM", RadioKind.Music),
        RadioStation("M80 Radio", tr(
            "Los grandes éxitos de ayer",
            "Yesterday's greatest hits",
            "Les plus grands tubes d’hier",
            "Die größten Hits von gestern",
            "I più grandi successi di ieri",
        ), "https://m80radio.com/", "M80", RadioKind.Music),
        RadioStation("Radio 3 (RNE)", tr(
            "Música alternativa",
            "Alternative music",
            "Musique alternative",
            "Alternative-Musik",
            "Musica alternativa",
        ), "https://www.rtve.es/radio/radio3/", "Radio 3", RadioKind.Music),
        RadioStation("Radio Clásica (RNE)", tr(
            "Música clásica",
            "Classical music",
            "Musique classique",
            "Klassische Musik",
            "Musica classica",
        ), "https://www.rtve.es/radio/radio-clasica/", "Radio Clásica", RadioKind.Classical),
    )

    fun forCountry(countryCode: String?): List<RadioStation>? =
        if (countryCode.equals("ES", ignoreCase = true)) spain else null
}
