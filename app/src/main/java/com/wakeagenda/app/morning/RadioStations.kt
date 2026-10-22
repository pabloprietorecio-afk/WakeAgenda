package com.wakeagenda.app.morning

/** Una emisora: [url] es su web oficial, donde está el reproductor en directo. */
data class RadioStation(val name: String, val tagline: String, val url: String)

/** Emisoras principales por país. Solo hay lista de España; para el resto devuelve null. */
object RadioStations {
    private val spain = listOf(
        RadioStation("Cadena SER", "Información y tertulias", "https://cadenaser.com/"),
        RadioStation("COPE", "Información y actualidad", "https://www.cope.es/"),
        RadioStation("Onda Cero", "Noticias y entretenimiento", "https://www.ondacero.es/"),
        RadioStation("Radio Nacional (RNE)", "La radio pública", "https://www.rtve.es/radio/"),
        RadioStation("esRadio", "Información y opinión", "https://esradio.libertaddigital.com/"),
        RadioStation("LOS40", "Música: éxitos del momento", "https://los40.com/"),
        RadioStation("Cadena 100", "Música en español", "https://www.cadena100.es/"),
        RadioStation("Europa FM", "Música y actualidad", "https://www.europafm.com/"),
    )

    fun forCountry(countryCode: String?): List<RadioStation>? =
        if (countryCode.equals("ES", ignoreCase = true)) spain else null
}
