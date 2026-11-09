package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.tr
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Textos de la mañana: frases de ánimo, adjetivo del tiempo y resumen del día. Todo puro y comprobable. */
object MorningText {

    /** Ventana de la voz y las noticias: alarmas programadas de 05:00 a 11:00 (ambas incluidas), cualquier día. */
    fun isMorningWindow(hour: Int, minute: Int): Boolean {
        val minutes = hour * 60 + minute
        return minutes in (5 * 60)..(11 * 60)
    }

    private val phrasesEs = listOf(
        "Hoy es un buen día para empezar algo pequeño que te haga sentir orgulloso.",
        "Respira hondo: lo difícil ya lo has hecho, que es levantarte.",
        "Cada mañana es una hoja en blanco. Escribe una buena.",
        "No necesitas hacerlo todo hoy, solo dar el primer paso.",
        "Tú puedes con lo que venga. Ya has podido con más.",
        "Una sonrisa temprano cambia el resto del día.",
        "Hoy tienes una oportunidad nueva. Aprovéchala.",
        "La constancia vence al talento cuando el talento no madruga.",
        "Empieza con calma y avanza con ganas.",
        "Lo mejor del día aún no ha pasado.",
        "Un vaso de agua, un estiramiento y a por ello.",
        "Haz hoy algo que tu yo de mañana te agradezca.",
        "Los grandes cambios empiezan con pequeños hábitos. Este es uno.",
        "Elige la actitud con la que quieres vivir las próximas horas.",
        "No te compares con nadie. Compárate con el de ayer.",
        "Hoy, hazlo un poco mejor que ayer.",
        "El esfuerzo de hoy es el descanso de mañana.",
        "Confía en ti: llevas toda la vida resolviendo cosas.",
        "Mereces un gran día. Ve a buscarlo.",
        "Quien madruga no siempre gana, pero disfruta del día entero.",
        "Un paso detrás de otro y llegarás lejos.",
        "Que nada te quite las ganas de hoy.",
        "Cuida de ti: come bien, muévete y sé amable contigo.",
        "Ríe pronto, que el día se contagia.",
        "Haz una cosa a la vez y hazla bien.",
        "Hoy es un día más para ser la mejor versión de ti.",
        "La suerte favorece al que se pone en marcha.",
        "Lo que te preocupa se hace pequeño cuando empiezas a actuar.",
        "Comienza el día con una buena noticia: estás aquí.",
        "Arriba ese ánimo, que el mundo te espera.",
        "Cada día es una nueva oportunidad para hacerlo bien.",
    )

    private val phrasesEn = listOf(
        "Today is a good day to start something small that makes you proud.",
        "Breathe deep: you've already done the hard part, which is getting up.",
        "Every morning is a blank page. Write a good one.",
        "You don't need to do it all today, just take the first step.",
        "You can handle whatever comes. You've handled more before.",
        "An early smile changes the rest of the day.",
        "Today brings a new opportunity. Make the most of it.",
        "Consistency beats talent when talent doesn't get up early.",
        "Start calmly and move forward with enthusiasm.",
        "The best part of the day hasn't happened yet.",
        "A glass of water, a stretch, and off you go.",
        "Do something today that tomorrow's you will thank you for.",
        "Big changes start with small habits. This is one of them.",
        "Choose the attitude you want for the next few hours.",
        "Don't compare yourself to anyone. Compare yourself to yesterday's you.",
        "Today, do it a little better than yesterday.",
        "Today's effort is tomorrow's rest.",
        "Trust yourself: you've spent your whole life solving things.",
        "You deserve a great day. Go and get it.",
        "Early risers don't always win, but they enjoy the whole day.",
        "One step after another and you'll go far.",
        "Don't let anything take away your drive today.",
        "Look after yourself: eat well, move, and be kind to yourself.",
        "Laugh early, because the day is contagious.",
        "Do one thing at a time and do it well.",
        "Today is one more day to be the best version of yourself.",
        "Luck favours those who get moving.",
        "What worries you shrinks once you start acting.",
        "Start the day with good news: you're here.",
        "Chin up, the world is waiting for you.",
        "Every day is a new chance to get it right.",
    )

    private val phrasesFr: List<String> = listOf(
        "Aujourd’hui est un bon jour pour commencer une petite chose dont tu seras fier.",
        "Respire profondément\u00A0: le plus dur est déjà fait, tu t’es levé.",
        "Chaque matin est une page blanche. Écris-en une belle.",
        "Pas besoin de tout faire aujourd’hui, juste de faire le premier pas.",
        "Tu peux affronter tout ce qui viendra. Tu as déjà fait face à plus.",
        "Un sourire dès le matin change le reste de la journée.",
        "Aujourd’hui t’offre une nouvelle occasion. Profites-en.",
        "La constance l’emporte sur le talent quand le talent ne se lève pas tôt.",
        "Commence calmement et avance avec envie.",
        "Le meilleur de la journée n’est pas encore arrivé.",
        "Un verre d’eau, un étirement, et c’est parti.",
        "Fais aujourd’hui quelque chose dont le toi de demain te remerciera.",
        "Les grands changements commencent par de petites habitudes. En voici une.",
        "Choisis l’attitude avec laquelle tu veux vivre les prochaines heures.",
        "Ne te compare à personne. Compare-toi à celui que tu étais hier.",
        "Aujourd’hui, fais-le un peu mieux qu’hier.",
        "L’effort d’aujourd’hui est le repos de demain.",
        "Fais-toi confiance\u00A0: tu passes ta vie à résoudre des problèmes.",
        "Tu mérites une belle journée. Va la chercher.",
        "Celui qui se lève tôt ne gagne pas toujours, mais il profite de toute la journée.",
        "Un pas après l’autre et tu iras loin.",
        "Ne laisse rien t’enlever ton élan aujourd’hui.",
        "Prends soin de toi\u00A0: mange bien, bouge et sois gentil avec toi-même.",
        "Ris dès le matin, car la bonne humeur est contagieuse.",
        "Fais une chose à la fois et fais-la bien.",
        "Aujourd’hui est un jour de plus pour être la meilleure version de toi-même.",
        "La chance sourit à ceux qui se mettent en mouvement.",
        "Ce qui t’inquiète rétrécit dès que tu passes à l’action.",
        "Commence la journée avec une bonne nouvelle\u00A0: tu es là.",
        "La tête haute, le monde t’attend.",
        "Chaque jour est une nouvelle chance de bien faire.",
    )

    private val phrasesDe: List<String> = listOf(
        "Heute ist ein guter Tag, um etwas Kleines anzufangen, auf das du stolz sein wirst.",
        "Atme tief durch: Das Schwerste hast du schon geschafft, nämlich aufzustehen.",
        "Jeder Morgen ist ein leeres Blatt. Schreib ein gutes darauf.",
        "Du musst nicht alles heute schaffen, nur den ersten Schritt tun.",
        "Du schaffst, was auch immer kommt. Du hast schon mehr geschafft.",
        "Ein frühes Lächeln verändert den Rest des Tages.",
        "Heute bietet dir eine neue Chance. Nutze sie.",
        "Beständigkeit schlägt Talent, wenn das Talent nicht früh aufsteht.",
        "Fang in Ruhe an und geh mit Lust weiter.",
        "Das Beste am Tag ist noch nicht passiert.",
        "Ein Glas Wasser, einmal strecken, und los geht’s.",
        "Tu heute etwas, wofür dein Ich von morgen dir danken wird.",
        "Große Veränderungen beginnen mit kleinen Gewohnheiten. Das hier ist eine.",
        "Such dir die Haltung aus, mit der du die nächsten Stunden erleben willst.",
        "Vergleiche dich mit niemandem. Vergleiche dich mit dem Ich von gestern.",
        "Mach es heute ein bisschen besser als gestern.",
        "Die Mühe von heute ist die Erholung von morgen.",
        "Vertrau dir: Du löst dein Leben lang schon Probleme.",
        "Du verdienst einen großartigen Tag. Hol ihn dir.",
        "Frühaufsteher gewinnen nicht immer, aber sie genießen den ganzen Tag.",
        "Ein Schritt nach dem anderen, und du kommst weit.",
        "Lass dir heute nicht die Lust nehmen.",
        "Pass auf dich auf: Iss gut, beweg dich und sei nett zu dir.",
        "Lach früh, denn gute Laune ist ansteckend.",
        "Mach eins nach dem anderen und mach es gut.",
        "Heute ist ein weiterer Tag, um die beste Version deiner selbst zu sein.",
        "Das Glück begünstigt die, die in Bewegung kommen.",
        "Was dich sorgt, wird kleiner, sobald du handelst.",
        "Beginne den Tag mit einer guten Nachricht: Du bist da.",
        "Kopf hoch, die Welt wartet auf dich.",
        "Jeder Tag ist eine neue Chance, es richtig zu machen.",
    )

    private val phrasesIt: List<String> = listOf(
        "Oggi è un buon giorno per iniziare una piccola cosa di cui andare fiero.",
        "Respira a fondo: la parte più difficile l’hai già fatta, alzarti.",
        "Ogni mattina è una pagina bianca. Scrivine una bella.",
        "Non devi fare tutto oggi, solo il primo passo.",
        "Puoi affrontare qualunque cosa arrivi. Hai già affrontato di più.",
        "Un sorriso di buon mattino cambia il resto della giornata.",
        "Oggi ti porta una nuova opportunità. Approfittane.",
        "La costanza batte il talento quando il talento non si alza presto.",
        "Inizia con calma e vai avanti con entusiasmo.",
        "Il meglio della giornata deve ancora arrivare.",
        "Un bicchiere d’acqua, un’allungata e via.",
        "Fai oggi qualcosa di cui il te di domani ti ringrazierà.",
        "I grandi cambiamenti iniziano con piccole abitudini. Questa è una di quelle.",
        "Scegli l’atteggiamento con cui vuoi vivere le prossime ore.",
        "Non paragonarti a nessuno. Paragonati al te di ieri.",
        "Oggi, fallo un po’ meglio di ieri.",
        "Lo sforzo di oggi è il riposo di domani.",
        "Fidati di te: passi la vita a risolvere cose.",
        "Meriti una grande giornata. Vai a prendertela.",
        "Chi si alza presto non sempre vince, ma si gode tutta la giornata.",
        "Un passo dopo l’altro e andrai lontano.",
        "Non lasciare che nulla ti tolga la voglia di oggi.",
        "Prenditi cura di te: mangia bene, muoviti e sii gentile con te stesso.",
        "Ridi presto, perché il buonumore è contagioso.",
        "Fai una cosa alla volta e falla bene.",
        "Oggi è un giorno in più per essere la versione migliore di te.",
        "La fortuna aiuta chi si mette in moto.",
        "Ciò che ti preoccupa si riduce appena inizi ad agire.",
        "Inizia la giornata con una buona notizia: ci sei.",
        "A testa alta, il mondo ti aspetta.",
        "Ogni giorno è una nuova occasione per fare bene.",
    )

    private val phrasesJa = listOf(
        "今日は、誇りに思える小さなことを始めるのにいい日です。",
        "深呼吸しましょう。いちばん大変な「起きること」はもう済みました。",
        "毎朝が白紙のページ。いいページを書きましょう。",
        "今日すべてをやる必要はありません。最初の一歩だけで十分です。",
        "何が来ても大丈夫。もっと大変なことも乗り越えてきました。",
        "朝の笑顔が、その日一日を変えてくれます。",
        "今日は新しいチャンスの日。思いきり生かしましょう。",
        "早起きしない才能には、続ける力が勝ちます。",
        "落ち着いて始めて、やる気を持って進みましょう。",
        "一日のいちばんいいところは、まだこれからです。",
        "コップ一杯の水とストレッチ、さあ出発です。",
        "明日の自分が感謝するようなことを、今日しましょう。",
        "大きな変化は小さな習慣から。これもそのひとつです。",
        "これからの数時間をどんな気持ちで過ごすか、選びましょう。",
        "誰とも比べなくていい。比べるなら昨日の自分と。",
        "今日は昨日より少しだけ上手に。",
        "今日の頑張りは明日の休息になります。",
        "自分を信じて。これまでずっと、いろいろなことを解決してきたのですから。",
        "あなたには素晴らしい一日がふさわしい。迎えに行きましょう。",
        "早起きがいつも勝つとは限りませんが、一日をまるごと楽しめます。",
        "一歩ずつ進めば、遠くまで行けます。",
        "今日のやる気を、何にも奪わせないで。",
        "自分をいたわって。よく食べ、体を動かし、自分にやさしく。",
        "朝から笑いましょう。一日は伝染します。",
        "一度に一つ、ていねいにやりましょう。",
        "今日もまた、最高の自分になれる一日です。",
        "幸運は動き出す人に味方します。",
        "心配ごとは、動き始めると小さくなります。",
        "いいニュースで一日を始めましょう。あなたは今ここにいます。",
        "顔を上げて。世界があなたを待っています。",
        "毎日が、うまくやれる新しいチャンスです。",
        "目覚めた今が、いちばん新しいスタートです。",
    )

    private val phrases: List<String> get() = when (com.wakeagenda.app.i18n.LanguageManager.currentOrDefault()) {
        com.wakeagenda.app.i18n.AppLanguage.ES -> phrasesEs
        com.wakeagenda.app.i18n.AppLanguage.EN -> phrasesEn
        com.wakeagenda.app.i18n.AppLanguage.FR -> phrasesFr
        com.wakeagenda.app.i18n.AppLanguage.DE -> phrasesDe
        com.wakeagenda.app.i18n.AppLanguage.IT -> phrasesIt
        com.wakeagenda.app.i18n.AppLanguage.JA -> phrasesJa
    }

    /** La frase cambia cada día y no se repite hasta pasadas [phraseCount] jornadas. */
    fun phraseFor(date: LocalDate): String = phrases[Math.floorMod(date.toEpochDay(), phrases.size.toLong()).toInt()]

    val phraseCount: Int get() = phrases.size

    /** «soleado», «lluvioso»... para completar «un día ...». */
    fun weatherAdjective(code: Int): String = when (code) {
        0 -> tr("soleado", "sunny", "ensoleillé", "sonnig", "soleggiato", "晴れ")
        1, 2 -> tr("con algunas nubes", "partly cloudy", "partiellement nuageux", "teils bewölkt", "parzialmente nuvoloso", "晴れ時々くもり")
        3 -> tr("nublado", "cloudy", "nuageux", "bewölkt", "nuvoloso", "くもり")
        45, 48 -> tr("con niebla", "foggy", "brumeux", "neblig", "nebbioso", "霧")
        in 51..67, in 80..82 -> tr("lluvioso", "rainy", "pluvieux", "regnerisch", "piovoso", "雨")
        in 71..77, 85, 86 -> tr("con nieve", "snowy", "neigeux", "verschneit", "nevoso", "雪")
        95, 96, 99 -> tr("de tormenta", "stormy", "orageux", "gewittrig", "temporalesco", "雷雨")
        else -> tr("variable", "changeable", "variable", "wechselhaft", "variabile", "変わりやすい")
    }

    private val hourFormat get() = DateTimeFormatter.ofPattern("HH:mm")

    /** Saludo según la hora: una alarma a las 5-12 h da los buenos días, por la tarde las buenas tardes y de noche las buenas noches. */
    fun salutation(hour: Int): String = when (hour) {
        in 5..12 -> tr("Buenos días", "Good morning", "Bonjour", "Guten Morgen", "Buongiorno", "おはようございます")
        in 13..20 -> tr("Buenas tardes", "Good afternoon", "Bon après-midi", "Guten Tag", "Buon pomeriggio", "こんにちは")
        else -> tr("Buenas noches", "Good evening", "Bonsoir", "Guten Abend", "Buonasera", "こんばんは")
    }

    fun greeting(name: String, hour: Int = LocalTime.now().hour): String {
        val text = if (name.isBlank()) salutation(hour) else "${salutation(hour)}, ${name.trim()}"
        return when (com.wakeagenda.app.i18n.LanguageManager.currentOrDefault()) {
            // En japonés el nombre va delante con «さん»: «パブロさん、おはようございます！»
            com.wakeagenda.app.i18n.AppLanguage.JA ->
                if (name.isBlank()) "${salutation(hour)}！" else "${name.trim()}さん、${salutation(hour)}！"
            com.wakeagenda.app.i18n.AppLanguage.ES -> "¡$text!"
            // En francés va un espacio fino antes del signo de exclamación.
            com.wakeagenda.app.i18n.AppLanguage.FR -> "$text\u00A0!"
            else -> "$text!"
        }
    }

    /** «Hoy te espera un día lluvioso en Madrid (14°C).» Sin datos del tiempo devuelve null. */
    fun weatherLine(city: String?, code: Int?, tempC: Int?): String? {
        if (code == null) return null
        val place = city?.takeIf { it.isNotBlank() }?.let { tr(" en $it", " in $it", " à $it", " in $it", " a $it", "${it}の") }.orEmpty()
        val temp = tempC?.let { " ($it°C)" }.orEmpty()
        return tr(
            "Hoy te espera un día ${weatherAdjective(code)}$place$temp.",
            "Today looks ${weatherAdjective(code)}$place$temp.",
            "Aujourd’hui, le temps sera ${weatherAdjective(code)}$place$temp.",
            "Heute ist es ${weatherAdjective(code)}$place$temp.",
            "Oggi il tempo sarà ${weatherAdjective(code)}$place$temp.",
            "今日の${place}天気は${weatherAdjective(code)}です${temp}。",
        )
    }

    /** «Tu primer evento es a las 09:00» o «Hoy no tienes eventos». */
    fun firstEventLine(title: String?, time: LocalTime?): String =
        if (title == null || time == null) tr(
            "Hoy no tienes más eventos en tu agenda.",
            "You have no more events in your agenda today.",
            "Tu n’as plus d’événements dans ton agenda aujourd’hui.",
            "Du hast heute keine weiteren Termine in deiner Agenda.",
            "Oggi non hai altri eventi nella tua agenda.",
            "今日はこれ以上予定はありません。",
        )
        else tr(
            "Tu primer evento es a las ${time.format(hourFormat)}: $title.",
            "Your first event is at ${time.format(hourFormat)}: $title.",
            "Ton premier événement est à ${time.format(hourFormat)}\u00A0: $title.",
            "Dein erster Termin ist um ${time.format(hourFormat)}: $title.",
            "Il tuo primo evento è alle ${time.format(hourFormat)}: $title.",
            "最初の予定は ${time.format(hourFormat)} の「${title}」です。",
        )

    /** Texto completo que se muestra (sin saludo ni frase). */
    fun summary(city: String?, code: Int?, tempC: Int?, eventTitle: String?, eventTime: LocalTime?): String =
        listOfNotNull(weatherLine(city, code, tempC), firstEventLine(eventTitle, eventTime)).joinToString(" ")
}
