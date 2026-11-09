package com.wakeagenda.app.weather

import com.wakeagenda.app.i18n.AppLanguage

/**
 * Descripción de un sitio a partir de OpenStreetMap en francés, alemán, italiano y japonés. Es una frase corta con el tipo
 * de sitio, la dirección y lo que consta (terraza, horario, teléfono, web). La dirección va al final con su propia
 * etiqueta para no depender del género gramatical de cada tipo de sitio.
 */
internal object OsmDescriptions {

    private class Texts(
        val types: Map<String, String>,
        val cuisines: Map<String, String>,
        /** «cuisine italienne» → plantilla con la cocina: recibe el adjetivo o nombre de la cocina. */
        val kitchen: (String) -> String,
        val isA: String,
        val address: String,
        val has: String,
        val features: List<String>,
        val hours: String,
        val phone: String,
        val web: String,
        val days: Map<String, String>,
        /** Primera frase («X est un café…»); en japonés el orden cambia («Xは…カフェです。»). */
        val sentence: (name: String, label: String, kind: String) -> String = { n, l, k -> "$n $isA $l$k." },
        /** Fin de frase («.», o «。» en japonés) y separador entre frases. */
        val stop: String = ".",
        val join: String = " ",
        /** Separador de listas («, » o «、»). */
        val comma: String = ", ",
    )

    private val french = Texts(
        types = mapOf(
            "cafe" to "un café", "bar" to "un bar", "restaurant" to "un restaurant", "pub" to "un pub",
            "fast_food" to "un restaurant de restauration rapide", "ice_cream" to "un glacier", "bakery" to "une boulangerie",
            "pastry" to "une pâtisserie", "confectionery" to "une confiserie", "cinema" to "un cinéma",
            "theatre" to "un théâtre", "museum" to "un musée", "gallery" to "une galerie d’art", "park" to "un parc",
            "garden" to "un jardin", "nature_reserve" to "une réserve naturelle", "hotel" to "un hôtel",
            "hostel" to "une auberge de jeunesse", "guest_house" to "une maison d’hôtes", "spa" to "un spa",
            "bowling_alley" to "un bowling", "nightclub" to "une boîte de nuit", "biergarten" to "une brasserie de plein air",
            "florist" to "un fleuriste", "gift" to "une boutique de cadeaux", "books" to "une librairie",
        ),
        cuisines = mapOf(
            "spanish" to "espagnole", "regional" to "régionale", "italian" to "italienne", "mediterranean" to "méditerranéenne",
            "japanese" to "japonaise", "chinese" to "chinoise", "mexican" to "mexicaine", "indian" to "indienne",
            "french" to "française", "american" to "américaine", "asian" to "asiatique", "greek" to "grecque",
            "vegetarian" to "végétarienne", "tapas" to "de tapas", "burger" to "de hamburgers", "pizza" to "de pizza",
            "sushi" to "de sushi", "seafood" to "de fruits de mer", "steak_house" to "de grillades",
        ),
        kitchen = { if (it.startsWith("de ")) " $it" else " de cuisine $it" },
        isA = "est",
        address = "Adresse :",
        has = "Dispose de :",
        features = listOf("terrasse", "vente à emporter", "livraison à domicile", "options végétariennes", "options véganes", "accès pour fauteuil roulant"),
        hours = "Horaires :",
        phone = "Téléphone :",
        web = "Site web :",
        days = mapOf("Mo" to "lun", "Tu" to "mar", "We" to "mer", "Th" to "jeu", "Fr" to "ven", "Sa" to "sam", "Su" to "dim", "PH" to "jours fériés", "off" to "fermé"),
    )

    private val german = Texts(
        types = mapOf(
            "cafe" to "ein Café", "bar" to "eine Bar", "restaurant" to "ein Restaurant", "pub" to "ein Pub",
            "fast_food" to "ein Schnellrestaurant", "ice_cream" to "eine Eisdiele", "bakery" to "eine Bäckerei",
            "pastry" to "eine Konditorei", "confectionery" to "ein Süßwarengeschäft", "cinema" to "ein Kino",
            "theatre" to "ein Theater", "museum" to "ein Museum", "gallery" to "eine Kunstgalerie", "park" to "ein Park",
            "garden" to "ein Garten", "nature_reserve" to "ein Naturschutzgebiet", "hotel" to "ein Hotel",
            "hostel" to "ein Hostel", "guest_house" to "eine Pension", "spa" to "ein Spa",
            "bowling_alley" to "eine Bowlingbahn", "nightclub" to "ein Nachtclub", "biergarten" to "ein Biergarten",
            "florist" to "ein Blumengeschäft", "gift" to "ein Geschenkeladen", "books" to "eine Buchhandlung",
        ),
        cuisines = mapOf(
            "spanish" to "spanische", "regional" to "regionale", "italian" to "italienische", "mediterranean" to "mediterrane",
            "japanese" to "japanische", "chinese" to "chinesische", "mexican" to "mexikanische", "indian" to "indische",
            "french" to "französische", "american" to "amerikanische", "asian" to "asiatische", "greek" to "griechische",
            "vegetarian" to "vegetarische", "tapas" to "Tapas", "burger" to "Burger", "pizza" to "Pizza",
            "sushi" to "Sushi", "seafood" to "Meeresfrüchte", "steak_house" to "Steaks",
        ),
        // «mit italienischer Küche» / «mit Tapas-Angebot» según sea adjetivo o nombre de plato.
        kitchen = { if (it.first().isUpperCase()) " mit $it im Angebot" else " mit ${it}r Küche" },
        isA = "ist",
        address = "Adresse:",
        has = "Ausstattung:",
        features = listOf("Terrasse", "Mitnahme", "Lieferservice", "vegetarische Gerichte", "vegane Gerichte", "rollstuhlgerechter Zugang"),
        hours = "Öffnungszeiten:",
        phone = "Telefon:",
        web = "Website:",
        days = mapOf("Mo" to "Mo", "Tu" to "Di", "We" to "Mi", "Th" to "Do", "Fr" to "Fr", "Sa" to "Sa", "Su" to "So", "PH" to "Feiertage", "off" to "geschlossen"),
    )

    private val italian = Texts(
        types = mapOf(
            "cafe" to "un caffè", "bar" to "un bar", "restaurant" to "un ristorante", "pub" to "un pub",
            "fast_food" to "un locale di cibo veloce", "ice_cream" to "una gelateria", "bakery" to "un panificio",
            "pastry" to "una pasticceria", "confectionery" to "un negozio di dolciumi", "cinema" to "un cinema",
            "theatre" to "un teatro", "museum" to "un museo", "gallery" to "una galleria d’arte", "park" to "un parco",
            "garden" to "un giardino", "nature_reserve" to "una riserva naturale", "hotel" to "un hotel",
            "hostel" to "un ostello", "guest_house" to "una pensione", "spa" to "una spa",
            "bowling_alley" to "un bowling", "nightclub" to "una discoteca", "biergarten" to "una birreria all’aperto",
            "florist" to "un fioraio", "gift" to "un negozio di articoli da regalo", "books" to "una libreria",
        ),
        cuisines = mapOf(
            "spanish" to "spagnola", "regional" to "regionale", "italian" to "italiana", "mediterranean" to "mediterranea",
            "japanese" to "giapponese", "chinese" to "cinese", "mexican" to "messicana", "indian" to "indiana",
            "french" to "francese", "american" to "americana", "asian" to "asiatica", "greek" to "greca",
            "vegetarian" to "vegetariana", "tapas" to "di tapas", "burger" to "di hamburger", "pizza" to "di pizza",
            "sushi" to "di sushi", "seafood" to "di pesce", "steak_house" to "di carne alla griglia",
        ),
        kitchen = { if (it.startsWith("di ")) " $it" else " di cucina $it" },
        isA = "è",
        address = "Indirizzo:",
        has = "Offre:",
        features = listOf("terrazza", "cibo da asporto", "consegna a domicilio", "opzioni vegetariane", "opzioni vegane", "accesso per sedia a rotelle"),
        hours = "Orari:",
        phone = "Telefono:",
        web = "Sito web:",
        days = mapOf("Mo" to "lun", "Tu" to "mar", "We" to "mer", "Th" to "gio", "Fr" to "ven", "Sa" to "sab", "Su" to "dom", "PH" to "festivi", "off" to "chiuso"),
    )

    private val japanese = Texts(
        types = mapOf(
            "cafe" to "カフェ", "bar" to "バー", "restaurant" to "レストラン", "pub" to "パブ",
            "fast_food" to "ファストフード店", "ice_cream" to "アイスクリーム店", "bakery" to "パン屋",
            "pastry" to "洋菓子店", "confectionery" to "菓子店", "cinema" to "映画館",
            "theatre" to "劇場", "museum" to "博物館・美術館", "gallery" to "ギャラリー", "park" to "公園",
            "garden" to "庭園", "nature_reserve" to "自然保護区", "hotel" to "ホテル",
            "hostel" to "ホステル", "guest_house" to "ゲストハウス", "spa" to "スパ",
            "bowling_alley" to "ボウリング場", "nightclub" to "ナイトクラブ", "biergarten" to "ビアガーデン",
            "florist" to "花屋", "gift" to "ギフトショップ", "books" to "書店",
        ),
        cuisines = mapOf(
            "spanish" to "スペイン料理", "regional" to "郷土料理", "italian" to "イタリア料理", "mediterranean" to "地中海料理",
            "japanese" to "和食", "chinese" to "中華料理", "mexican" to "メキシコ料理", "indian" to "インド料理",
            "french" to "フランス料理", "american" to "アメリカ料理", "asian" to "アジア料理", "greek" to "ギリシャ料理",
            "vegetarian" to "ベジタリアン料理", "tapas" to "タパス", "burger" to "ハンバーガー", "pizza" to "ピザ",
            "sushi" to "寿司", "seafood" to "シーフード", "steak_house" to "ステーキ",
        ),
        kitchen = { "${it}の" },
        isA = "",
        address = "住所：",
        has = "設備：",
        features = listOf("テラス席", "テイクアウト", "宅配", "ベジタリアン向けメニュー", "ヴィーガン向けメニュー", "車椅子対応"),
        hours = "営業時間：",
        phone = "電話：",
        web = "ウェブサイト：",
        days = mapOf("Mo" to "月", "Tu" to "火", "We" to "水", "Th" to "木", "Fr" to "金", "Sa" to "土", "Su" to "日", "PH" to "祝日", "off" to "休み"),
        sentence = { n, l, k -> "${n}は$k${l}です。" },
        stop = "。",
        join = "",
        comma = "、",
    )

    private fun texts(language: AppLanguage): Texts? = when (language) {
        AppLanguage.FR -> french
        AppLanguage.DE -> german
        AppLanguage.IT -> italian
        AppLanguage.JA -> japanese
        else -> null
    }

    /** Horario de OpenStreetMap («Mo-Fr 08:00-20:00; Sa off») con los días en el idioma indicado. */
    fun hours(raw: String, language: AppLanguage): String {
        val days = texts(language)?.days ?: return raw
        return raw.replace(Regex("\\b(Mo|Tu|We|Th|Fr|Sa|Su|PH|off)\\b")) { days[it.value] ?: it.value }
            .replace("; ", " · ").trim().trimEnd('.')
    }

    /** `null` si el idioma no es francés, alemán, italiano ni japonés o si no se conoce el tipo de sitio. */
    fun describe(
        language: AppLanguage, name: String, type: String, cuisine: String, road: String, houseNumber: String,
        town: String, website: String, extras: OsmExtras,
    ): String? {
        val t = texts(language) ?: return null
        val label = t.types[type] ?: return null
        val kind = t.cuisines[cuisine.substringBefore(';').trim()]?.let(t.kitchen).orEmpty()
        val street = listOf(listOf(road, houseNumber).filter { it.isNotBlank() }.joinToString(" "), town)
            .filter { it.isNotBlank() }.joinToString(", ")
        val flags = listOf(extras.terrace, extras.takeaway, extras.delivery, extras.vegetarian, extras.vegan, extras.wheelchair)
        val features = t.features.filterIndexed { i, _ -> flags[i] }
        // En japonés el separador va pegado («住所：…»); en el resto, con un espacio («Adresse : …»).
        val sp = if (t.join.isEmpty()) "" else " "
        val parts = mutableListOf(t.sentence(name, label, kind))
        if (street.isNotBlank()) parts += "${t.address}$sp$street${t.stop}"
        if (extras.description.length in 20..300) parts += extras.description.trim().let { if (it.endsWith(".") || it.endsWith("。")) it else "$it${t.stop}" }
        if (features.isNotEmpty()) parts += "${t.has}$sp${features.joinToString(t.comma)}${t.stop}"
        if (extras.openingHours.isNotBlank()) parts += "${t.hours}$sp${hours(extras.openingHours, language)}${t.stop}"
        if (extras.phone.isNotBlank()) parts += "${t.phone}$sp${extras.phone}${t.stop}"
        website.takeIf { it.startsWith("http") }?.let {
            parts += "${t.web}$sp${it.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')}${t.stop}"
        }
        return parts.joinToString(t.join)
    }
}
