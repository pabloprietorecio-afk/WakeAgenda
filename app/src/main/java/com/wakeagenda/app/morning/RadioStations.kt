package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.tr

/** «País» de las emisoras internacionales (no se buscan en el directorio de ningún país). */
const val INTERNATIONAL = "INT"

/** Tipo de cadena: decide el icono que se muestra junto a ella. */
enum class RadioKind { News, Talk, Music, Public, Sports, Classical }

/** Una emisora; [search] es el nombre con el que se busca su emisión en el directorio. */
data class RadioStation(
    val name: String,
    val tagline: String,
    val url: String,
    val search: String = name,
    val kind: RadioKind = RadioKind.Music,
    /** País (ISO) en cuyo directorio se busca la emisión. */
    val country: String = "ES",
    /**
     * Emisiones oficiales conocidas (https), que se prueban antes de buscar en el directorio. Sirven para emisoras con
     * nombres parecidos («LOS40» y «LOS40 Classic»), donde el directorio podría devolver la que no es.
     */
    val streams: List<String> = emptyList(),
    /** Buscar también en el directorio si las emisiones fijadas fallan (no en las ediciones locales: daría otra ciudad). */
    val directory: Boolean = true,
)

/** Mismo nombre sin contar mayúsculas, tildes, espacios ni signos («Los 40» = «LOS40», pero no «LOS40 Classic»). */
internal fun sameStationName(a: String, b: String): Boolean = stationKey(a) == stationKey(b)

private fun stationKey(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "")
        .lowercase(java.util.Locale.ROOT)
        .filter { it.isLetterOrDigit() }

/** Emisión de StreamTheWorld (PRISA): AAC y MP3 de un mismo indicativo, según la lista de TDTChannels. */
private fun streamTheWorld(aac: String, mp3: String) = listOf(
    "https://playerservices.streamtheworld.com/api/livestream-redirect/$aac.aac",
    "https://playerservices.streamtheworld.com/api/livestream-redirect/$mp3.mp3",
)

/** Emisoras principales por país: España, Francia, Alemania e Italia. Para el resto devuelve null. */
object RadioStations {
    // Las principales y, detrás, el resto de emisoras de España (ver [RadioStationsExtra]); el buscador las encuentra.
    private val spain get() = spainMain + RadioStationsExtra.spain
    private val spainMain get() = listOf(
        RadioStation("Cadena SER", tr(
            "Información y tertulias",
            "News and talk shows",
            "Informations et débats",
            "Nachrichten und Talkshows",
            "Notizie e talk show",
            "ニュースとトーク番組",
        ), "https://cadenaser.com/", "Cadena SER", RadioKind.News),
        RadioStation("COPE", tr(
            "Información y actualidad",
            "News and current affairs",
            "Informations et actualité",
            "Nachrichten und Aktuelles",
            "Notizie e attualità",
            "ニュースと時事",
        ), "https://www.cope.es/", "COPE", RadioKind.News),
        RadioStation("Onda Cero", tr(
            "Noticias y entretenimiento",
            "News and entertainment",
            "Informations et divertissement",
            "Nachrichten und Unterhaltung",
            "Notizie e intrattenimento",
            "ニュースとエンタメ",
        ), "https://www.ondacero.es/", "Onda Cero", RadioKind.News),
        RadioStation("Radio Nacional (RNE)", tr(
            "La radio pública",
            "Public radio",
            "La radio publique",
            "Öffentlich-rechtlicher Rundfunk",
            "La radio pubblica",
            "公共ラジオ",
        ), "https://www.rtve.es/radio/", "Radio Nacional", RadioKind.Public),
        RadioStation("esRadio", tr(
            "Información y opinión",
            "News and opinion",
            "Informations et opinions",
            "Nachrichten und Meinung",
            "Notizie e opinioni",
            "ニュースと論評",
        ), "https://esradio.libertaddigital.com/", "esRadio", RadioKind.Talk),
        RadioStation("RAC1", tr(
            "Información en catalán",
            "News in Catalan",
            "Informations en catalan",
            "Nachrichten auf Katalanisch",
            "Notizie in catalano",
            "カタルーニャ語のニュース",
        ), "https://www.rac1.cat/", "RAC1", RadioKind.News),
        RadioStation("Radio Marca", tr(
            "Deporte y fútbol",
            "Sport and football",
            "Sport et football",
            "Sport und Fußball",
            "Sport e calcio",
            "スポーツとサッカー",
        ), "https://www.marca.com/radio.html", "Radio Marca", RadioKind.Sports),
        // Emisión oficial según la lista de TDTChannels (emisora de Madrid del Grupo Vaughan).
        RadioStation("Vaughan Radio", tr(
            "Aprende inglés escuchando",
            "Learn English by listening",
            "Apprends l’anglais en écoutant",
            "Englisch lernen beim Zuhören",
            "Impara l’inglese ascoltando",
            "聞いて学ぶ英語",
        ), "https://grupovaughan.com/vaughan-radio/", "Vaughan Radio", RadioKind.Talk,
            streams = listOf("https://vaughanradioweb.streaming-pro.com:8058/vaughanradio.mp3")),
        RadioStation("LOS40", tr(
            "Música: éxitos del momento",
            "Music: today's hits",
            "Musique\u00A0: les tubes du moment",
            "Musik: aktuelle Hits",
            "Musica: i successi del momento",
            "音楽：最新ヒット",
        ), "https://los40.com/", "LOS40", RadioKind.Music, streams = streamTheWorld("LOS40AAC", "LOS40")),
        RadioStation("LOS40 Classic", tr(
            "Éxitos de LOS40 de otras décadas",
            "LOS40 hits from past decades",
            "Les tubes de LOS40 des décennies passées",
            "LOS40-Hits vergangener Jahrzehnte",
            "Successi di LOS40 dei decenni passati",
            "LOS40 の懐かしのヒット曲",
        ), "https://los40.com/los40_classic/", "LOS40 Classic", RadioKind.Music,
            streams = streamTheWorld("LOS40_CLASSICAAC", "LOS40_CLASSIC")),
        RadioStation("LOS40 Dance", tr(
            "Música dance y electrónica",
            "Dance and electronic music",
            "Musique dance et électronique",
            "Dance- und elektronische Musik",
            "Musica dance ed elettronica",
            "ダンス・エレクトロニック",
        ), "https://los40.com/los40_dance/", "LOS40 Dance", RadioKind.Music,
            streams = streamTheWorld("LOS40_DANCEAAC", "LOS40_DANCE")),
        RadioStation("LOS40 Urban", tr(
            "Música urbana: reguetón, hip hop y R&B",
            "Urban music: reggaeton, hip hop and R&B",
            "Musique urbaine\u00A0: reggaeton, hip-hop et R&B",
            "Urban Music: Reggaeton, Hip-Hop und R&B",
            "Musica urban: reggaeton, hip hop e R&B",
            "アーバン：レゲトン、ヒップホップ、R&B",
        ), "https://los40.com/los40_urban/", "LOS40 Urban", RadioKind.Music,
            streams = streamTheWorld("LOS40_URBANAAC", "LOS40_URBAN")),
        RadioStation("Cadena 100", tr(
            "Música en español",
            "Spanish-language music",
            "Musique en espagnol",
            "Spanischsprachige Musik",
            "Musica in lingua spagnola",
            "スペイン語の音楽",
        ), "https://www.cadena100.es/", "Cadena 100", RadioKind.Music),
        RadioStation("Europa FM", tr(
            "Música y actualidad",
            "Music and current affairs",
            "Musique et actualité",
            "Musik und Aktuelles",
            "Musica e attualità",
            "音楽と時事",
        ), "https://www.europafm.com/", "Europa FM", RadioKind.Music),
        RadioStation("Cadena Dial", tr(
            "Música en español",
            "Spanish-language music",
            "Musique en espagnol",
            "Spanischsprachige Musik",
            "Musica in lingua spagnola",
            "スペイン語の音楽",
        ), "https://www.cadenadial.com/", "Cadena Dial", RadioKind.Music),
        RadioStation("Kiss FM", tr(
            "Pop y rock de siempre",
            "Classic pop and rock",
            "Pop et rock classiques",
            "Klassischer Pop und Rock",
            "Pop e rock classici",
            "クラシックなポップとロック",
        ), "https://kissfm.es/", "Kiss FM", RadioKind.Music),
        RadioStation("Rock FM", "Rock", "https://rockfm.fm/", "Rock FM", RadioKind.Music),
        RadioStation("M80 Radio", tr(
            "Los grandes éxitos de ayer",
            "Yesterday's greatest hits",
            "Les plus grands tubes d’hier",
            "Die größten Hits von gestern",
            "I più grandi successi di ieri",
            "往年の名曲",
        ), "https://m80radio.com/", "M80", RadioKind.Music),
        RadioStation("Radio 3 (RNE)", tr(
            "Música alternativa",
            "Alternative music",
            "Musique alternative",
            "Alternative-Musik",
            "Musica alternativa",
            "オルタナティブ",
        ), "https://www.rtve.es/radio/radio3/", "Radio 3", RadioKind.Music),
        RadioStation("Radio Clásica (RNE)", tr(
            "Música clásica",
            "Classical music",
            "Musique classique",
            "Klassische Musik",
            "Musica classica",
            "クラシック音楽",
        ), "https://www.rtve.es/radio/radio-clasica/", "Radio Clásica", RadioKind.Classical),
    )

    private val france get() = listOf(
        RadioStation("franceinfo", tr(
            "Información y actualidad",
            "News and current affairs",
            "Informations et actualité",
            "Nachrichten und Aktuelles",
            "Notizie e attualità",
            "ニュースと時事",
        ), "https://www.franceinfo.fr/", "franceinfo", RadioKind.News, "FR"),
        RadioStation("France Inter", tr(
            "Radio pública generalista",
            "General public radio",
            "Radio publique généraliste",
            "Allgemeines öffentlich-rechtliches Radio",
            "Radio pubblica generalista",
            "総合公共ラジオ",
        ), "https://www.radiofrance.fr/franceinter", "France Inter", RadioKind.Public, "FR"),
        RadioStation("France Culture", tr(
            "Cultura y música",
            "Culture and music",
            "Culture et musique",
            "Kultur und Musik",
            "Cultura e musica",
            "文化と音楽",
        ), "https://www.radiofrance.fr/franceculture", "France Culture", RadioKind.Talk, "FR"),
        RadioStation("France Musique", tr(
            "Música clásica",
            "Classical music",
            "Musique classique",
            "Klassische Musik",
            "Musica classica",
            "クラシック音楽",
        ), "https://www.radiofrance.fr/francemusique", "France Musique", RadioKind.Classical, "FR"),
        RadioStation("RTL", tr(
            "Información y actualidad",
            "News and current affairs",
            "Informations et actualité",
            "Nachrichten und Aktuelles",
            "Notizie e attualità",
            "ニュースと時事",
        ), "https://www.rtl.fr/", "RTL", RadioKind.News, "FR"),
        RadioStation("Europe 1", tr(
            "Tertulias y debate",
            "Talk and debate",
            "Débats et société",
            "Gespräche und Debatten",
            "Dibattiti e approfondimenti",
            "トークと討論",
        ), "https://www.europe1.fr/", "Europe 1", RadioKind.Talk, "FR"),
        RadioStation("RMC", tr(
            "Información y deporte",
            "News and sport",
            "Infos et sport",
            "Nachrichten und Sport",
            "Notizie e sport",
            "ニュースとスポーツ",
        ), "https://rmc.bfmtv.com/", "RMC", RadioKind.Sports, "FR"),
        RadioStation("NRJ", tr(
            "Pop y éxitos del momento",
            "Pop and current hits",
            "Pop et tubes du moment",
            "Pop und aktuelle Hits",
            "Pop e successi del momento",
            "ポップと最新ヒット",
        ), "https://www.nrj.fr/", "NRJ", RadioKind.Music, "FR"),
        RadioStation("Nostalgie", tr(
            "Los grandes éxitos de ayer y de hoy",
            "Hits from yesterday and today",
            "Les tubes d’hier et d’aujourd’hui",
            "Hits von gestern und heute",
            "Successi di ieri e di oggi",
            "昔と今のヒット曲",
        ), "https://www.nostalgie.fr/", "Nostalgie", RadioKind.Music, "FR"),
        RadioStation("Radio Classique", tr(
            "Música clásica",
            "Classical music",
            "Musique classique",
            "Klassische Musik",
            "Musica classica",
            "クラシック音楽",
        ), "https://www.radioclassique.fr/", "Radio Classique", RadioKind.Classical, "FR"),
        RadioStation("FIP", tr(
            "Música ecléctica",
            "Eclectic music",
            "Musique éclectique",
            "Eklektische Musik",
            "Musica eclettica",
            "多彩な音楽",
        ), "https://www.radiofrance.fr/fip", "FIP", RadioKind.Music, "FR"),
    )

    private val germany get() = listOf(
        RadioStation("Deutschlandfunk", tr(
            "Información y actualidad",
            "News and current affairs",
            "Informations et actualité",
            "Nachrichten und Aktuelles",
            "Notizie e attualità",
            "ニュースと時事",
        ), "https://www.deutschlandfunk.de/", "Deutschlandfunk", RadioKind.News, "DE"),
        RadioStation("Deutschlandfunk Kultur", tr(
            "Cultura y música",
            "Culture and music",
            "Culture et musique",
            "Kultur und Musik",
            "Cultura e musica",
            "文化と音楽",
        ), "https://www.deutschlandfunkkultur.de/", "Deutschlandfunk Kultur", RadioKind.Talk, "DE"),
        RadioStation("WDR 2", tr(
            "Radio pública generalista",
            "General public radio",
            "Radio publique généraliste",
            "Allgemeines öffentlich-rechtliches Radio",
            "Radio pubblica generalista",
            "総合公共ラジオ",
        ), "https://www1.wdr.de/radio/wdr2/", "WDR 2", RadioKind.Public, "DE"),
        RadioStation("SWR3", tr(
            "Pop y éxitos del momento",
            "Pop and current hits",
            "Pop et tubes du moment",
            "Pop und aktuelle Hits",
            "Pop e successi del momento",
            "ポップと最新ヒット",
        ), "https://www.swr3.de/", "SWR3", RadioKind.Music, "DE"),
        RadioStation("Bayern 3", tr(
            "Pop y éxitos del momento",
            "Pop and current hits",
            "Pop et tubes du moment",
            "Pop und aktuelle Hits",
            "Pop e successi del momento",
            "ポップと最新ヒット",
        ), "https://www.br.de/radio/bayern3/", "Bayern 3", RadioKind.Music, "DE"),
        RadioStation("NDR 2", tr(
            "Radio pública generalista",
            "General public radio",
            "Radio publique généraliste",
            "Allgemeines öffentlich-rechtliches Radio",
            "Radio pubblica generalista",
            "総合公共ラジオ",
        ), "https://www.ndr.de/ndr2/", "NDR 2", RadioKind.Public, "DE"),
        RadioStation("1LIVE", tr(
            "Pop, Rock und Charts",
            "Pop, rock and charts",
            "Pop, rock et hit-parade",
            "Pop, Rock und Charts",
            "Pop, rock e classifiche",
            "ポップ、ロック、チャート",
        ), "https://www1.wdr.de/radio/1live/", "1LIVE", RadioKind.Music, "DE"),
        RadioStation("Antenne Bayern", tr(
            "Rock y pop",
            "Rock and pop",
            "Rock et pop",
            "Rock und Pop",
            "Rock e pop",
            "ロックとポップ",
        ), "https://www.antenne.de/", "Antenne Bayern", RadioKind.Music, "DE"),
        RadioStation("radioeins", tr(
            "Musik und Wort aus Berlin",
            "Music and talk from Berlin",
            "Musique et paroles de Berlin",
            "Musik und Wort aus Berlin",
            "Musica e parole da Berlino",
            "ベルリン発の音楽とトーク",
        ), "https://www.radioeins.de/", "radioeins", RadioKind.Music, "DE"),
        RadioStation("Klassik Radio", tr(
            "Música clásica",
            "Classical music",
            "Musique classique",
            "Klassische Musik",
            "Musica classica",
            "クラシック音楽",
        ), "https://www.klassikradio.de/", "Klassik Radio", RadioKind.Classical, "DE"),
        RadioStation("BR-Klassik", tr(
            "Música clásica",
            "Classical music",
            "Musique classique",
            "Klassische Musik",
            "Musica classica",
            "クラシック音楽",
        ), "https://www.br-klassik.de/", "BR-KLASSIK", RadioKind.Classical, "DE"),
    )

    private val italy get() = listOf(
        RadioStation("Rai Radio 1", tr(
            "Información y actualidad",
            "News and current affairs",
            "Informations et actualité",
            "Nachrichten und Aktuelles",
            "Notizie e attualità",
            "ニュースと時事",
        ), "https://www.raiplaysound.it/radio1", "Rai Radio 1", RadioKind.News, "IT"),
        RadioStation("Rai Radio 2", tr(
            "Radio pública generalista",
            "General public radio",
            "Radio publique généraliste",
            "Allgemeines öffentlich-rechtliches Radio",
            "Radio pubblica generalista",
            "総合公共ラジオ",
        ), "https://www.raiplaysound.it/radio2", "Rai Radio 2", RadioKind.Public, "IT"),
        RadioStation("Rai Radio 3", tr(
            "Música clásica",
            "Classical music",
            "Musique classique",
            "Klassische Musik",
            "Musica classica",
            "クラシック音楽",
        ), "https://www.raiplaysound.it/radio3", "Rai Radio 3", RadioKind.Classical, "IT"),
        RadioStation("Radio 24", tr(
            "Información y actualidad",
            "News and current affairs",
            "Informations et actualité",
            "Nachrichten und Aktuelles",
            "Notizie e attualità",
            "ニュースと時事",
        ), "https://www.radio24.ilsole24ore.com/", "Radio 24", RadioKind.News, "IT"),
        RadioStation("RTL 102.5", tr(
            "Pop y éxitos del momento",
            "Pop and current hits",
            "Pop et tubes du moment",
            "Pop und aktuelle Hits",
            "Pop e successi del momento",
            "ポップと最新ヒット",
        ), "https://www.rtl.it/", "RTL 102.5", RadioKind.Music, "IT"),
        RadioStation("Radio Deejay", tr(
            "Pop y éxitos del momento",
            "Pop and current hits",
            "Pop et tubes du moment",
            "Pop und aktuelle Hits",
            "Pop e successi del momento",
            "ポップと最新ヒット",
        ), "https://www.deejay.it/radio/", "Radio Deejay", RadioKind.Music, "IT"),
        RadioStation("Radio Italia", tr(
            "Solo musica italiana",
            "Italian music only",
            "Uniquement de la musique italienne",
            "Nur italienische Musik",
            "Solo musica italiana",
            "イタリアの音楽だけ",
        ), "https://www.radioitalia.it/", "Radio Italia", RadioKind.Music, "IT"),
        RadioStation("Radio 105", tr(
            "Los grandes éxitos de ayer y de hoy",
            "Hits from yesterday and today",
            "Les tubes d’hier et d’aujourd’hui",
            "Hits von gestern und heute",
            "Successi di ieri e di oggi",
            "昔と今のヒット曲",
        ), "https://www.105.net/", "Radio 105", RadioKind.Music, "IT"),
        RadioStation("Radio Capital", tr(
            "Rock y pop",
            "Rock and pop",
            "Rock et pop",
            "Rock und Pop",
            "Rock e pop",
            "ロックとポップ",
        ), "https://www.capital.it/", "Radio Capital", RadioKind.Music, "IT"),
        RadioStation("Virgin Radio", tr(
            "Rock",
            "Rock",
            "Rock",
            "Rock",
            "Rock",
            "ロック",
        ), "https://www.virginradio.it/", "Virgin Radio", RadioKind.Music, "IT"),
    )

    /** Todas las emisoras de las listas propias (España, Francia, Alemania, Italia e internacionales). */
    fun everywhere(): List<RadioStation> = spain + france + germany + italy + RadioInternationalData.stations

    fun forCountry(countryCode: String?): List<RadioStation>? = when (countryCode?.uppercase()) {
        "ES" -> spain
        "FR" -> france
        "DE" -> germany
        "IT" -> italy
        else -> null
    }
}

/** Paso a la emisora anterior o siguiente (flechas del aviso y de los auriculares). Lógica pura. */
object RadioQueue {
    /**
     * Nombre de la emisora a [step] posiciones (+1 siguiente, -1 anterior) de [current] en [queue], dando la vuelta al
     * llegar al final. Si [current] no está en la cola, la primera (hacia delante) o la última (hacia atrás).
     */
    fun step(queue: List<String>, current: String?, step: Int): String? {
        if (queue.isEmpty()) return null
        val i = queue.indexOf(current)
        if (i < 0) return if (step >= 0) queue.first() else queue.last()
        return queue[Math.floorMod(i + step, queue.size)]
    }

    /** Si tiene sentido mostrar las flechas: hay al menos otra emisora a la que pasar. */
    fun canStep(queue: List<String>, current: String?): Boolean =
        queue.size >= 2 || (queue.size == 1 && queue[0] != current)
}
