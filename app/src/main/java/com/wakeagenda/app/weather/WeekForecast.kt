package com.wakeagenda.app.weather

import com.wakeagenda.app.i18n.tr
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Condiciones de ahora, con los detalles que se muestran en la ventana del tiempo. */
data class CurrentDetail(
    val code: Int,
    val tempC: Int,
    val feelsC: Int,
    val humidity: Int,
    val windKmh: Int,
    val isDay: Boolean,
)

data class HourPoint(val time: LocalDateTime, val tempC: Int, val code: Int, val rainPct: Int, val isDay: Boolean)

data class DayForecast(
    val date: LocalDate,
    val code: Int,
    val maxC: Int,
    val minC: Int,
    val rainPct: Int,
    val rainMm: Double,
    val windKmh: Int,
    val uv: Int,
    val sunrise: LocalTime?,
    val sunset: LocalTime?,
)

/** Hoy y los días siguientes de una ciudad. [hours] son las próximas horas a partir de ahora; [source] el proveedor. */
data class WeekForecast(
    val current: CurrentDetail,
    val hours: List<HourPoint>,
    val days: List<DayForecast>,
    val source: String = "",
    /** Altitud del punto de la previsión en metros; null si no se conoce. */
    val altitudeM: Int? = null,
)

object WeekForecastParser {

    /** Consejo corto para hoy a partir de la previsión; null si no hay nada que destacar. */
    fun adviceFor(today: DayForecast, current: CurrentDetail): String? = when {
        today.code in setOf(95, 96, 99) -> tr(
            "Hay riesgo de tormenta: mejor planes bajo techo.",
            "There is a risk of thunderstorms: better to plan indoors.",
            "Il y a un risque d’orages\u00A0: mieux vaut prévoir quelque chose en intérieur.",
            "Es besteht Gewittergefahr: Plane besser drinnen.",
            "C’è rischio di temporali: meglio programmare al chiuso.",
            "雷雨のおそれがあります。屋内のプランがおすすめです。",
        )
        today.code in setOf(71, 73, 75, 77, 85, 86) -> tr(
            "Se espera nieve: abrígate y ten cuidado al desplazarte.",
            "Snow is expected: dress warmly and take care when travelling.",
            "De la neige est prévue\u00A0: habille-toi chaudement et sois prudent en voyage.",
            "Schnee ist angesagt: Zieh dich warm an und sei beim Reisen vorsichtig.",
            "È prevista neve: vestiti bene e fai attenzione se viaggi.",
            "雪の予報です。暖かい服装で、移動に気をつけてください。",
        )
        today.rainPct >= 60 -> tr(
            "Lleva paraguas: la probabilidad de lluvia es del ${today.rainPct}%.",
            "Take an umbrella: the chance of rain is ${today.rainPct}%.",
            "Prends un parapluie\u00A0: le risque de pluie est de ${today.rainPct}\u00A0%.",
            "Nimm einen Schirm mit: Die Regenwahrscheinlichkeit liegt bei ${today.rainPct}\u00A0%.",
            "Porta un ombrello: la probabilità di pioggia è del ${today.rainPct}%.",
            "傘を持っていきましょう。降水確率は ${today.rainPct}% です。",
        )
        today.maxC >= 32 -> tr(
            "Día de mucho calor: hidrátate y evita las horas centrales.",
            "Very hot day: stay hydrated and avoid the middle of the day.",
            "Journée très chaude\u00A0: bois beaucoup d’eau et évite le milieu de la journée.",
            "Sehr heißer Tag: Trink genug und meide die Mittagszeit.",
            "Giornata molto calda: idratati ed evita le ore centrali.",
            "とても暑い日です。水分をとり、日中の暑い時間帯は避けましょう。",
        )
        today.uv >= 7 -> tr(
            "Índice UV alto (${today.uv}): usa protección solar.",
            "High UV index (${today.uv}): use sun protection.",
            "Indice UV élevé (${today.uv})\u00A0: utilise une protection solaire.",
            "Hoher UV-Index (${today.uv}): Sonnenschutz verwenden.",
            "Indice UV alto (${today.uv}): usa una protezione solare.",
            "UV 指数が高めです（${today.uv}）。日焼け対策をしましょう。",
        )
        today.minC <= 2 -> tr(
            "Mañana helada: abrígate bien al salir.",
            "Frosty morning: dress warmly when you head out.",
            "Matin glacial\u00A0: habille-toi chaudement en sortant.",
            "Frostiger Morgen: zieh dich warm an, wenn du rausgehst.",
            "Mattina gelida: copriti bene quando esci.",
            "冷え込む朝です。出かけるときは暖かくしてください。",
        )
        today.windKmh >= 45 -> tr(
            "Viento fuerte (${today.windKmh} km/h): cuidado en la calle.",
            "Strong wind (${today.windKmh} km/h): take care outside.",
            "Vent fort (${today.windKmh} km/h)\u00A0: fais attention dehors.",
            "Starker Wind (${today.windKmh} km/h): Sei draußen vorsichtig.",
            "Vento forte (${today.windKmh} km/h): fai attenzione all’aperto.",
            "風が強いです（${today.windKmh} km/h）。外では気をつけてください。",
        )
        today.rainPct in 30..59 -> tr(
            "Podría chispear (${today.rainPct}%): un paraguas pequeño no estorba.",
            "It might drizzle (${today.rainPct}%): a small umbrella won't hurt.",
            "Il pourrait bruiner (${today.rainPct}\u00A0%)\u00A0: un petit parapluie ne fera pas de mal.",
            "Es könnte nieseln (${today.rainPct}\u00A0%): Ein kleiner Schirm schadet nicht.",
            "Potrebbe piovigginare (${today.rainPct}%): un piccolo ombrello non guasta.",
            "霧雨が降るかもしれません（${today.rainPct}%）。小さな傘があると安心です。",
        )
        else -> null
    }
}
