package com.wakeagenda.app.domain.model

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Una fila de la lista de eventos con formato «Programación»: cabecera de mes, semana o día con sus eventos. */
sealed interface ScheduleRow {
    /** Cabecera ilustrada del mes. */
    data class Month(val month: YearMonth) : ScheduleRow

    /** Rótulo de una semana («16 – 22 nov»), o de varias semanas seguidas sin eventos agrupadas en una sola fila. */
    data class Week(val start: LocalDate, val end: LocalDate) : ScheduleRow

    /**
     * Un día con eventos (los de todo el día primero, luego por hora). En el día de hoy, [nowIndex] dice delante de qué
     * evento va la línea de «ahora» (igual al número de eventos si todos han empezado ya); en los demás días es null.
     */
    data class Day(val date: LocalDate, val events: List<Event>, val nowIndex: Int? = null) : ScheduleRow
}

/** Lógica pura (comprobable) de la lista de eventos en formato «Programación», al estilo de Google Calendar. */
object EventSchedule {

    /** Más semanas vacías seguidas que estas se agrupan en un solo rótulo («16 nov – 13 dic»). */
    const val MAX_SEPARATE_EMPTY_WEEKS = 4

    /**
     * Filas para [events] (ya filtrados y ordenados, como los da [EventListing.build]). Cada evento sale el día en que
     * empieza. Antes del primer día de cada semana va su rótulo; las semanas sin nada salen como rótulos sueltos. Cada
     * mes empieza con su cabecera.
     */
    fun build(events: List<Event>, zone: ZoneId, today: LocalDate, nowMillis: Long): List<ScheduleRow> {
        if (events.isEmpty()) return emptyList()
        val byDay = events.groupBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }.toSortedMap()
        val rows = mutableListOf<ScheduleRow>()
        var month: YearMonth? = null
        var week: LocalDate? = null
        fun ensureMonth(m: YearMonth) {
            if (m != month) {
                rows += ScheduleRow.Month(m)
                month = m
            }
        }
        for ((date, dayEvents) in byDay) {
            val monday = mondayOf(date)
            if (monday != week) {
                val previous = week
                if (previous != null) {
                    val gap = ChronoUnit.WEEKS.between(previous, monday) - 1
                    if (gap in 1..MAX_SEPARATE_EMPTY_WEEKS) {
                        for (k in 1..gap) {
                            val start = previous.plusWeeks(k)
                            ensureMonth(YearMonth.from(start))
                            rows += ScheduleRow.Week(start, start.plusDays(6))
                        }
                    } else if (gap > MAX_SEPARATE_EMPTY_WEEKS) {
                        val start = previous.plusWeeks(1)
                        ensureMonth(YearMonth.from(start))
                        rows += ScheduleRow.Week(start, monday.minusDays(1))
                    }
                }
                // La semana con eventos va en el mes de su primer evento (no en el del lunes, que puede ser el anterior).
                ensureMonth(YearMonth.from(date))
                rows += ScheduleRow.Week(monday, monday.plusDays(6))
                week = monday
            }
            ensureMonth(YearMonth.from(date))
            val sorted = dayEvents.sortedWith(compareBy<Event>({ !it.allDay }, { it.startMillis }))
            val nowIndex = if (date == today) {
                sorted.indexOfFirst { !it.allDay && it.startMillis > nowMillis }.let { if (it < 0) sorted.size else it }
            } else null
            rows += ScheduleRow.Day(date, sorted, nowIndex)
        }
        return rows
    }

    fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}

/** Ilustración que acompaña a un evento (en la lista y de fondo en su ficha), según su título o su categoría. */
enum class EventArt {
    DELIVERY, BIRTHDAY, DINNER, FEAST, TRAVEL, HEALTH, WORK,
    PERSONAL, FAMILY, STUDY, HOLIDAY, CAR, TIME_CHANGE, SPORT, SHOW, PET, SHOPPING, HOME, ADMIN, BEAUTY,

    /** Solo en las notas: el tema universal (tablero de pósits), una idea y llamar o escribir a alguien. */
    NOTE, IDEA, CONTACT,
}

object EventArtPicker {

    private fun normalized(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /** Palabras de un tema: [prefixes] admiten plurales y derivados, [exact] solo la palabra tal cual, [phrases] varias seguidas. */
    private class Words(
        val prefixes: List<String> = emptyList(),
        val exact: List<String> = emptyList(),
        val phrases: List<String> = emptyList(),
        val japanese: List<String> = emptyList(),
    ) {
        fun matches(tokens: List<String>, joined: String, original: String): Boolean =
            prefixes.any { p -> tokens.any { it.startsWith(p) } } ||
                exact.any { it in tokens } ||
                phrases.any { joined.contains(" $it ") } ||
                japanese.any { original.contains(it) }
    }

    // El orden importa: lo más concreto primero (una cena de Navidad es una cena, un festivo antes que una fiesta, la
    // peluquería canina antes que la de personas…).
    private val themes: List<Pair<EventArt, Words>> = listOf(
        EventArt.TIME_CHANGE to Words(
            exact = listOf("dst", "zeitumstellung", "sommerzeit", "winterzeit"),
            phrases = listOf(
                "cambio de hora", "cambio horario", "cambio de horario", "horario de verano", "horario de invierno",
                "daylight saving", "clocks go back", "clocks go forward", "clocks change", "summer time", "winter time",
                "changement d heure", "changement d horaire", "heure d ete", "heure d hiver",
                "ora legale", "ora solare", "cambio dell ora", "cambio d ora",
            ),
            japanese = listOf("夏時間", "サマータイム", "時刻変更"),
        ),
        EventArt.DINNER to Words(
            prefixes = listOf("reserva", "restaura", "cena", "comida", "almuerzo", "desayuno", "tapeo", "dinner", "lunch", "brunch", "breakfast", "dejeuner", "abendessen", "mittagessen", "fruhstuck", "pranzo", "ristorante", "colazione"),
            exact = listOf("diner", "cenar"),
            japanese = listOf("ディナー", "ランチ", "レストラン", "予約", "食事"),
        ),
        EventArt.BIRTHDAY to Words(
            prefixes = listOf("cumplea", "birthday", "anniversaire", "geburtstag", "compleann"),
            exact = listOf("cumple", "cumples", "bday"),
            japanese = listOf("誕生日"),
        ),
        EventArt.HOLIDAY to Words(
            prefixes = listOf("festivo", "feriado", "holiday", "feiertag", "festivita", "inmaculada", "immacolata", "hispanidad", "epifania", "toussaint", "armistice", "ferragosto", "ognissanti", "fronleichnam", "himmelfahrt", "pfingst", "karfreitag", "ostermontag", "neujahr"),
            exact = listOf("ferie", "navidad", "nochebuena", "nochevieja", "christmas", "noel", "weihnachten", "natale", "reyes", "pascua", "easter"),
            phrases = listOf(
                "dia de la constitucion", "fiesta nacional", "todos los santos", "asuncion de la virgen", "dia del trabajo",
                "dia del trabajador", "fiesta del trabajo", "viernes santo", "jueves santo", "lunes de pascua", "ano nuevo",
                "san jose", "santiago apostol", "dia de la comunidad", "dia de andalucia", "dia de canarias", "diada",
                "new year", "independence day", "labor day", "labour day", "memorial day", "boxing day", "good friday",
                "jour de l an", "fete nationale", "fete du travail", "jour ferie", "tag der deutschen einheit", "tag der arbeit",
                "festa della repubblica", "festa della liberazione", "festa dei lavoratori", "santo stefano",
            ),
            japanese = listOf("祝日", "休日", "元日", "建国記念", "天皇誕生日", "憲法記念日", "敬老の日", "文化の日", "勤労感謝", "昭和の日", "みどりの日", "こどもの日", "海の日", "山の日", "春分", "秋分"),
        ),
        EventArt.DELIVERY to Words(
            prefixes = listOf("entrega", "pedido", "paquet", "envio", "recogida", "mensajer", "delivery", "parcel", "package", "shipment", "livraison", "colis", "lieferung", "paket", "consegna", "pacco", "spedizion", "amazon", "correos"),
            exact = listOf("dhl", "seur", "mrw", "gls", "fedex"),
            japanese = listOf("配達", "荷物", "宅配"),
        ),
        EventArt.CAR to Words(
            prefixes = listOf("coche", "mecanic", "neumatic", "motocic", "vehicul", "chapista", "werkstatt", "reifen", "tagliando", "pneu", "garage", "garaje", "mechanic", "tyre", "tire"),
            exact = listOf("itv", "moto", "motos", "auto", "autos", "car", "tuv", "kfz", "gomme", "carrozzeria", "officina"),
            phrases = listOf("cambio de aceite", "cambio aceite", "lavado de coche", "revision del coche", "controle technique", "oil change", "car wash", "revisione auto"),
            japanese = listOf("車検", "整備", "タイヤ", "洗車"),
        ),
        EventArt.PET to Words(
            prefixes = listOf("veterinari", "perro", "perra", "gato", "gata", "mascota", "cachorr", "tierarzt", "katze", "gatto", "veterinaire", "chien", "puppy", "kitten"),
            exact = listOf("vet", "dog", "cat", "pet", "pets", "cane", "hund", "hunde"),
            phrases = listOf("peluqueria canina"),
            japanese = listOf("動物病院", "犬", "猫", "ペット"),
        ),
        EventArt.HEALTH to Words(
            prefixes = listOf("medic", "dentist", "doctor", "hospital", "clinic", "analisis", "fisio", "pediatra", "oculista", "oftalmolog", "dermatolog", "ginecolog", "traumatolog", "vacuna", "farmacia", "physio", "arzt", "zahnarzt", "krankenhaus", "ospedale", "hopital", "dentiste", "medecin", "kine", "psicolog", "terapia"),
            exact = listOf("gp", "dr", "ambulatorio"),
            phrases = listOf("centro de salud", "revision medica"),
            japanese = listOf("病院", "歯医者", "診察", "健診", "クリニック"),
        ),
        EventArt.TRAVEL to Words(
            prefixes = listOf("vuelo", "viaje", "aeropuerto", "hotel", "flight", "airport", "voyage", "aeroport", "flug", "reise", "flughafen", "volo", "viaggio", "aeroporto", "treno", "crucero", "cruise", "vacacion", "vacation", "urlaub", "vacanz"),
            exact = listOf("tren", "train", "vol", "zug", "renfe", "ryanair", "iberia", "vueling"),
            japanese = listOf("旅行", "飛行機", "空港", "新幹線", "ホテル"),
        ),
        EventArt.SPORT to Words(
            prefixes = listOf("gimnasi", "entren", "futbol", "padel", "tenis", "baloncesto", "correr", "running", "maraton", "yoga", "pilates", "piscina", "natacion", "ciclismo", "crossfit", "spinning", "senderismo", "workout", "training", "football", "soccer", "tennis", "swim", "cycling", "hike", "hiking", "fussball", "schwimm", "turnier", "palestra", "allenament", "calcio", "partita", "nuoto", "golf", "marathon"),
            exact = listOf("gym", "partido", "carrera", "match", "run", "bici", "sport", "deporte", "piscine", "foot", "basket"),
            japanese = listOf("ジム", "試合", "ヨガ", "サッカー", "テニス", "ランニング", "練習"),
        ),
        EventArt.SHOW to Words(
            prefixes = listOf("cine", "pelicula", "concierto", "teatro", "musical", "espectaculo", "museo", "exposicion", "monologo", "movie", "cinema", "theatre", "theater", "museum", "exhibition", "spectacle", "musee", "kino", "konzert", "ausstellung", "mostra"),
            exact = listOf("show", "gig", "festival", "opera", "concert", "concerts", "concerto"),
            japanese = listOf("映画", "コンサート", "劇場", "美術館", "ライブ", "博物館"),
        ),
        EventArt.STUDY to Words(
            prefixes = listOf("examen", "clase", "colegio", "escuela", "instituto", "universidad", "facultad", "curso", "tutoria", "matricula", "deberes", "exam", "lecture", "homework", "ecole", "schule", "prufung", "klausur", "vorlesung", "esame", "lezione", "scuola", "universita", "biblioteca", "library"),
            exact = listOf("cole", "class", "school", "cours", "course", "uni"),
            phrases = listOf("reunion de padres"),
            japanese = listOf("試験", "授業", "学校", "大学", "塾"),
        ),
        EventArt.BEAUTY to Words(
            prefixes = listOf("peluquer", "barber", "manicur", "pedicur", "estetica", "depilacion", "masaje", "hairdress", "haircut", "massage", "coiffeur", "coiffure", "friseur", "parrucchier", "barbier", "estetist"),
            exact = listOf("spa", "nails"),
            phrases = listOf("corte de pelo"),
            japanese = listOf("美容院", "散髪", "マッサージ", "ネイル"),
        ),
        EventArt.SHOPPING to Words(
            prefixes = listOf("compra", "supermercado", "mercadona", "carrefour", "rebajas", "shopping", "groceries", "grocery", "einkauf", "supermarkt", "spesa", "supermercato", "saldi", "soldes", "achats", "mercado"),
            exact = listOf("super", "lidl", "aldi", "ikea", "mall", "courses"),
            phrases = listOf("black friday"),
            japanese = listOf("買い物", "スーパー", "ショッピング"),
        ),
        EventArt.HOME to Words(
            prefixes = listOf("mudanza", "fontaner", "electricista", "reforma", "limpieza", "caldera", "calefaccion", "pintor", "cerrajer", "persiana", "plumber", "electrician", "cleaning", "boiler", "demenagement", "plombier", "umzug", "handwerker", "klempner", "reinigung", "trasloco", "idraulico", "pulizi", "termostato", "lavavajillas", "lavadora"),
            exact = listOf("moving", "menage", "obras", "butano"),
            phrases = listOf("aire acondicionado", "revision del gas", "revision de gas"),
            japanese = listOf("引っ越し", "修理", "掃除"),
        ),
        EventArt.ADMIN to Words(
            prefixes = listOf("banco", "hacienda", "declaracion", "notari", "gestori", "ayuntamiento", "seguro", "pasaporte", "recibo", "factura", "impuesto", "juzgado", "abogad", "tramite", "notary", "insurance", "passport", "invoice", "banque", "impot", "notaire", "assurance", "passeport", "mairie", "steuer", "notar", "versicherung", "finanzamt", "reisepass", "rathaus", "assicurazion", "passaporto", "notaio", "certificado"),
            exact = listOf("dni", "nie", "renta", "pago", "bank", "tax", "taxes", "banca", "tasse"),
            phrases = listOf("cita previa"),
            japanese = listOf("銀行", "税", "役所", "保険"),
        ),
        EventArt.FEAST to Words(
            prefixes = listOf("fiesta", "celebra", "thanksgiving", "party", "feier", "festa", "boda", "wedding", "mariage", "hochzeit", "matrimonio", "aniversario", "anniversary"),
            exact = listOf("fete"),
            phrases = listOf("accion de gracias", "accion gracias"),
            japanese = listOf("パーティ", "クリスマス", "結婚式"),
        ),
        EventArt.WORK to Words(
            prefixes = listOf("reunion", "meeting", "entrevista", "interview", "oficina", "conferencia", "conference", "besprechung", "riunione", "colloquio", "entretien", "webinar"),
            exact = listOf("office", "zoom", "teams", "call"),
            japanese = listOf("会議", "打ち合わせ", "面接"),
        ),
        // La familia, la última: «cena con mamá» es una cena; «avisar a mamá», familia.
        EventArt.FAMILY to Words(
            prefixes = listOf("abuel", "herman", "suegr", "cunad", "sobrin", "nieto", "nieta", "familia", "grandm", "grandp", "grandad", "granny", "famille", "grand-mere", "grand-pere", "familie", "schwester", "bruder", "schwieger", "famiglia", "sorell", "fratell", "nonn", "suocer", "cognat", "nipot"),
            exact = listOf(
                "mama", "mami", "papa", "papi", "madre", "padre", "padres", "hijo", "hija", "hijos", "hijas", "tio", "tia", "tios", "tias", "primo", "prima", "primos", "primas", "peques", "ninos",
                "mom", "mum", "mommy", "mummy", "dad", "daddy", "mother", "father", "parents", "sister", "brother", "daughter", "aunt", "uncle", "cousin", "kids", "family",
                "maman", "mere", "pere", "soeur", "frere", "fils", "fille", "tante", "oncle", "cousine", "enfants",
                "mutter", "vater", "mami", "eltern", "sohn", "tochter", "onkel", "oma", "opa", "kinder",
                "mamma", "babbo", "genitori", "figlio", "figlia", "figli", "zia", "zio", "cugino", "cugina", "bambini",
            ),
            japanese = listOf("家族", "お母さん", "お父さん", "母", "父", "祖母", "祖父", "おばあちゃん", "おじいちゃん", "兄", "姉", "弟", "妹", "息子", "娘"),
        ),
    )

    /** Temas que solo se buscan en las notas (después de los de los eventos). */
    private val noteThemes: List<Pair<EventArt, Words>> = listOf(
        // Lista de la compra sin decir «comprar»: «leche, huevos, pan».
        EventArt.SHOPPING to Words(
            prefixes = listOf(
                "huevo", "tomate", "patata", "manzana", "platano", "naranja", "yogur", "galleta", "cereal", "verdura", "fruta", "lechuga", "cebolla", "zanahoria",
                "detergente", "champu", "jamon", "queso", "pescado", "pollo", "carne", "harina", "azucar", "aceite", "arroz", "legumbre", "garbanzo", "lenteja",
                "mantequilla", "papel higienico", "suavizante", "lejia", "servilleta", "tomato", "potato", "banana", "cheese", "butter", "yoghurt", "yogurt", "vegetable",
                "pomme", "fromage", "beurre", "legume", "kartoffel", "tomate", "kase", "butter", "gemuse", "pomodor", "formaggi", "verdur", "burro",
            ),
            exact = listOf("leche", "pan", "cafe", "agua", "sal", "milk", "eggs", "egg", "bread", "lait", "oeufs", "pain", "milch", "eier", "brot", "latte", "uova", "pane"),
            japanese = listOf("牛乳", "卵", "パン", "野菜", "果物", "トマト", "お米"),
        ),
        EventArt.CONTACT to Words(
            prefixes = listOf("llamar", "llama", "telefon", "whatsapp", "mensaje", "correo", "email", "e-mail", "contestar", "responder", "avisar", "avisa", "escribir", "phone", "message", "appeler", "telephon", "anrufen", "anruf", "nachricht", "chiamare", "chiama", "messaggio", "rispondere", "scrivere"),
            exact = listOf("mail", "sms", "text", "reply", "ring"),
            phrases = listOf("mandar un mensaje", "send a message"),
            japanese = listOf("電話", "メール", "連絡", "返信", "ライン"),
        ),
        EventArt.IDEA to Words(
            prefixes = listOf("idea", "ocurrencia", "inventar", "invento", "brainstorm", "idee", "einfall", "pensar", "think"),
            phrases = listOf("lluvia de ideas"),
            japanese = listOf("アイデア", "アイディア", "思いつき"),
        ),
    )

    private fun tokensOf(text: String): List<String> = normalized(text).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /** El primer tema de los eventos cuyas palabras aparecen en [text], o null si ninguno encaja. */
    fun match(text: String, skipDelivery: Boolean = false): EventArt? {
        val tokens = tokensOf(text)
        val joined = " " + tokens.joinToString(" ") + " "
        for ((art, words) in themes) {
            if (art == EventArt.DELIVERY && skipDelivery) continue
            if (words.matches(tokens, joined, text)) return art
        }
        // «Taller» suelto (o «Taller Pepe») es el del coche; «Taller de cerámica» no.
        val taller = tokens.indexOf("taller")
        if (taller >= 0 && tokens.getOrNull(taller + 1) !in listOf("de", "del", "para", "sobre")) return EventArt.CAR
        return null
    }

    /**
     * El dibujo de una nota: el del tema de los eventos que encaje («avisar a mamá» → familia, «comprar tomates» →
     * compras…), si no, uno de los de notas (lista de la compra sin «comprar», llamar o escribir a alguien, una idea) y,
     * si nada encaja, el universal (tablero de pósits).
     */
    fun pickForNote(text: String): EventArt {
        val tokens = tokensOf(text)
        val joined = " " + tokens.joinToString(" ") + " "
        match(text)?.let { art ->
            // «Call mom»: en una nota es la familia, no una llamada de trabajo.
            if (art == EventArt.WORK && "call" in tokens && themes.first { it.first == EventArt.FAMILY }.second.matches(tokens, joined, text)) {
                return EventArt.FAMILY
            }
            return art
        }
        for ((art, words) in noteThemes) if (words.matches(tokens, joined, text)) return art
        return EventArt.NOTE
    }

    /**
     * La ilustración de un evento: la del primer tema cuyas palabras aparecen en el título y, si ninguno encaja, la de
     * su categoría. Todos los eventos tienen una.
     */
    fun pick(title: String, category: EventCategory): EventArt {
        if (category == EventCategory.BIRTHDAY) return EventArt.BIRTHDAY
        // «Entrega» en trabajo o estudios es una fecha de entrega, no un paquete.
        val workLike = category == EventCategory.WORK || category == EventCategory.STUDIES
        match(title, skipDelivery = workLike)?.let { return it }
        return when (category) {
            EventCategory.TRAVEL -> EventArt.TRAVEL
            EventCategory.HEALTH -> EventArt.HEALTH
            EventCategory.WORK -> EventArt.WORK
            EventCategory.STUDIES -> EventArt.STUDY
            EventCategory.FAMILY -> EventArt.FAMILY
            EventCategory.ANNIVERSARY -> EventArt.FEAST
            EventCategory.BIRTHDAY -> EventArt.BIRTHDAY
            EventCategory.PERSONAL -> EventArt.PERSONAL
        }
    }
}

/** Estación (hemisferio norte) de un mes, para la ilustración de su cabecera. */
enum class Season { WINTER, SPRING, SUMMER, AUTUMN }

fun seasonOf(month: YearMonth): Season = when (month.monthValue) {
    12, 1, 2 -> Season.WINTER
    3, 4, 5 -> Season.SPRING
    6, 7, 8 -> Season.SUMMER
    else -> Season.AUTUMN
}
