package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage

/** Las categorías de «¿qué puedo pedir?», en el orden en que se enseñan. */
enum class VoiceCategory { ALARMS, REMINDERS, AGENDA, NOTES, MEDIA, MAPS }

/**
 * Una categoría de la ayuda: título, una línea que la explica y frases de ejemplo. En las frases, lo que va entre `**`
 * son las palabras clave y se pinta en negrita («**despiértame mañana** a las **7**»).
 */
data class VoiceHelp(val category: VoiceCategory, val title: String, val subtitle: String, val phrases: List<String>)

/** Frases de «Avísame por voz»: el ejemplo del bocadillo y la ayuda «¿qué puedo pedir?» por categorías. */
object VoicePhrases {

    /** La frase sin las marcas de negrita, tal y como se diría. */
    fun plain(phrase: String): String = phrase.replace("**", "")

    /** Frases de la categoría [category], sin marcas. */
    fun phrases(language: AppLanguage, category: VoiceCategory): List<String> =
        help(language).first { it.category == category }.phrases.map(::plain)

    /** Frases que crean un evento en la agenda (las entiende [VoiceEventParser]). */
    fun eventExamples(language: AppLanguage): List<String> = phrases(language, VoiceCategory.AGENDA)

    /** Frases que guardan una nota sin fecha (las entiende [VoiceNoteParser]). */
    fun noteExamples(language: AppLanguage): List<String> = phrases(language, VoiceCategory.NOTES)

    /** Ejemplo principal del bocadillo mientras se escucha. */
    fun examples(language: AppLanguage): List<String> = when (language) {
        AppLanguage.ES -> listOf("avísame en 5 minutos", "despiértame mañana a las 7", "pon la Cadena SER")
        AppLanguage.EN -> listOf("remind me in 5 minutes", "wake me up tomorrow at 7", "put on the news")
        AppLanguage.FR -> listOf("rappelle-moi dans 5 minutes", "réveille-moi demain à 7h", "mets France Inter")
        AppLanguage.DE -> listOf("erinnere mich in 5 Minuten", "weck mich morgen um 7 Uhr", "spiel Deutschlandfunk")
        AppLanguage.IT -> listOf("ricordami tra 5 minuti", "svegliami domani alle 7", "metti Rai Radio 1")
        AppLanguage.JA -> listOf("5分後に教えて", "明日の7時に起こして", "ニュースを見せて")
    }

    fun help(language: AppLanguage): List<VoiceHelp> = when (language) {
        AppLanguage.ES -> listOf(
            VoiceHelp(VoiceCategory.ALARMS, "Alarmas", "Despertarte con tus 3 preguntas", listOf(
                "**despiértame mañana** a las **7**",
                "**pon una alarma** de **lunes a viernes** a las **7:30**",
                "**despiértame cada 2 días** a las **7**",
                "**despiértame** todos los **sábados** a las **9**",
                "**borra la alarma** de las **7**",
                "**desactiva la alarma** de las **8**",
            )),
            VoiceHelp(VoiceCategory.REMINDERS, "Avisos rápidos", "Que te avise dentro de un rato", listOf(
                "**avísame en 5 minutos**",
                "**recuérdame en media hora** sacar la ropa",
                "**a las 18:30** llamar a mamá",
                "**mañana a las 9** llevar el coche al taller",
            )),
            VoiceHelp(VoiceCategory.AGENDA, "Agenda", "Citas, reuniones y cumpleaños", listOf(
                "**apunta el viernes** a las **10** reunión con Luis **en la oficina**",
                "**cita** con el dentista **el 3 de diciembre de 17 a 18**",
                "**apunta** veterinario **el jueves día 26** a las **17**",
                "**apunta** revisión **dentro de 2 semanas** a las **10**",
                "**apunta mañana todo el día** excursión",
            )),
            VoiceHelp(VoiceCategory.NOTES, "Notas", "Sin fecha van a notas; si dices cuándo, a la agenda", listOf(
                "**apunta** comprar pilas",
                "**nota:** llamar al fontanero",
                "**añade a mis notas** la talla de zapatos de Lucía",
                "**apunta que** hay que renovar el pasaporte",
                "**abre mis notas**",
            )),
            VoiceHelp(VoiceCategory.MEDIA, "Radio, TV y más", "Emisoras, canales, pódcasts, noticias, tiempo y Trivial", listOf(
                "**pon la Cadena SER**",
                "**pon Los 40**",
                "**para la radio**",
                "**pon La 1**",
                "**pon las noticias**",
                "**¿qué tiempo** hará mañana?",
                "**juega al Trivial**",
                "**¿qué pelis echan hoy** en la tele?",
                "**¿cuándo echan** el programa **Horizonte**?",
                "**pon un pódcast**",
                "**busca el pódcast** de historia",
            )),
            VoiceHelp(VoiceCategory.MAPS, "Lugares y mapas", "Buscar sitios y llegar a ellos", listOf(
                "**busca** un **restaurante italiano** cerca",
                "**ir a** la **Plaza Mayor**",
                "**navegar a** la **calle Alcalá 45**",
                "**¿cómo llego** a la **Puerta del Sol**?",
                "**¿cómo llego a mi próxima cita?**",
                "**abre Waze**",
                "**abre Google Maps**",
            )),
        )
        AppLanguage.EN -> listOf(
            VoiceHelp(VoiceCategory.ALARMS, "Alarms", "Wake up with your 3 questions", listOf(
                "**wake me up tomorrow** at **7**",
                "**set an alarm** on **weekdays** at **7:30**",
                "**wake me up every other day** at **7**",
                "**wake me up** every **Saturday** at **9**",
                "**delete the alarm** at **7**",
                "**turn off the alarm** at **8**",
            )),
            VoiceHelp(VoiceCategory.REMINDERS, "Quick reminders", "Get a reminder in a while", listOf(
                "**remind me in 5 minutes**",
                "**in half an hour** take the laundry out",
                "**at 6:30 pm** call mum",
                "**tomorrow at 9 am** dentist",
            )),
            VoiceHelp(VoiceCategory.AGENDA, "Calendar", "Appointments, meetings and birthdays", listOf(
                "**add** meeting with John **on Friday from 10 to 11**",
                "dentist **appointment on December 3rd** at **9 am**",
                "**add** dentist **in 2 weeks** at **10**",
                "**add tomorrow all day** trip to the mountains",
            )),
            VoiceHelp(VoiceCategory.NOTES, "Notes", "No date goes to notes; say when and it goes to the calendar", listOf(
                "**note** buy batteries",
                "**take a note:** call the plumber",
                "**add to my notes** Lucy’s shoe size",
                "**open my notes**",
            )),
            VoiceHelp(VoiceCategory.MEDIA, "Radio, TV and more", "Stations, channels, podcasts, news, weather and Trivia", listOf(
                "**put on the radio**",
                "**stop the radio**",
                "**watch TV**",
                "**put on the news**",
                "**what's the weather** like tomorrow?",
                "**play Trivia**",
                "**what movies are on** TV tonight?",
                "**play a podcast**",
                "**find podcasts about** history",
            )),
            VoiceHelp(VoiceCategory.MAPS, "Places and maps", "Find places and get there", listOf(
                "**find** an **Italian restaurant** nearby",
                "**go to** **Trafalgar Square**",
                "**navigate to** **221B Baker Street**",
                "**how do I get to** the **British Museum**?",
                "**directions to my next appointment**",
                "**open Waze**",
                "**open Google Maps**",
            )),
        )
        AppLanguage.FR -> listOf(
            VoiceHelp(VoiceCategory.ALARMS, "Alarmes", "Te réveiller avec tes 3 questions", listOf(
                "**réveille-moi demain** à **7h**",
                "**mets une alarme** du **lundi au vendredi** à **7h30**",
                "**réveille-moi tous les 2 jours** à **7h**",
                "**supprime l'alarme** de **7h**",
            )),
            VoiceHelp(VoiceCategory.REMINDERS, "Rappels rapides", "Être prévenu dans un moment", listOf(
                "**rappelle-moi dans 5 minutes**",
                "**dans une demi-heure** sortir le linge",
                "**à 18h30** appeler maman",
            )),
            VoiceHelp(VoiceCategory.AGENDA, "Agenda", "Rendez-vous, réunions et anniversaires", listOf(
                "**note** réunion **vendredi à 10h**",
                "**rendez-vous** chez le médecin **le 3 décembre à 17h**",
                "**note** dentiste **dans 2 semaines** à **10h**",
            )),
            VoiceHelp(VoiceCategory.NOTES, "Notes", "Sans date, dans les notes ; avec une date, dans l’agenda", listOf(
                "**prends une note :** acheter des piles",
                "**nouvelle note** appeler le plombier",
                "**ajoute à mes notes** la pointure de Lucie",
                "**ouvre mes notes**",
            )),
            VoiceHelp(VoiceCategory.MEDIA, "Radio, TV et plus", "Stations, chaînes, podcasts, infos, météo et Trivial", listOf(
                "**mets France Inter**",
                "**arrête la radio**",
                "**mets les infos**",
                "**quel temps** fera-t-il demain ?",
                "**qu'est-ce qu'il y a à la télé** ce soir ?",
                "**mets un podcast**",
                "**cherche des podcasts sur** l’histoire",
            )),
            VoiceHelp(VoiceCategory.MAPS, "Lieux et cartes", "Trouver des lieux et y aller", listOf(
                "**cherche** un **restaurant italien** près d'ici",
                "**aller à** la **place de la Concorde**",
                "**comment aller à** la **tour Eiffel** ?",
                "**ouvre Waze**",
            )),
        )
        AppLanguage.DE -> listOf(
            VoiceHelp(VoiceCategory.ALARMS, "Wecker", "Mit deinen 3 Fragen aufwachen", listOf(
                "**weck mich morgen** um **7 Uhr**",
                "**stell einen Wecker** **werktags** um **7:30**",
                "**weck mich alle 2 Tage** um **7 Uhr**",
                "**lösche den Wecker** um **7 Uhr**",
            )),
            VoiceHelp(VoiceCategory.REMINDERS, "Schnelle Erinnerungen", "In einer Weile erinnert werden", listOf(
                "**erinnere mich in 5 Minuten**",
                "**in einer halben Stunde** Wäsche aufhängen",
                "**um 18:30** Mama anrufen",
            )),
            VoiceHelp(VoiceCategory.AGENDA, "Kalender", "Termine, Besprechungen und Geburtstage", listOf(
                "**trag ein** Termin **am Freitag um 10 Uhr**",
                "**Besprechung am 3. Dezember** um **17 Uhr**",
                "**trag ein** Zahnarzt **in 2 Wochen** um **10 Uhr**",
            )),
            VoiceHelp(VoiceCategory.NOTES, "Notizen", "Ohne Datum in die Notizen, mit Datum in den Kalender", listOf(
                "**notiere** Batterien kaufen",
                "**neue Notiz:** Klempner anrufen",
                "**schreib mir auf** Lucias Schuhgröße",
                "**zeig meine Notizen**",
            )),
            VoiceHelp(VoiceCategory.MEDIA, "Radio, TV und mehr", "Sender, Kanäle, Podcasts, Nachrichten, Wetter und Quiz", listOf(
                "**spiel Deutschlandfunk**",
                "**stopp das Radio**",
                "**zeig die Nachrichten**",
                "**wie wird das Wetter** morgen?",
                "**was läuft heute im Fernsehen**?",
                "**spiel einen Podcast**",
                "**such Podcasts über** Geschichte",
            )),
            VoiceHelp(VoiceCategory.MAPS, "Orte und Karten", "Orte finden und hinkommen", listOf(
                "**suche** ein **italienisches Restaurant** in der Nähe",
                "**fahre nach** **Potsdam**",
                "**wie komme ich zum** **Brandenburger Tor**?",
                "**öffne Waze**",
            )),
        )
        AppLanguage.IT -> listOf(
            VoiceHelp(VoiceCategory.ALARMS, "Sveglie", "Svegliarti con le tue 3 domande", listOf(
                "**svegliami domani** alle **7**",
                "**metti una sveglia** **dal lunedì al venerdì** alle **7:30**",
                "**svegliami ogni 2 giorni** alle **7**",
                "**cancella la sveglia** delle **7**",
            )),
            VoiceHelp(VoiceCategory.REMINDERS, "Promemoria rapidi", "Essere avvisato tra poco", listOf(
                "**ricordami tra 5 minuti**",
                "**tra mezz'ora** stendere i panni",
                "**alle 18:30** chiamare la mamma",
            )),
            VoiceHelp(VoiceCategory.AGENDA, "Agenda", "Appuntamenti, riunioni e compleanni", listOf(
                "**segna** riunione **venerdì alle 10**",
                "**appuntamento** dal dentista **il 3 dicembre alle 17**",
                "**segna** dentista **tra 2 settimane** alle **10**",
            )),
            VoiceHelp(VoiceCategory.NOTES, "Note", "Senza data va nelle note; con una data, in agenda", listOf(
                "**annota** comprare le pile",
                "**nuova nota:** chiamare l’idraulico",
                "**prendi nota:** comprare il latte",
                "**apri le note**",
            )),
            VoiceHelp(VoiceCategory.MEDIA, "Radio, TV e altro", "Stazioni, canali, podcast, notizie, meteo e Trivia", listOf(
                "**metti Rai Radio 1**",
                "**ferma la radio**",
                "**metti le notizie**",
                "**che tempo** farà domani?",
                "**cosa c'è stasera in TV**?",
                "**metti un podcast**",
                "**cerca podcast di** storia",
            )),
            VoiceHelp(VoiceCategory.MAPS, "Luoghi e mappe", "Trovare posti e arrivarci", listOf(
                "**cerca** un **ristorante italiano** qui vicino",
                "**vai a** **Piazza Navona**",
                "**come arrivo al** **Colosseo**?",
                "**apri Waze**",
            )),
        )
        AppLanguage.JA -> listOf(
            VoiceHelp(VoiceCategory.ALARMS, "アラーム", "3つの質問で起きる", listOf(
                "**明日の7時に起こして**",
                "**平日**の**7時30分**に**起こして**",
                "**7時のアラームを消して**",
            )),
            VoiceHelp(VoiceCategory.REMINDERS, "クイックリマインダー", "少しあとにお知らせ", listOf(
                "**5分後に教えて**",
                "**30分後に**洗濯物",
                "**18時30分に**母に電話",
            )),
            VoiceHelp(VoiceCategory.AGENDA, "予定", "約束・会議・誕生日", listOf(
                "**金曜日の10時から11時まで会議**",
                "**12月3日の17時に**歯医者の**予定**",
            )),
            VoiceHelp(VoiceCategory.NOTES, "メモ", "日付なしはメモへ、日付ありは予定へ", listOf(
                "電池を買う**とメモして**",
                "**メモ：**配管工に電話",
                "**メモを開いて**",
            )),
            VoiceHelp(VoiceCategory.MEDIA, "ラジオ・テレビなど", "ラジオ、テレビ、ポッドキャスト、ニュース、天気、クイズ", listOf(
                "**ラジオをつけて**",
                "**ラジオを止めて**",
                "**ニュースを見せて**",
                "**明日の天気**は？",
                "**今夜のテレビ番組**は？",
                "**ポッドキャストを再生して**",
                "歴史の**ポッドキャストを探して**",
            )),
            VoiceHelp(VoiceCategory.MAPS, "場所と地図", "場所を探して行く", listOf(
                "**イタリアンレストランを探して**",
                "**東京駅への行き方**",
                "**Waze を開いて**",
            )),
        )
    }
}
