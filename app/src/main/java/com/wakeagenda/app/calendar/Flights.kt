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

/**
 * Zona horaria de un aeropuerto o una ciudad, para dar la salida de un vuelo en la hora del origen y la llegada en la
 * del destino. Google guarda los vuelos de Gmail con la zona del calendario (p. ej. Madrid) aunque salgan de Tenerife.
 *
 * Primero una tabla propia (Canarias, que va una hora por detrás, y los aeropuertos y ciudades españoles más
 * habituales); después, los nombres de ciudad de los datos de zonas de Android («Madrid», «Londres», «Nueva York»…).
 */
object AirportZones {
    private const val CANARY = "Atlantic/Canary"
    private const val MADRID = "Europe/Madrid"

    private val byCode = mapOf(
        // Canarias
        "TFN" to CANARY, "TFS" to CANARY, "LPA" to CANARY, "ACE" to CANARY, "FUE" to CANARY, "SPC" to CANARY,
        "VDE" to CANARY, "GMZ" to CANARY,
        // Península y Baleares
        "MAD" to MADRID, "BCN" to MADRID, "AGP" to MADRID, "SVQ" to MADRID, "VLC" to MADRID, "BIO" to MADRID,
        "PMI" to MADRID, "IBZ" to MADRID, "MAH" to MADRID, "ALC" to MADRID, "SCQ" to MADRID, "OVD" to MADRID,
        "SDR" to MADRID, "VGO" to MADRID, "LCG" to MADRID, "GRX" to MADRID, "XRY" to MADRID, "ZAZ" to MADRID,
        "VIT" to MADRID, "REU" to MADRID, "GRO" to MADRID, "RMU" to MADRID, "LEI" to MADRID, "BJZ" to MADRID,
        "MLN" to "Africa/Ceuta",
    )

    private val byName = mapOf(
        "tenerife" to CANARY, "tenerife norte" to CANARY, "tenerife sur" to CANARY, "gran canaria" to CANARY,
        "las palmas" to CANARY, "las palmas de gran canaria" to CANARY, "lanzarote" to CANARY, "arrecife" to CANARY,
        "fuerteventura" to CANARY, "la palma" to CANARY, "santa cruz de la palma" to CANARY, "el hierro" to CANARY,
        "la gomera" to CANARY, "santa cruz de tenerife" to CANARY, "canarias" to CANARY, "canary islands" to CANARY,
        "madrid" to MADRID, "barcelona" to MADRID, "malaga" to MADRID, "sevilla" to MADRID, "seville" to MADRID, "valencia" to MADRID,
        "bilbao" to MADRID, "palma" to MADRID, "palma de mallorca" to MADRID, "mallorca" to MADRID, "ibiza" to MADRID,
        "menorca" to MADRID, "alicante" to MADRID, "santiago de compostela" to MADRID, "asturias" to MADRID,
        "oviedo" to MADRID, "santander" to MADRID, "vigo" to MADRID, "a coruna" to MADRID, "la coruna" to MADRID,
        "granada" to MADRID, "jerez" to MADRID, "zaragoza" to MADRID, "vitoria" to MADRID, "murcia" to MADRID,
        "almeria" to MADRID, "badajoz" to MADRID, "melilla" to "Africa/Ceuta", "ceuta" to "Africa/Ceuta",
    )

    /** Zona del aeropuerto [code] o, si no se conoce, de la ciudad [name]; null si no se sabe. */
    fun zoneFor(code: String?, name: String?): java.time.ZoneId? {
        code?.trim()?.uppercase()?.let { byCode[it] }?.let { return java.time.ZoneId.of(it) }
        val key = name?.let(::normalize)?.takeIf { it.isNotEmpty() } ?: return null
        byName[key]?.let { return java.time.ZoneId.of(it) }
        return cityZones()[key]
    }

    /** Minúsculas, sin tildes ni espacios sobrantes: «Málaga» → «malaga». */
    fun normalize(text: String): String =
        java.text.Normalizer.normalize(text.trim().lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("\\s+"), " ")

    @Volatile private var cities: Map<String, java.time.ZoneId>? = null

    /** Nombre de ciudad de cada zona (en el idioma de la app, español e inglés) → zona. Vacío si no hay datos. */
    private fun cityZones(): Map<String, java.time.ZoneId> = cities ?: runCatching {
        val locales = listOf(
            runCatching { com.wakeagenda.app.i18n.appLocale() }.getOrDefault(java.util.Locale.getDefault()),
            java.util.Locale("es"),
            java.util.Locale.ENGLISH,
        ).distinct()
        val map = HashMap<String, java.time.ZoneId>()
        val ids = java.time.ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
        for (locale in locales) {
            val names = android.icu.text.TimeZoneNames.getInstance(android.icu.util.ULocale.forLocale(locale))
            for (id in ids) {
                val city = names.getExemplarLocationName(id)?.let(::normalize)?.takeIf { it.isNotEmpty() } ?: continue
                map.putIfAbsent(city, java.time.ZoneId.of(id))
            }
        }
        map as Map<String, java.time.ZoneId>
    }.getOrDefault(emptyMap()).also { cities = it }
}
