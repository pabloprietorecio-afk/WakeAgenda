package com.wakeagenda.app.ui.ideas

import com.wakeagenda.app.i18n.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.wakeagenda.app.ui.components.scrollIndicator
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import com.wakeagenda.app.ui.components.MapsAppPreference
import com.wakeagenda.app.ui.components.MapsAppChooserSheet
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Map
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Podcasts
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.BigButton
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.tv.TvSelection
import com.wakeagenda.app.ui.home.RadioContent
import com.wakeagenda.app.ui.tv.TvContent
import androidx.compose.material.icons.rounded.Headphones
import com.wakeagenda.app.tv.TvResult
import com.wakeagenda.app.tv.TvProgram
import com.wakeagenda.app.tv.TvGuideService
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.Nightlife
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.ads.NativeAdCard
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Cyan
import com.wakeagenda.app.ui.theme.CyanSoft
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.GreenSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import com.wakeagenda.app.ui.theme.Pink
import com.wakeagenda.app.ui.theme.PinkSoft
import com.wakeagenda.app.ui.theme.Violet
import com.wakeagenda.app.ui.theme.VioletSoft
import com.wakeagenda.app.weather.NearbyPlace
import com.wakeagenda.app.weather.NearbyPlacesService
import com.wakeagenda.app.weather.NearbyResult
import com.wakeagenda.app.weather.NearbySource
import com.wakeagenda.app.ui.components.InfoBadge
import com.wakeagenda.app.weather.PlaceInfo
import com.wakeagenda.app.weather.PlaceInfoService
import com.wakeagenda.app.weather.PlaceKind
import com.wakeagenda.app.weather.PlaceService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

private class IdeaItem(val title: String, val text: String)

private enum class IdeaCategory(
    private val labelFn: () -> String,
    val icon: ImageVector,
    val kind: PlaceKind?,
    private val suggestionFn: () -> String,
    private val ideasFn: () -> List<IdeaItem>,
) {
    // La tele va la primera: es lo que más se consulta desde Ocio.
    TV(
        { tr(
            "Televisión",
            "Television",
            "Télévision",
            "Fernsehen",
            "Televisione",
            "テレビ",
        ) }, Icons.Rounded.Tv, null, { tr(
            "para ver hoy en la tele",
            "to watch on TV today",
            "à regarder à la télé aujourd’hui",
            "im Fernsehen heute zu sehen",
            "da guardare in TV oggi",
            "今日テレビで見るなら",
        ) },
        { listOf(
            IdeaItem(tr(
                "Noche de peli",
                "Movie night in",
                "Soirée film à la maison",
                "Filmabend zu Hause",
                "Serata film a casa",
                "おうちで映画の夜",
            ), tr(
                "Manta, palomitas y una película elegida entre todos.",
                "Blanket, popcorn and a movie everyone picked.",
                "Plaid, pop-corn et un film choisi par tout le monde.",
                "Decke, Popcorn und ein Film, den alle ausgesucht haben.",
                "Coperta, popcorn e un film scelto da tutti.",
                "ブランケット、ポップコーン、みんなで選んだ映画。",
            )),
            IdeaItem(tr(
                "Serie para dos",
                "Series for two",
                "Série à deux",
                "Serie für zwei",
                "Serie per due",
                "ふたりでドラマ",
            ), tr(
                "Un capítulo cada noche: un plan sencillo que se espera con ganas.",
                "One episode a night: a simple plan you look forward to.",
                "Un épisode par soir\u00A0: un plan simple dont tu te réjouis d’avance.",
                "Eine Folge pro Abend: ein einfacher Plan, auf den man sich freut.",
                "Un episodio a sera: un piano semplice da aspettare con piacere.",
                "毎晩 1 話ずつ：楽しみになるシンプルなプラン。",
            )),
            IdeaItem(tr(
                "Documental",
                "Documentary",
                "Documentaire",
                "Dokumentarfilm",
                "Documentario",
                "ドキュメンタリー",
            ), tr(
                "Aprender algo nuevo sin salir del sofá.",
                "Learn something new without leaving the sofa.",
                "Apprends quelque chose de nouveau sans quitter le canapé.",
                "Lerne etwas Neues, ohne das Sofa zu verlassen.",
                "Impara qualcosa di nuovo senza alzarti dal divano.",
                "ソファにいながら新しいことを学ぶ。",
            )),
        ) },
    ),
    RESTAURANTS(
        { tr(
            "Restaurantes",
            "Restaurants",
            "Restaurants",
            "Restaurants",
            "Ristoranti",
            "レストラン",
        ) }, Icons.Rounded.Restaurant, PlaceKind.RESTAURANT, { tr(
            "restaurante",
            "restaurant",
            "restaurant",
            "Restaurant",
            "ristorante",
            "レストラン",
        ) },
        { listOf(
            IdeaItem(tr(
                "Cena sorpresa",
                "Surprise dinner",
                "Dîner surprise",
                "Überraschungsessen",
                "Cena a sorpresa",
                "サプライズディナー",
            ), tr(
                "Reserva en su restaurante favorito y no se lo cuentes hasta llegar.",
                "Book their favorite restaurant and don't tell them until you arrive.",
                "Réserve son restaurant préféré et ne lui dis rien avant d’arriver.",
                "Reserviere sein Lieblingsrestaurant und sag erst vor Ort Bescheid.",
                "Prenota il suo ristorante preferito e non dirglielo finché non arrivate.",
                "相手の好きなレストランを予約して、着くまで内緒に。",
            )),
            IdeaItem(tr(
                "Una cocina nueva",
                "A new cuisine",
                "Une nouvelle cuisine",
                "Eine neue Küche",
                "Una cucina nuova",
                "新しい料理",
            ), tr(
                "Prueba un país que nunca hayáis probado: japonés, etíope, peruano…",
                "Try a country's food you've never tried: Japanese, Ethiopian, Peruvian…",
                "Goûte la cuisine d’un pays que tu n’as jamais essayée\u00A0: japonaise, éthiopienne, péruvienne…",
                "Probiere die Küche eines Landes, die du noch nie ausprobiert hast: japanisch, äthiopisch, peruanisch …",
                "Prova la cucina di un paese che non hai mai provato: giapponese, etiope, peruviana…",
                "食べたことのない国の料理に挑戦：エチオピア、ペルー、ジョージア…",
            )),
            IdeaItem(tr(
                "Brunch de domingo",
                "Sunday brunch",
                "Brunch du dimanche",
                "Sonntagsbrunch",
                "Brunch della domenica",
                "日曜のブランチ",
            ), tr(
                "Un plan tranquilo, con tiempo para charlar y sin prisas.",
                "A relaxed plan, with time to chat and no rush.",
                "Un plan tranquille, avec le temps de discuter sans se presser.",
                "Ein entspannter Plan, mit Zeit zum Plaudern und ohne Eile.",
                "Un piano rilassato, con tempo per chiacchierare e senza fretta.",
                "のんびりおしゃべりできる、急がないプラン。",
            )),
        ) },
    ),
    CAFES(
        { tr(
            "Cafés y postres",
            "Cafés and desserts",
            "Cafés et desserts",
            "Cafés und Desserts",
            "Caffè e dolci",
            "カフェとスイーツ",
        ) }, Icons.Rounded.LocalCafe, PlaceKind.CAFE, { tr(
            "café o pastelería",
            "café or bakery",
            "café ou boulangerie",
            "Café oder Bäckerei",
            "caffè o panetteria",
            "カフェやベーカリー",
        ) },
        { listOf(
            IdeaItem(tr(
                "Merienda tranquila",
                "Quiet afternoon snack",
                "Goûter tranquille",
                "Ruhiger Nachmittagssnack",
                "Merenda tranquilla",
                "静かな午後のおやつ",
            ), tr(
                "Un café, un buen trozo de tarta y esa charla pendiente.",
                "A coffee, a good slice of cake and that conversation you owe each other.",
                "Un café, une belle part de gâteau et cette conversation que vous vous devez.",
                "Ein Kaffee, ein gutes Stück Kuchen und das Gespräch, das ihr euch schuldet.",
                "Un caffè, una bella fetta di torta e quella conversazione che vi dovete.",
                "コーヒーとおいしいケーキ、そしてずっと話したかったこと。",
            )),
            IdeaItem(tr(
                "Tarta de cumpleaños",
                "Birthday cake",
                "Gâteau d’anniversaire",
                "Geburtstagstorte",
                "Torta di compleanno",
                "誕生日ケーキ",
            ), tr(
                "Encárgala con su sabor preferido y añade una vela.",
                "Order it in their favorite flavor and add a candle.",
                "Commande-la à son parfum préféré et ajoute une bougie.",
                "Bestelle sie in seiner Lieblingssorte und stecke eine Kerze darauf.",
                "Ordinala al suo gusto preferito e aggiungi una candelina.",
                "相手の好きな味で注文して、ろうそくを立てましょう。",
            )),
            IdeaItem(tr(
                "Ruta de chocolate",
                "Chocolate trail",
                "Parcours chocolat",
                "Schokoladenroute",
                "Percorso al cioccolato",
                "チョコレート巡り",
            ), tr(
                "Visita una chocolatería con encanto y comparte una taza espesa.",
                "Visit a charming chocolate shop and share a thick cup.",
                "Passe dans une jolie chocolaterie et partagez un chocolat chaud bien épais.",
                "Besuche eine charmante Chocolaterie und teilt euch eine dicke Tasse.",
                "Visita una graziosa cioccolateria e dividete una tazza densa.",
                "素敵なチョコレート店で濃厚なホットチョコをシェア。",
            )),
        ) },
    ),
    LEISURE(
        { tr(
            "Planes de ocio",
            "Leisure plans",
            "Plans loisirs",
            "Freizeitpläne",
            "Piani per il tempo libero",
            "レジャープラン",
        ) }, Icons.Rounded.Movie, PlaceKind.LEISURE, { tr(
            "plan de ocio",
            "leisure plan",
            "plan loisirs",
            "Freizeitplan",
            "piano per il tempo libero",
            "レジャー",
        ) },
        { listOf(
            IdeaItem(tr(
                "Noche de cine",
                "Movie night",
                "Soirée cinéma",
                "Filmabend",
                "Serata al cinema",
                "映画の夜",
            ), tr(
                "Elige un estreno o una película de culto y no olvides las palomitas.",
                "Pick a new release or a cult classic and don't forget the popcorn.",
                "Choisis une nouveauté ou un classique culte, et n’oublie pas le pop-corn.",
                "Wähle eine Neuerscheinung oder einen Kultklassiker und vergiss das Popcorn nicht.",
                "Scegli un’uscita recente o un cult e non dimenticare i popcorn.",
                "新作か名作を選んで、ポップコーンを忘れずに。",
            )),
            IdeaItem(tr(
                "Bolos o juegos",
                "Bowling or games",
                "Bowling ou jeux",
                "Bowling oder Spiele",
                "Bowling o giochi",
                "ボウリングやゲーム",
            ), tr(
                "Un plan divertido para grupos, con partida y picoteo.",
                "A fun plan for groups, with a game and snacks.",
                "Un plan sympa en groupe, avec un jeu et des snacks.",
                "Ein lustiger Plan für Gruppen, mit Spiel und Snacks.",
                "Un piano divertente per gruppi, con un gioco e qualcosa da sgranocchiare.",
                "グループで楽しめる、ゲームと軽食のプラン。",
            )),
            IdeaItem(tr(
                "Escape room",
                "Escape room",
                "Escape game",
                "Escape Room",
                "Escape room",
                "脱出ゲーム",
            ), tr(
                "Un reto en equipo; perfecto para cumpleaños de amigos.",
                "A team challenge; perfect for friends' birthdays.",
                "Un défi en équipe, parfait pour l’anniversaire d’un ami.",
                "Eine Teamherausforderung – perfekt für Geburtstage unter Freunden.",
                "Una sfida di squadra, perfetta per i compleanni tra amici.",
                "チームで挑戦：友達の誕生日にぴったり。",
            )),
        ) },
    ),
    CULTURE(
        { tr(
            "Cultura",
            "Culture",
            "Culture",
            "Kultur",
            "Cultura",
            "文化",
        ) }, Icons.Rounded.Museum, PlaceKind.CULTURE, { tr(
            "museo o galería",
            "museum or gallery",
            "musée ou galerie",
            "Museum oder Galerie",
            "museo o galleria",
            "美術館やギャラリー",
        ) },
        { listOf(
            IdeaItem(tr(
                "Exposición del mes",
                "Exhibition of the month",
                "Exposition du mois",
                "Ausstellung des Monats",
                "Mostra del mese",
                "今月の展覧会",
            ), tr(
                "Mira qué exposición hay en tu ciudad y reserva entrada.",
                "See what exhibition is on in your city and book a ticket.",
                "Regarde quelle exposition est à l’affiche dans ta ville et réserve un billet.",
                "Sieh nach, welche Ausstellung in deiner Stadt läuft, und buche ein Ticket.",
                "Scopri quale mostra c’è nella tua città e prenota un biglietto.",
                "あなたの都市で開催中の展覧会を調べてチケットを予約。",
            )),
            IdeaItem(tr(
                "Visita guiada",
                "Guided tour",
                "Visite guidée",
                "Führung",
                "Visita guidata",
                "ガイドツアー",
            ), tr(
                "Descubre tu propia ciudad con ojos de turista.",
                "Discover your own city through a tourist's eyes.",
                "Découvre ta propre ville avec des yeux de touriste.",
                "Entdecke deine eigene Stadt mit den Augen eines Touristen.",
                "Scopri la tua città con gli occhi di un turista.",
                "観光客の目線で自分の街を再発見。",
            )),
            IdeaItem(tr(
                "Concierto o teatro",
                "Concert or theater",
                "Concert ou théâtre",
                "Konzert oder Theater",
                "Concerto o teatro",
                "コンサートや演劇",
            ), tr(
                "Un plan para hacer en pareja o con amigos que se recuerda.",
                "A memorable plan for a couple or friends.",
                "Un plan mémorable à deux ou entre amis.",
                "Ein unvergesslicher Plan für Paare oder Freunde.",
                "Un piano memorabile per una coppia o per amici.",
                "カップルや友人と忘れられないプラン。",
            )),
        ) },
    ),
    NATURE(
        { tr(
            "Naturaleza",
            "Nature",
            "Nature",
            "Natur",
            "Natura",
            "自然",
        ) }, Icons.Rounded.Park, PlaceKind.NATURE, { tr(
            "parque o zona verde",
            "park or green space",
            "parc ou espace vert",
            "Park oder Grünfläche",
            "parco o area verde",
            "公園や緑地",
        ) },
        { listOf(
            IdeaItem(tr(
                "Picnic en el parque",
                "Picnic in the park",
                "Pique-nique au parc",
                "Picknick im Park",
                "Picnic al parco",
                "公園でピクニック",
            ), tr(
                "Una manta, algo rico y el móvil guardado en la mochila.",
                "A blanket, something tasty and your phone tucked away in the backpack.",
                "Une couverture, quelque chose de bon et ton téléphone rangé au fond du sac à dos.",
                "Eine Decke, etwas Leckeres und das Handy im Rucksack verstaut.",
                "Una coperta, qualcosa di buono e il telefono nascosto nello zaino.",
                "ブランケットとおいしいもの、スマホはリュックにしまって。",
            )),
            IdeaItem(tr(
                "Paseo al atardecer",
                "Sunset walk",
                "Promenade au coucher du soleil",
                "Spaziergang bei Sonnenuntergang",
                "Passeggiata al tramonto",
                "夕暮れの散歩",
            ), tr(
                "Treinta minutos andando bajan el ritmo del día.",
                "Thirty minutes of walking slows down the day.",
                "Trente minutes de marche ralentissent la journée.",
                "Dreißig Minuten Gehen entschleunigen den Tag.",
                "Trenta minuti di cammino rallentano la giornata.",
                "30 分歩くだけで一日がゆっくりになります。",
            )),
            IdeaItem(tr(
                "Ruta fácil",
                "Easy hike",
                "Randonnée facile",
                "Leichte Wanderung",
                "Escursione facile",
                "気軽なハイキング",
            ), tr(
                "Elige un sendero corto y apto para todos.",
                "Pick a short trail suitable for everyone.",
                "Choisis un petit sentier adapté à tous.",
                "Wähle einen kurzen Weg, der für alle geeignet ist.",
                "Scegli un breve sentiero adatto a tutti.",
                "誰でも歩ける短いコースを選びましょう。",
            )),
        ) },
    ),
    WELLNESS(
        { tr(
            "Bienestar",
            "Wellness",
            "Bien-être",
            "Wellness",
            "Benessere",
            "ウェルネス",
        ) }, Icons.Rounded.Spa, PlaceKind.WELLNESS, { tr(
            "spa o centro de bienestar",
            "spa or wellness center",
            "spa ou centre de bien-être",
            "Spa oder Wellnesscenter",
            "spa o centro benessere",
            "スパやウェルネス施設",
        ) },
        { listOf(
            IdeaItem(tr(
                "Tarde de spa",
                "Spa afternoon",
                "Après-midi spa",
                "Spa-Nachmittag",
                "Pomeriggio alla spa",
                "スパの午後",
            ), tr(
                "Circuito de agua y relax: un regalo que siempre acierta.",
                "A water circuit and relaxation: a gift that always hits the mark.",
                "Un parcours aquatique et de la détente\u00A0: un cadeau qui fait toujours mouche.",
                "Wasserkreislauf und Entspannung: ein Geschenk, das immer ankommt.",
                "Un percorso d’acqua e relax: un regalo che fa sempre centro.",
                "温浴とリラクゼーション：いつでも喜ばれる贈り物。",
            )),
            IdeaItem(tr(
                "Masaje en pareja",
                "Couples massage",
                "Massage en duo",
                "Paarmassage",
                "Massaggio di coppia",
                "ふたりでマッサージ",
            ), tr(
                "Desconectar juntos también es celebrar.",
                "Switching off together is also a celebration.",
                "Se déconnecter ensemble, c’est aussi une façon de fêter.",
                "Gemeinsam abzuschalten ist auch ein Fest.",
                "Staccare insieme è anche una celebrazione.",
                "一緒にリラックスするのもお祝いのひとつ。",
            )),
            IdeaItem(tr(
                "Clase de yoga",
                "Yoga class",
                "Cours de yoga",
                "Yoga-Kurs",
                "Lezione di yoga",
                "ヨガクラス",
            ), tr(
                "Una sesión suave para empezar la semana con calma.",
                "A gentle session to start the week calmly.",
                "Une séance en douceur pour commencer la semaine sereinement.",
                "Eine sanfte Einheit für einen ruhigen Wochenstart.",
                "Una sessione dolce per iniziare la settimana con calma.",
                "穏やかに週を始めるやさしいセッション。",
            )),
        ) },
    ),
    GIFTS(
        { tr(
            "Regalos y flores",
            "Gifts and flowers",
            "Cadeaux et fleurs",
            "Geschenke und Blumen",
            "Regali e fiori",
            "ギフトと花",
        ) }, Icons.Rounded.CardGiftcard, PlaceKind.GIFTS, { tr(
            "tienda de regalos o floristería",
            "gift shop or florist",
            "boutique de cadeaux ou fleuriste",
            "Geschenkeladen oder Blumengeschäft",
            "negozio di regali o fioraio",
            "ギフトショップや花屋",
        ) },
        { listOf(
            IdeaItem(tr(
                "Ramo de flores",
                "Bouquet of flowers",
                "Bouquet de fleurs",
                "Blumenstrauß",
                "Mazzo di fiori",
                "花束",
            ), tr(
                "Con su color preferido y una nota escrita a mano.",
                "In their favorite color with a handwritten note.",
                "Dans sa couleur préférée, avec un mot écrit à la main.",
                "In seiner Lieblingsfarbe, mit handgeschriebener Karte.",
                "Nel suo colore preferito con un biglietto scritto a mano.",
                "相手の好きな色で、手書きのメッセージを添えて。",
            )),
            IdeaItem(tr(
                "Libro dedicado",
                "Inscribed book",
                "Livre dédicacé",
                "Buch mit Widmung",
                "Libro con dedica",
                "メッセージ入りの本",
            ), tr(
                "Elige un título que le encaje y escribe unas líneas en la primera página.",
                "Pick a title that suits them and write a few lines on the first page.",
                "Choisis un titre qui lui correspond et écris quelques lignes sur la première page.",
                "Wähle einen Titel, der zu ihm passt, und schreibe ein paar Zeilen auf die erste Seite.",
                "Scegli un titolo adatto a lui e scrivi qualche riga sulla prima pagina.",
                "相手に合う一冊を選び、最初のページに数行書きましょう。",
            )),
            IdeaItem(tr(
                "Álbum de recuerdos",
                "Memory album",
                "Album souvenirs",
                "Erinnerungsalbum",
                "Album dei ricordi",
                "思い出のアルバム",
            ), tr(
                "Reúne fotos del año y prepara una pequeña presentación.",
                "Gather photos from the year and prepare a small presentation.",
                "Rassemble les photos de l’année et prépare une petite présentation.",
                "Sammle Fotos aus dem Jahr und bereite eine kleine Präsentation vor.",
                "Raccogli le foto dell’anno e prepara una piccola presentazione.",
                "1 年間の写真を集めて、ちょっとした発表を準備。",
            )),
        ) },
    ),
    NIGHTLIFE(
        { tr(
            "Fiesta y copas",
            "Party and drinks",
            "Fête et boissons",
            "Party und Drinks",
            "Festa e drink",
            "パーティーとお酒",
        ) }, Icons.Rounded.Nightlife, PlaceKind.NIGHTLIFE, { tr(
            "bar o local de ocio nocturno",
            "bar or nightlife venue",
            "bar ou lieu de sortie nocturne",
            "Bar oder Nachtlokal",
            "bar o locale notturno",
            "バーやナイトスポット",
        ) },
        { listOf(
            IdeaItem(tr(
                "Brindis con amigos",
                "Toast with friends",
                "Un toast entre amis",
                "Anstoßen mit Freunden",
                "Brindisi con gli amici",
                "友達と乾杯",
            ), tr(
                "Reúne a los de siempre en un sitio con buena música.",
                "Gather the usual crowd somewhere with good music.",
                "Réunis la bande habituelle dans un endroit avec de la bonne musique.",
                "Versammle die übliche Runde an einem Ort mit guter Musik.",
                "Riunisci la solita compagnia in un posto con della buona musica.",
                "いつもの仲間と、音楽のいい店に集まって。",
            )),
            IdeaItem(tr(
                "Fiesta temática",
                "Theme party",
                "Fête à thème",
                "Mottoparty",
                "Festa a tema",
                "テーマパーティー",
            ), tr(
                "Disfraces, música de una época y una tarta para soplar.",
                "Costumes, music from an era and a cake to blow candles on.",
                "Des déguisements, la musique d’une époque et un gâteau avec des bougies à souffler.",
                "Kostüme, Musik aus einer Epoche und eine Torte zum Kerzenausblasen.",
                "Costumi, musica di un’epoca e una torta con le candeline da spegnere.",
                "仮装、ある時代の音楽、ろうそくを吹き消すケーキ。",
            )),
            IdeaItem(tr(
                "Karaoke",
                "Karaoke",
                "Karaoké",
                "Karaoke",
                "Karaoke",
                "カラオケ",
            ), tr(
                "Cantar mal juntos es de los mejores planes.",
                "Singing badly together is one of the best plans.",
                "Chanter faux ensemble, c’est l’un des meilleurs plans.",
                "Gemeinsam schlecht zu singen ist einer der besten Pläne.",
                "Cantare male insieme è uno dei piani migliori.",
                "下手でも一緒に歌うのは最高のプラン。",
            )),
        ) },
    ),
    GETAWAYS(
        { tr(
            "Escapadas",
            "Getaways",
            "Escapades",
            "Kurztrips",
            "Gite fuori porta",
            "小旅行",
        ) }, Icons.Rounded.Hotel, PlaceKind.GETAWAY, { tr(
            "alojamiento",
            "accommodation",
            "hébergement",
            "Unterkunft",
            "alloggio",
            "宿泊施設",
        ) },
        { listOf(
            IdeaItem(tr(
                "Fin de semana fuera",
                "Weekend away",
                "Week-end à l’extérieur",
                "Wochenendtrip",
                "Weekend fuori porta",
                "週末の小旅行",
            ), tr(
                "Una escapada corta sin grandes planes cambia el ánimo.",
                "A short getaway with no big plans lifts your mood.",
                "Une petite escapade sans grands projets remonte le moral.",
                "Ein kurzer Ausflug ohne große Pläne hebt die Stimmung.",
                "Una breve fuga senza grandi programmi tira su il morale.",
                "予定を詰め込まない短い旅で気分転換。",
            )),
            IdeaItem(tr(
                "Hotel con encanto",
                "Charming hotel",
                "Hôtel de charme",
                "Charmantes Hotel",
                "Hotel di charme",
                "素敵なホテル",
            ), tr(
                "Un detalle diferente para un aniversario.",
                "A different touch for an anniversary.",
                "Une touche originale pour un anniversaire de couple.",
                "Mal etwas anderes zum Jahrestag.",
                "Un tocco diverso per un anniversario.",
                "記念日にいつもと違う演出を。",
            )),
            IdeaItem(tr(
                "Casa rural",
                "Country house",
                "Maison de campagne",
                "Landhaus",
                "Casa di campagna",
                "田舎の一軒家",
            ), tr(
                "Naturaleza, chimenea y tiempo sin pantallas.",
                "Nature, a fireplace and time without screens.",
                "La nature, une cheminée et du temps sans écrans.",
                "Natur, ein Kamin und Zeit ohne Bildschirme.",
                "Natura, un camino e tempo senza schermi.",
                "自然と暖炉、画面から離れる時間。",
            )),
        ) },
    );
    val label: String get() = labelFn()
    val suggestion: String get() = suggestionFn()
    val ideas: List<IdeaItem> get() = ideasFn()

    @Composable
    fun accent(): Color = when (this) {
        RESTAURANTS -> Orange
        CAFES -> Amber
        LEISURE -> Violet
        CULTURE -> Cyan
        NATURE -> Green
        WELLNESS -> Pink
        GIFTS -> Pink
        NIGHTLIFE -> Violet
        GETAWAYS -> Blue
        TV -> Blue
    }

    @Composable
    fun soft(): Color = when (this) {
        RESTAURANTS -> OrangeSoft
        CAFES -> AmberSoft
        LEISURE -> VioletSoft
        CULTURE -> CyanSoft
        NATURE -> GreenSoft
        WELLNESS -> PinkSoft
        GIFTS -> PinkSoft
        NIGHTLIFE -> VioletSoft
        GETAWAYS -> BlueSoft
        TV -> BlueSoft
    }
}

sealed interface SuggestState {
    data object Loading : SuggestState
    data class Message(val text: String) : SuggestState
    data class Result(
        val places: List<NearbyPlace>,
        val index: Int,
        val source: NearbySource,
        val googleFailed: Boolean,
    ) : SuggestState

    /** Programas y películas de hoy en la tele; [index] es el que se muestra. */
    data class Tv(val picks: List<TvProgram>, val index: Int) : SuggestState
}

@HiltViewModel
class IdeasViewModel @Inject constructor(
    private val places: PlaceService,
    private val nearby: NearbyPlacesService,
    private val placeInfo: PlaceInfoService,
    private val tvGuide: TvGuideService,
    private val radioPlayer: com.wakeagenda.app.morning.RadioPlayer,
    private val tvChannelsService: com.wakeagenda.app.tv.TvChannelsService,
    private val userPrefs: com.wakeagenda.app.data.prefs.UserPrefs,
) : ViewModel() {

    suspend fun describe(place: NearbyPlace, kind: PlaceKind): PlaceInfo = placeInfo.describe(place, kind)

    private val _states = MutableStateFlow<Map<String, SuggestState>>(emptyMap())
    val states: StateFlow<Map<String, SuggestState>> = _states.asStateFlow()

    val hasGoogleKey: Boolean get() = nearby.hasGoogleKey

    // Radio: el reproductor es singleton, el mismo del Inicio (la RadioStrip de la portada
    // sigue viva aunque se escuche desde la pestaña Ocio).
    val radioState: StateFlow<com.wakeagenda.app.morning.RadioState> get() = radioPlayer.state
    fun playRadio(station: com.wakeagenda.app.morning.RadioStation) = radioPlayer.play(station)
    fun stopRadio() = radioPlayer.stop()

    // TV: los canales se cargan una sola vez (la service los guarda 30 min en memoria).
    private val _tvChannels = MutableStateFlow<com.wakeagenda.app.tv.TvChannelsResult?>(null)
    val tvChannels: StateFlow<com.wakeagenda.app.tv.TvChannelsResult?> = _tvChannels.asStateFlow()
    fun loadTvChannels() {
        if (_tvChannels.value is com.wakeagenda.app.tv.TvChannelsResult.Ready) return
        _tvChannels.value = null
        viewModelScope.launch { _tvChannels.value = tvChannelsService.load() }
    }

    // Favoritos compartidos con el Inicio (mismas preferencias).
    val favoriteRadio: StateFlow<Set<String>> = userPrefs.favoriteRadio
    val favoriteTv: StateFlow<Set<String>> = userPrefs.favoriteTv
    fun toggleFavoriteRadio(name: String) = userPrefs.toggleFavoriteRadio(name)
    fun toggleFavoriteTv(name: String) = userPrefs.toggleFavoriteTv(name)

    /** País de la ciudad de casa, para elegir las emisoras. */
    fun homeCountry(): String? = userPrefs.homePlace.value?.countryCode

    fun permissionDenied(category: String) = set(category, SuggestState.Message(tr("Necesito el permiso de ubicación para buscar cerca de ti.", "I need location permission to search near you.", "J’ai besoin de l’autorisation de localisation pour chercher près de toi.", "Ich brauche die Standortberechtigung, um in deiner Nähe zu suchen.", "Ho bisogno dell’autorizzazione alla posizione per cercare vicino a te.", "近くを検索するには位置情報の許可が必要です。")))

    internal fun suggest(category: String, kind: PlaceKind) {
        set(category, SuggestState.Loading)
        viewModelScope.launch {
            val fix = places.currentLocation()
            if (fix == null) {
                set(category, SuggestState.Message(tr(
                    "No se pudo obtener tu ubicación. Activa la ubicación del móvil e inténtalo de nuevo.",
                    "Could not get your location. Turn on your phone's location and try again.",
                    "Impossible d’obtenir ta position. Active la localisation du téléphone et réessaie.",
                    "Dein Standort konnte nicht ermittelt werden. Schalte die Standortfreigabe deines Handys ein und versuche es erneut.",
                    "Impossibile ottenere la tua posizione. Attiva la posizione del telefono e riprova.",
                    "現在地を取得できませんでした。スマホの位置情報をオンにしてもう一度お試しください。",
                )))
                return@launch
            }
            when (val result = nearby.search(kind, fix.latitude, fix.longitude)) {
                is NearbyResult.Success -> set(category, SuggestState.Result(result.places, 0, result.source, result.googleFailed))
                NearbyResult.Empty -> set(category, SuggestState.Message(tr(
                    "No he encontrado sitios de este tipo cerca de ti.",
                    "I couldn't find places of this type near you.",
                    "Je n’ai pas trouvé de lieux de ce type près de chez toi.",
                    "Ich habe keine Orte dieser Art in deiner Nähe gefunden.",
                    "Non ho trovato luoghi di questo tipo vicino a te.",
                    "近くにこの種類の場所が見つかりませんでした。",
                )))
                is NearbyResult.NetworkError -> set(
                    category,
                    SuggestState.Message(
                        tr(
                            "No se pudo consultar. Comprueba tu conexión e inténtalo de nuevo.",
                            "Could not search. Check your connection and try again.",
                            "Impossible de lancer la recherche. Vérifie ta connexion et réessaie.",
                            "Die Suche war nicht möglich. Prüfe deine Verbindung und versuche es erneut.",
                            "Impossibile cercare. Controlla la connessione e riprova.",
                            "検索できませんでした。接続を確認してもう一度お試しください。",
                        ) +
                            if (result.detail.isBlank()) "" else "\n(${result.detail})",
                    ),
                )
            }
        }
    }

    fun next(category: String) {
        _states.update { map ->
            when (val current = map[category]) {
                is SuggestState.Result -> map + (category to current.copy(index = (current.index + 1) % current.places.size))
                is SuggestState.Tv -> map + (category to current.copy(index = (current.index + 1) % current.picks.size))
                else -> map
            }
        }
    }

    /** Qué ver hoy en la tele (no necesita ubicación ni permisos). */
    fun suggestTv(category: String) {
        set(category, SuggestState.Loading)
        viewModel_launch {
            when (val result = tvGuide.suggestions()) {
                is TvResult.Success -> set(category, SuggestState.Tv(result.picks, 0))
                TvResult.Empty -> set(category, SuggestState.Message(tr(
                    "Hoy no encuentro nada interesante en la tele. Prueba mañana.",
                    "I can't find anything interesting on TV today. Try tomorrow.",
                    "Je ne trouve rien d’intéressant à la télé aujourd’hui. Réessaie demain.",
                    "Heute finde ich nichts Interessantes im Fernsehen. Versuche es morgen.",
                    "Oggi non trovo niente di interessante in TV. Riprova domani.",
                    "今日はテレビで面白そうなものが見つかりません。明日またどうぞ。",
                )))
                is TvResult.NetworkError -> set(
                    category,
                    SuggestState.Message(
                        tr(
                            "No he podido cargar la programación de TV. Comprueba tu conexión e inténtalo de nuevo.",
                            "Could not load the TV schedule. Check your connection and try again.",
                            "Impossible de charger le programme TV. Vérifie ta connexion et réessaie.",
                            "Das TV-Programm konnte nicht geladen werden. Prüfe deine Verbindung und versuche es erneut.",
                            "Impossibile caricare la programmazione TV. Controlla la connessione e riprova.",
                            "テレビ番組表を読み込めませんでした。接続を確認してもう一度お試しください。",
                        ) +
                            if (result.detail.isBlank()) "" else "\n(${result.detail})",
                    ),
                )
            }
        }
    }

    private fun viewModel_launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun set(category: String, state: SuggestState) = _states.update { it + (category to state) }
}

@Composable
fun IdeasScreen(onOpenPremium: () -> Unit = {}, viewModel: IdeasViewModel = hiltViewModel(), adsViewModel: AdsViewModel = hiltViewModel()) {
    val adsEnabled by adsViewModel.adsEnabled.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val states by viewModel.states.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    // Categoría cuya sugerencia se muestra en la ventana emergente (null = ninguna).
    var popup by rememberSaveable { mutableStateOf<String?>(null) }
    // Vista de la pestaña: «sugerencias» (la actual), «radio» o «tv» (los accesos del Inicio).
    var ocioView by rememberSaveable { mutableStateOf("sugerencias") }
    val radioState by viewModel.radioState.collectAsStateWithLifecycle()
    val favoriteRadio by viewModel.favoriteRadio.collectAsStateWithLifecycle()
    val favoriteTv by viewModel.favoriteTv.collectAsStateWithLifecycle()
    val tvChannels by viewModel.tvChannels.collectAsStateWithLifecycle()
    val isPremium by adsViewModel.isPremium.collectAsStateWithLifecycle()
    val isAiPremium by adsViewModel.isAiPremium.collectAsStateWithLifecycle()
    // Hoja para elegir la app de mapas (la primera vez con varias instaladas, o al mantener pulsado «Mapas»).
    var mapsChooser by rememberSaveable { mutableStateOf(false) }
    if (mapsChooser) MapsAppChooserSheet(onDismiss = { mapsChooser = false })

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val category = pending
        pending = null
        if (category != null) {
            val entry = IdeaCategory.entries.first { it.name == category }
            if (result.values.any { it }) entry.kind?.let { viewModel.suggest(category, it) } else viewModel.permissionDenied(category)
        }
    }

    fun suggest(category: IdeaCategory) {
        popup = category.name
        if (category == IdeaCategory.TV) {
            viewModel.suggestTv(category.name)
            return
        }
        val kind = category.kind ?: return
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            viewModel.suggest(category.name, kind)
        } else {
            pending = category.name
            permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        }
    }

    val shown = IdeaCategory.entries.filter { filter == null || it.name == filter }

    val popupCategory = IdeaCategory.entries.firstOrNull { it.name == popup }
    val popupState = popup?.let { states[it] }
    if (popupCategory != null && popupState != null && popupState != SuggestState.Loading) {
        SuggestionPopup(
            category = popupCategory,
            state = popupState,
            hasGoogleKey = viewModel.hasGoogleKey,
            onNext = { viewModel.next(popupCategory.name) },
            loadInfo = viewModel::describe,
            onDismiss = { popup = null },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        val title = tr("Ocio", "Leisure", "Loisirs", "Freizeit", "Svago", "レジャー")
        val subtitle = tr(
            "Regalos, celebraciones y planes cerca de ti",
            "Gifts, celebrations and plans near you",
            "Cadeaux, fêtes et plans près de chez toi",
            "Geschenke, Feiern und Pläne in deiner Nähe",
            "Regali, feste e idee vicino a te",
            "ギフト、お祝い、近くのプラン",
        )
        // Botonera (como la de Inicio): Radio · TV · Ideas · Mapas, cada botón con su nombre debajo.
        val bar: @Composable (Boolean, Modifier) -> Unit = { fill, modifier ->
            OcioBar(
                ocioView = ocioView,
                fill = fill,
                onSelect = { view ->
                    if (view == "tv") viewModel.loadTvChannels()
                    ocioView = view
                },
                onMaps = { if (!MapsAppPreference.openPreferred(context)) mapsChooser = true },
                onChangeMaps = { mapsChooser = true },
                modifier = modifier,
            )
        }
        // Con cinco botones la botonera mide unos 330 dp: al lado del título solo cabe en pantallas anchas (tableta,
        // plegable abierto). En un móvil va justo debajo, a todo el ancho y con botones más grandes, en el mismo orden.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 560.dp) {
                ScreenHeader(title, subtitle, trailing = { bar(false, Modifier) })
            } else {
                Column {
                    ScreenHeader(title, subtitle)
                    bar(true, Modifier.fillMaxWidth().padding(bottom = 14.dp))
                }
            }
        }

        if (ocioView == "radio") {
            RadioContent(
                stations = com.wakeagenda.app.morning.RadioStations.forCountry(viewModel.homeCountry()),
                state = radioState,
                favorites = favoriteRadio,
                onToggleFavorite = viewModel::toggleFavoriteRadio,
                onPlay = viewModel::playRadio,
                onStop = viewModel::stopRadio,
                isPremium = isPremium,
                onGoPremium = onOpenPremium,
            )
        } else if (ocioView == "podcast") {
            com.wakeagenda.app.ui.podcast.PodcastContent(Modifier.weight(1f))
        } else if (ocioView == "tv") {
            TvContent(
                result = tvChannels,
                isPremium = isPremium,
                favorites = favoriteTv,
                onToggleFavorite = viewModel::toggleFavoriteTv,
                onGoPremium = onOpenPremium,
                onWatching = { viewModel.stopRadio() },
            )
        } else {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(tr("Todas", "All", "Toutes", "Alle", "Tutte", "すべて"), Icons.Rounded.Explore, filter == null) { filter = null }
            IdeaCategory.entries.forEach { c ->
                FilterChip(c.label, c.icon, filter == c.name) { filter = c.name }
            }
        }
        Spacer(Modifier.height(14.dp))

        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).scrollIndicator(listState),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            // Ideas de regalo con IA (Premium; solo si hay servidor configurado).
            if (filter == null) item(key = "ai_gifts") { AiGiftCard(isPremium = isAiPremium, onGoPremium = onOpenPremium) }
            itemsIndexed(shown, key = { _, c -> c.name }) { index, category ->
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    CategorySection(
                        category = category,
                        state = states[category.name],
                        onSuggest = { suggest(category) },
                    )
                    // Anuncio nativo entre las tarjetas (solo versión gratuita y con consentimiento).
                    if (index == 1 && adsEnabled && com.wakeagenda.app.ads.AdIds.nativeEnabled) NativeAdCard(onRemoveAds = onOpenPremium)
                }
            }
        }
        }
    }
}

@Composable
private fun FilterChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (selected) AmberSoft else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) Amber else MaterialTheme.colorScheme.outline),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (selected) Amber else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Botonera de Ocio. Radio, TV e Ideas cambian lo que se ve en la pestaña (el elegido, resaltado); Mapas abre la app de
 * mapas del usuario (lleva una flechita ↗ de «se abre fuera») y, manteniéndolo pulsado, deja cambiarla.
 * [fill]: a todo el ancho, con los cuatro botones repartidos por igual.
 */
@Composable
private fun OcioBar(
    ocioView: String,
    fill: Boolean,
    onSelect: (String) -> Unit,
    onMaps: () -> Unit,
    onChangeMaps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(26.dp))
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val cell = if (fill) Modifier.weight(1f) else Modifier
        OcioViewButton(Icons.Rounded.Podcasts, tr("Radio", "Radio", "Radio", "Radio", "Radio", "ラジオ"),
            listOf(Color(0xFF5B8DEF), Color(0xFF3A57D6)), ocioView == "radio", cell) { onSelect("radio") }
        OcioViewButton(Icons.Rounded.Headphones, tr("Pódcast", "Podcast", "Podcast", "Podcast", "Podcast", "ポッドキャスト"),
            listOf(Color(0xFFA77BFF), Color(0xFF6A3FD6)), ocioView == "podcast", cell) { onSelect("podcast") }
        OcioViewButton(Icons.Rounded.Tv, "TV", listOf(Color(0xFF4CC38A), Color(0xFF239B63)), ocioView == "tv", cell) {
            onSelect("tv")
        }
        OcioViewButton(Icons.Rounded.Lightbulb, tr("Ideas", "Ideas", "Idées", "Ideen", "Idee", "アイデア"),
            listOf(Color(0xFFFFC53D), Color(0xFFF08A24)), ocioView == "sugerencias", cell) { onSelect("sugerencias") }
        OcioViewButton(
            Icons.Rounded.Map, tr("Mapas", "Maps", "Cartes", "Karten", "Mappe", "地図"),
            listOf(Color(0xFFFF7A6B), Color(0xFFE5484D)), selected = false, modifier = cell,
            external = true, onLongClick = onChangeMaps, onClick = onMaps,
        )
    }
}

/**
 * Botón de la botonera de Ocio: círculo con degradado e icono blanco y, debajo, su nombre.
 * [external]: abre otra app (botón normal, no pestaña) y lleva la flechita ↗; [onLongClick], acción al mantenerlo pulsado.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OcioViewButton(
    icon: ImageVector,
    label: String,
    colors: List<Color>,
    selected: Boolean,
    modifier: Modifier = Modifier,
    external: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val action = if (external) {
        Modifier.combinedClickable(
            role = androidx.compose.ui.semantics.Role.Button,
            onLongClickLabel = tr("Cambiar la app de mapas", "Change the maps app", "Changer l’appli de cartes", "Karten-App ändern", "Cambia l’app di mappe", "地図アプリを変更"),
            onLongClick = onLongClick,
            onClick = onClick,
        )
    } else {
        Modifier.selectable(selected = selected, role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick)
    }
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) colors.last().copy(alpha = 0.16f) else Color.Transparent)
            .then(action)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .widthIn(min = 50.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(
                Modifier
                    .size(44.dp)
                    .shadow(if (selected) 4.dp else 2.dp, CircleShape)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(colors)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            if (external) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-3).dp)
                        .size(19.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.5.dp, colors.last(), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = colors.last(), modifier = Modifier.size(11.dp))
                }
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun CategorySection(
    category: IdeaCategory,
    state: SuggestState?,
    onSuggest: () -> Unit,
) {
    val accent = category.accent()
    val soft = category.soft()
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(category.icon, tint = accent, background = soft, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                category.label,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            SuggestButton(
                accent,
                loading = state is SuggestState.Loading,
                // Escalonado: los botones que se ven a la vez no tiemblan todos al mismo tiempo.
                wiggleDelayMs = (category.ordinal % 4) * 700L,
                onClick = onSuggest,
            )
        }

        category.ideas.forEach { idea ->
            SoftCard(container = soft, contentPadding = 14.dp) {
                Column {
                    Text(idea.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(idea.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        when (state) {
            null -> Unit
            SuggestState.Loading -> Text(if (category == IdeaCategory.TV) tr(
                "Consultando la programación…",
                "Checking the schedule…",
                "Consultation du programme…",
                "Programm wird geprüft …",
                "Controllo del programma…",
                "番組表を確認中…",
            ) else tr(
                "Buscando cerca de ti…",
                "Searching near you…",
                "Recherche près de chez toi…",
                "Suche in deiner Nähe …",
                "Ricerca vicino a te…",
                "近くを検索中…",
            ), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // El resultado, el aviso o el error salen en una ventana emergente (ver IdeasScreen).
            is SuggestState.Message, is SuggestState.Result, is SuggestState.Tv -> Unit
        }
    }
}

/** La sugerencia (o el aviso/error) en una ventana emergente, con «Otra sugerencia» dentro y botón Cerrar. */
@Composable
private fun SuggestionPopup(
    category: IdeaCategory,
    state: SuggestState,
    hasGoogleKey: Boolean,
    onNext: () -> Unit,
    loadInfo: suspend (NearbyPlace, PlaceKind) -> PlaceInfo,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            when (state) {
                is SuggestState.Result -> ResultCard(category, state, hasGoogleKey, onNext, loadInfo)
                is SuggestState.Tv -> TvResultCard(category, state, onNext)
                is SuggestState.Message -> SoftCard(container = MaterialTheme.colorScheme.surface) {
                    Text(state.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                }
                SuggestState.Loading -> Unit
            }
            BigButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
        }
    }
}

@Composable
private fun SuggestButton(accent: Color, loading: Boolean, wiggleDelayMs: Long, onClick: () -> Unit) {
    // Un temblor ligero y suave cada pocos segundos para invitar a tocarlo (como el icono del tutor del Trivial).
    // Se calma en cuanto se usa ese botón y mientras está buscando.
    var used by rememberSaveable { mutableStateOf(false) }
    val wiggle = remember { Animatable(0f) }
    LaunchedEffect(used, loading) {
        if (used || loading) {
            wiggle.animateTo(0f, tween(80))
            return@LaunchedEffect
        }
        delay(1_200 + wiggleDelayMs)
        while (true) {
            for (target in listOf(-3f, 3f, -2.5f, 2.5f, -1.5f, 1.5f, 0f)) wiggle.animateTo(target, tween(60, easing = LinearEasing))
            delay(4_500)
        }
    }
    Row(
        Modifier
            .graphicsLayer { rotationZ = wiggle.value }
            .clip(RoundedCornerShape(26.dp))
            .background(accent)
            .clickable(enabled = !loading) {
                used = true
                onClick()
            }
            .heightIn48()
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Explore, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (loading) tr(
            "Buscando…",
            "Searching…",
            "Recherche…",
            "Suche …",
            "Ricerca…",
            "検索中…",
        ) else tr(
            "Sugerir",
            "Suggest",
            "Suggérer",
            "Vorschlagen",
            "Suggerisci",
            "提案",
        ), style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

private fun Modifier.heightIn48(): Modifier = this.height(48.dp)

@Composable
private fun ResultCard(category: IdeaCategory, state: SuggestState.Result, hasGoogleKey: Boolean,
    onNext: () -> Unit,
    loadInfo: suspend (NearbyPlace, PlaceKind) -> PlaceInfo,
) {
    val place = state.places[state.index]
    var showInfo by remember(place) { mutableStateOf(false) }
    var info by remember(place) { mutableStateOf<PlaceInfo?>(null) }
    LaunchedEffect(showInfo, place) {
        if (showInfo && info == null) info = loadInfo(place, category.kind ?: return@LaunchedEffect)
    }
    val context = LocalContext.current
    val accent = category.accent()
    SoftCard(container = MaterialTheme.colorScheme.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr(
                        "Sugerencia cerca de ti · ${category.suggestion}",
                        "Suggestion near you · ${category.suggestion}",
                        "Suggestion près de chez toi · ${category.suggestion}",
                        "Vorschlag in deiner Nähe · ${category.suggestion}",
                        "Suggerimento vicino a te · ${category.suggestion}",
                        "近くのおすすめ · ${category.suggestion}",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                InfoBadge(
                    active = showInfo,
                    accent = accent,
                    onClick = { showInfo = !showInfo },
                    description = tr(
                        "¿Qué es este sitio?",
                        "What is this place?",
                        "Qu’est-ce que cet endroit\u00A0?",
                        "Was ist das für ein Ort?",
                        "Che posto è questo?",
                        "ここはどんな場所？",
                    ),
                )
            }
            Text(place.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            if (showInfo) {
                val loaded = info
                if (loaded == null) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                } else {
                    Text(loaded.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    if (loaded.source.isNotBlank()) {
                        Text(tr(
                            "Fuente: ${loaded.source}",
                            "Source: ${loaded.source}",
                            "Source\u00A0: ${loaded.source}",
                            "Quelle: ${loaded.source}",
                            "Fonte: ${loaded.source}",
                            "出典：${loaded.source}",
                        ), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (place.address.isNotBlank()) {
                Text(place.address, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (place.rating != null) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                    Text(
                        " ${String.format(com.wakeagenda.app.i18n.appLocale(), "%.1f", place.rating)}" +
                            (place.ratingCount?.let { tr(
                                " ($it opiniones)",
                                " ($it reviews)",
                                " ($it avis)",
                                " ($it Bewertungen)",
                                " ($it recensioni)",
                                "（レビュー ${it} 件）",
                            ) } ?: "") + " · ",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(distanceText(place.distanceMeters), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                when {
                    state.source == NearbySource.GOOGLE -> tr(
                        "Mejor valorados cerca de ti. Datos de Google.",
                        "Top rated near you. Data from Google.",
                        "Les mieux notés près de chez toi. Données de Google.",
                        "Am besten bewertet in deiner Nähe. Daten von Google.",
                        "I meglio valutati vicino a te. Dati di Google.",
                        "近くの高評価スポット。データ：Google。",
                    )
                    state.googleFailed -> tr(
                        "Google no respondió; se muestran sitios cercanos de OpenStreetMap, sin valoraciones.",
                        "Google did not respond; showing nearby places from OpenStreetMap, without ratings.",
                        "Google n’a pas répondu\u00A0; voici des lieux proches d’OpenStreetMap, sans notes.",
                        "Google hat nicht geantwortet; ich zeige Orte in der Nähe von OpenStreetMap, ohne Bewertungen.",
                        "Google non ha risposto; mostro luoghi vicini da OpenStreetMap, senza valutazioni.",
                        "Google から応答がないため、OpenStreetMap の近くの場所を評価なしで表示しています。",
                    )
                    hasGoogleKey -> tr(
                        "Sitios cercanos de OpenStreetMap, sin valoraciones.",
                        "Nearby places from OpenStreetMap, without ratings.",
                        "Lieux à proximité d’OpenStreetMap, sans notes.",
                        "Orte in der Nähe von OpenStreetMap, ohne Bewertungen.",
                        "Luoghi vicini da OpenStreetMap, senza valutazioni.",
                        "OpenStreetMap の近くの場所（評価なし）。",
                    )
                    else -> tr(
                        "Ordenados por cercanía (datos de OpenStreetMap). Las valoraciones requieren activar Google Places.",
                        "Sorted by distance (OpenStreetMap data). Ratings require enabling Google Places.",
                        "Triés par distance (données OpenStreetMap). Les notes nécessitent d’activer Google Places.",
                        "Nach Entfernung sortiert (OpenStreetMap-Daten). Bewertungen setzen die Aktivierung von Google Places voraus.",
                        "Ordinati per distanza (dati OpenStreetMap). Le valutazioni richiedono l’attivazione di Google Places.",
                        "距離順（OpenStreetMap のデータ）。評価を表示するには Google Places を有効にする必要があります。",
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill(tr(
                    "Cómo llegar",
                    "Directions",
                    "Itinéraire",
                    "Route",
                    "Indicazioni",
                    "経路",
                ), Icons.Rounded.Directions, accent, Modifier.weight(1f)) {
                    val uri = Uri.parse("geo:${place.latitude},${place.longitude}?q=${place.latitude},${place.longitude}(${Uri.encode(place.name)})")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                ActionPill("Google", Icons.Rounded.Search, accent, Modifier.weight(1f)) {
                    com.wakeagenda.app.ui.home.openGoogleSearch(context, place.name, place.address)
                }
            }
            if (state.places.size > 1) {
                ActionPill(tr(
                    "Otra sugerencia",
                    "Another suggestion",
                    "Une autre suggestion",
                    "Noch ein Vorschlag",
                    "Un altro suggerimento",
                    "別の提案",
                ), Icons.Rounded.Refresh, accent, Modifier.fillMaxWidth(), onClick = onNext)
            }
        }
    }
}

@Composable
private fun TvResultCard(category: IdeaCategory, state: SuggestState.Tv, onNext: () -> Unit) {
    val p = state.picks[state.index]
    val accent = category.accent()
    val zone = java.time.ZoneId.systemDefault()
    val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    fun hour(sec: Long) = java.time.Instant.ofEpochSecond(sec).atZone(zone).format(fmt)
    SoftCard(container = MaterialTheme.colorScheme.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                tr(
                    "Hoy en la tele · ${TvSelection.genreLabel(p.genre)}",
                    "On TV today · ${TvSelection.genreLabel(p.genre)}",
                    "À la télé aujourd’hui · ${TvSelection.genreLabel(p.genre)}",
                    "Heute im Fernsehen · ${TvSelection.genreLabel(p.genre)}",
                    "In TV oggi · ${TvSelection.genreLabel(p.genre)}",
                    "今日のテレビ · ${TvSelection.genreLabel(p.genre)}",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = accent,
            )
            Text(p.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${hour(p.startSec)} – ${hour(p.endSec)} · ${p.channel}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (p.description.isNotBlank()) {
                Text(
                    p.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                tr(
                    "Programación de TDTChannels; puede cambiar. Antena 3 y laSexta no están en esta guía.",
                    "Schedule from TDTChannels; it may change. Antena 3 and laSexta are not in this guide.",
                    "Programme issu de TDTChannels\u00A0; il peut changer. Antena 3 et laSexta ne figurent pas dans ce guide.",
                    "Programm von TDTChannels; es kann sich ändern. Antena 3 und laSexta sind in diesem Programm nicht enthalten.",
                    "Programmazione di TDTChannels; può cambiare. Antena 3 e laSexta non sono presenti in questa guida.",
                    "番組表は TDTChannels のもので、変更される場合があります。Antena 3 と laSexta はこの番組表にありません。",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            if (state.picks.size > 1) {
                ActionPill(tr(
                    "Otra sugerencia",
                    "Another suggestion",
                    "Une autre suggestion",
                    "Noch ein Vorschlag",
                    "Un altro suggerimento",
                    "別の提案",
                ), Icons.Rounded.Refresh, accent, Modifier.fillMaxWidth(), onClick = onNext)
            }
        }
    }
}

@Composable
private fun ActionPill(text: String, icon: ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

private fun distanceText(meters: Int): String =
    if (meters < 1000) tr(
        "a $meters m",
        "$meters m away",
        "à $meters m",
        "$meters m entfernt",
        "a $meters m",
        "${meters} m 先",
    ) else { val km = String.format(com.wakeagenda.app.i18n.appLocale(), "%.1f", meters / 1000.0); tr(
        "a $km km",
        "$km km away",
        "à $km km",
        "$km km entfernt",
        "a $km km",
        "${km} km 先",
    ) }
