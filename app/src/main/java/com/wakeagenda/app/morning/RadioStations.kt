package com.wakeagenda.app.morning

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
    private val spain = listOf(
        RadioStation("Cadena SER", "Información y tertulias", "https://cadenaser.com/", "Cadena SER", RadioKind.News),
        RadioStation("COPE", "Información y actualidad", "https://www.cope.es/", "COPE", RadioKind.News),
        RadioStation("Onda Cero", "Noticias y entretenimiento", "https://www.ondacero.es/", "Onda Cero", RadioKind.News),
        RadioStation("Radio Nacional (RNE)", "La radio pública", "https://www.rtve.es/radio/", "Radio Nacional", RadioKind.Public),
        RadioStation("esRadio", "Información y opinión", "https://esradio.libertaddigital.com/", "esRadio", RadioKind.Talk),
        RadioStation("RAC1", "Información en catalán", "https://www.rac1.cat/", "RAC1", RadioKind.News),
        RadioStation("Radio Marca", "Deporte y fútbol", "https://www.marca.com/radio.html", "Radio Marca", RadioKind.Sports),
        RadioStation("LOS40", "Música: éxitos del momento", "https://los40.com/", "LOS40", RadioKind.Music),
        RadioStation("Cadena 100", "Música en español", "https://www.cadena100.es/", "Cadena 100", RadioKind.Music),
        RadioStation("Europa FM", "Música y actualidad", "https://www.europafm.com/", "Europa FM", RadioKind.Music),
        RadioStation("Cadena Dial", "Música en español", "https://www.cadenadial.com/", "Cadena Dial", RadioKind.Music),
        RadioStation("Kiss FM", "Pop y rock de siempre", "https://kissfm.es/", "Kiss FM", RadioKind.Music),
        RadioStation("Rock FM", "Rock", "https://rockfm.fm/", "Rock FM", RadioKind.Music),
        RadioStation("M80 Radio", "Los grandes éxitos de ayer", "https://m80radio.com/", "M80", RadioKind.Music),
        RadioStation("Radio 3 (RNE)", "Música alternativa", "https://www.rtve.es/radio/radio3/", "Radio 3", RadioKind.Music),
        RadioStation("Radio Clásica (RNE)", "Música clásica", "https://www.rtve.es/radio/radio-clasica/", "Radio Clásica", RadioKind.Classical),
    )

    fun forCountry(countryCode: String?): List<RadioStation>? =
        if (countryCode.equals("ES", ignoreCase = true)) spain else null
}
