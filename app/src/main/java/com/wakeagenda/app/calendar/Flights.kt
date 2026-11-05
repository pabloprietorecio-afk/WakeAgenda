package com.wakeagenda.app.calendar

/**
 * Lo que se puede saber de un vuelo creado por Google desde Gmail solo con el título y el lugar del evento, p. ej.
 * «Flight to Tenerife (I2 1585)» en «Madrid MAD». El resto (terminal, confirmación…) no llega al calendario del móvil.
 */
data class FlightInfo(
    /** Código IATA de la compañía («I2») y número de vuelo («1585»). */
    val airlineCode: String,
    val number: String,
    /** Nombre de la compañía si se conoce su código («Iberia Express»). */
    val airline: String?,
    /** Ciudad de origen y su aeropuerto («Madrid», «MAD»), si el lugar del evento los trae. */
    val originCity: String?,
    val originCode: String?,
    /** Destino tal como viene en el título («Tenerife»), si se reconoce la forma del título. */
    val destination: String?,
) {
    val flightNumber: String get() = "$airlineCode $number"
}

object Flights {
    // «(I2 1585)» al final del título. El código IATA tiene dos caracteres y al menos una letra.
    private val flightNumber = Regex("""\(\s*([A-Z0-9]{2})\s?(\d{1,4}[A-Z]?)\s*\)\s*$""")

    // Cómo empieza el título según el idioma en que Google creó el evento.
    private val prefixes = listOf(
        "Flight to", "Vuelo a", "Vuelo con destino a", "Vol à destination de", "Vol pour", "Vol vers",
        "Flug nach", "Volo per", "Volo a", "Voo para",
    )

    // «Madrid MAD» o «Madrid (MAD)».
    private val placeWithCode = Regex("""^(.*?)[\s,]*\(?\b([A-Z]{3})\)?$""")

    /** Datos del vuelo, o null si el título no tiene la forma de un vuelo («… (XX 1234)»). */
    fun parse(title: String, location: String): FlightInfo? {
        val text = title.trim()
        val match = flightNumber.find(text) ?: return null
        val code = match.groupValues[1]
        if (code.none { it.isLetter() }) return null
        val head = text.substring(0, match.range.first).trim()
        val destination = prefixes.firstNotNullOfOrNull { prefix ->
            if (head.startsWith("$prefix ", ignoreCase = true)) head.substring(prefix.length).trim().ifBlank { null } else null
        }
        val place = placeWithCode.find(location.trim())
        return FlightInfo(
            airlineCode = code,
            number = match.groupValues[2],
            airline = Airlines.name(code),
            originCity = place?.groupValues?.get(1)?.trim()?.ifBlank { null },
            originCode = place?.groupValues?.get(2),
            destination = destination,
        )
    }
}

/** Nombres de las compañías más habituales por su código IATA (si no está, se muestra solo el código). */
object Airlines {
    private val names = mapOf(
        // España
        "IB" to "Iberia", "I2" to "Iberia Express", "YW" to "Air Nostrum", "UX" to "Air Europa", "VY" to "Vueling",
        "V7" to "Volotea", "NT" to "Binter Canarias", "PU" to "Plus Ultra", "EB" to "Wamos Air", "2W" to "World2fly",
        // Europa
        "FR" to "Ryanair", "U2" to "easyJet", "EC" to "easyJet", "W6" to "Wizz Air", "BA" to "British Airways",
        "AF" to "Air France", "KL" to "KLM", "LH" to "Lufthansa", "LX" to "Swiss", "OS" to "Austrian Airlines",
        "SN" to "Brussels Airlines", "TP" to "TAP Air Portugal", "AZ" to "ITA Airways", "EI" to "Aer Lingus",
        "SK" to "SAS", "AY" to "Finnair", "DY" to "Norwegian", "D8" to "Norwegian", "FI" to "Icelandair",
        "LO" to "LOT Polish Airlines", "A3" to "Aegean Airlines", "BT" to "airBaltic", "LG" to "Luxair",
        "HV" to "Transavia", "TO" to "Transavia France", "LS" to "Jet2", "BY" to "TUI Airways", "X3" to "TUI fly",
        "DE" to "Condor", "EW" to "Eurowings", "TK" to "Turkish Airlines", "PC" to "Pegasus Airlines",
        // Oriente Medio y África
        "EK" to "Emirates", "QR" to "Qatar Airways", "EY" to "Etihad Airways", "MS" to "EgyptAir", "SM" to "Air Cairo",
        "AT" to "Royal Air Maroc", "ET" to "Ethiopian Airlines",
        // América
        "AA" to "American Airlines", "DL" to "Delta", "UA" to "United", "AC" to "Air Canada", "B6" to "JetBlue",
        "WN" to "Southwest", "AS" to "Alaska Airlines", "AM" to "Aeroméxico", "AV" to "Avianca", "LA" to "LATAM",
        "AR" to "Aerolíneas Argentinas", "CM" to "Copa Airlines", "G3" to "GOL", "AD" to "Azul", "JA" to "JetSMART",
        "H2" to "SKY Airline",
        // Asia y Oceanía
        "SQ" to "Singapore Airlines", "CX" to "Cathay Pacific", "JL" to "Japan Airlines", "NH" to "ANA", "QF" to "Qantas",
    )

    fun name(code: String): String? = names[code.uppercase()]
}
