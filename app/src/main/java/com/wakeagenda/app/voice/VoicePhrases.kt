package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage

/** Frases de «Avísame por voz»: el ejemplo del bocadillo y la lista de «¿qué puedo pedir?». */
object VoicePhrases {
    /** Lista de «¿qué puedo pedir?»: avisos rápidos y, al final, eventos de la agenda. */
    fun helpGroups(language: AppLanguage): List<Pair<String, List<String>>> = reminderGroups(language) + eventGroup(language)

    /** Frases que crean un evento en la agenda (las entiende [VoiceEventParser]). */
    fun eventExamples(language: AppLanguage): List<String> = eventGroup(language).second

    private fun eventGroup(language: AppLanguage): Pair<String, List<String>> = when (language) {
        AppLanguage.ES -> "En la agenda" to listOf(
            "apunta el viernes a las 10 reunión con Luis en la oficina",
            "cita con el dentista el 3 de diciembre de 17 a 18",
            "apunta mañana todo el día excursión",
        )
        AppLanguage.EN -> "In your calendar" to listOf(
            "add meeting with John on Friday from 10 to 11",
            "dentist appointment on December 3rd at 9 am",
            "add tomorrow all day trip to the mountains",
        )
        AppLanguage.FR -> "Dans l’agenda" to listOf(
            "note réunion vendredi à 10h",
            "rendez-vous chez le médecin le 3 décembre à 17h",
        )
        AppLanguage.DE -> "Im Kalender" to listOf(
            "trag ein Termin am Freitag um 10 Uhr",
            "Besprechung am 3. Dezember um 17 Uhr",
        )
        AppLanguage.IT -> "In agenda" to listOf(
            "segna riunione venerdì alle 10",
            "appuntamento dal dentista il 3 dicembre alle 17",
        )
        AppLanguage.JA -> "予定に入れる" to listOf(
            "金曜日の10時から11時まで会議",
            "12月3日の17時に歯医者の予定",
        )
    }

    /** Avisos rápidos: grupo → frases. Todas las entiende [VoiceReminderParser] y ninguna se toma por evento. */
    fun reminderGroups(language: AppLanguage): List<Pair<String, List<String>>> = when (language) {
        AppLanguage.ES -> listOf(
            "Dentro de un rato" to listOf("avísame en 5 minutos", "recuérdame en media hora sacar la ropa", "dentro de 1 hora y cuarto tomar la pastilla", "en un cuarto de hora apagar el horno"),
            "A una hora" to listOf("a las 18:30 llamar a mamá", "a las 7 de la tarde gimnasio", "a la una comer"),
            "Otro día" to listOf("mañana a las 9 dentista", "pasado mañana a las 10 llamar al taller"),
        )
        AppLanguage.EN -> listOf(
            "In a while" to listOf("remind me in 5 minutes", "in half an hour take the laundry out", "in 1 hour and 15 minutes take the pill", "in a quarter of an hour turn off the oven"),
            "At a time" to listOf("at 6:30 pm call mum", "at 7 pm gym"),
            "Another day" to listOf("tomorrow at 9 am dentist"),
        )
        AppLanguage.FR -> listOf(
            "Dans un moment" to listOf("rappelle-moi dans 5 minutes", "dans une demi-heure sortir le linge", "dans 1 heure et 15 minutes prendre le cachet"),
            "À une heure précise" to listOf("à 18h30 appeler maman", "à 7 heures du soir sport"),
            "Un autre jour" to listOf("demain à 9h dentiste", "après-demain à 10h appeler le garage"),
        )
        AppLanguage.DE -> listOf(
            "In einer Weile" to listOf("erinnere mich in 5 Minuten", "in einer halben Stunde Wäsche aufhängen", "in 1 Stunde und 15 Minuten Tablette nehmen"),
            "Zu einer Uhrzeit" to listOf("um 18:30 Mama anrufen", "um 7 Uhr abends Fitnessstudio"),
            "An einem anderen Tag" to listOf("morgen um 9 Uhr Zahnarzt", "übermorgen um 10 Uhr Werkstatt anrufen"),
        )
        AppLanguage.IT -> listOf(
            "Tra poco" to listOf("ricordami tra 5 minuti", "tra mezz'ora stendere i panni", "tra 1 ora e 15 minuti prendere la pastiglia"),
            "A un’ora precisa" to listOf("alle 18:30 chiamare la mamma", "alle 7 di sera palestra"),
            "Un altro giorno" to listOf("domani alle 9 dentista", "dopodomani alle 10 chiamare l'officina"),
        )
        AppLanguage.JA -> listOf(
            "しばらくしたら" to listOf("5分後に教えて", "30分後に洗濯物", "1時間後に薬"),
            "時間を決めて" to listOf("18時30分に母に電話", "午後7時にジム"),
            "別の日に" to listOf("明日の9時に歯医者", "明後日の10時に電話"),
        )
    }

    /** Frases de ejemplo del bocadillo, en el idioma de la app. */
    fun examples(language: AppLanguage): List<String> = when (language) {
        AppLanguage.ES -> listOf(
            "avísame en 5 minutos",
            "recuérdame en media hora sacar la ropa",
            "a las 18:30 llamar a mamá",
            "mañana a las 9 dentista",
        )
        AppLanguage.EN -> listOf(
            "remind me in 5 minutes",
            "in half an hour take the laundry out",
            "at 6:30 pm call mum",
            "tomorrow at 9 am dentist",
        )
        AppLanguage.FR -> listOf(
            "rappelle-moi dans 5 minutes",
            "dans une demi-heure sortir le linge",
            "à 18h30 appeler maman",
            "demain à 9h dentiste",
        )
        AppLanguage.DE -> listOf(
            "erinnere mich in 5 Minuten",
            "in einer halben Stunde Wäsche aufhängen",
            "um 18:30 Mama anrufen",
            "morgen um 9 Uhr Zahnarzt",
        )
        AppLanguage.IT -> listOf(
            "ricordami tra 5 minuti",
            "tra mezz'ora stendere i panni",
            "alle 18:30 chiamare la mamma",
            "domani alle 9 dentista",
        )
        AppLanguage.JA -> listOf(
            "5分後に教えて",
            "30分後に洗濯物",
            "18時30分に母に電話",
            "明日の9時に歯医者",
        )
    }
}
