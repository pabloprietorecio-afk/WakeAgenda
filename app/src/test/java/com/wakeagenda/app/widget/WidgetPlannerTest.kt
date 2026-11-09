package com.wakeagenda.app.widget

import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.ui.theme.AccentPalette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

class WidgetPlannerTest {

    private val zone = ZoneId.of("Europe/Madrid")

    // 9/11/2026 es lunes.
    private fun at(day: Int, hour: Int, minute: Int) = ZonedDateTime.of(2026, 11, day, hour, minute, 0, 0, zone)
    private fun ms(day: Int, hour: Int, minute: Int) = at(day, hour, minute).toInstant().toEpochMilli()

    private val now = at(9, 5, 20)

    @Before fun spanish() = LanguageManager.overrideForTests(AppLanguage.ES)
    @After fun reset() = LanguageManager.overrideForTests(null)

    @Test
    fun nextAlarmIsTheEarliestEnabledOne() {
        val work = Alarm(id = 1, hour = 6, minute = 45, label = "Trabajo", repeatMode = RepeatMode.WEEKDAYS)
        val nap = Alarm(id = 2, hour = 5, minute = 0, label = "Ya ha pasado hoy")
        val off = Alarm(id = 3, hour = 6, minute = 0, enabled = false)
        val next = WidgetPlanner.nextAlarm(listOf(nap, work, off), now)!!
        assertEquals(1L, next.alarmId)
        assertEquals("06:45", next.time)
        assertEquals("Hoy", next.dayLabel)
        assertEquals("Lun a vie · Trabajo", next.detail)
        assertEquals(ms(9, 6, 45), next.atMillis)
    }

    @Test
    fun dayLabelSaysTomorrowOrTheShortDay() {
        val alarm = Alarm(id = 1, hour = 5, minute = 0)
        assertEquals("Mañana", WidgetPlanner.nextAlarm(listOf(alarm), now)!!.dayLabel)
        assertEquals("Mié 11", WidgetPlanner.dayLabel(now.toLocalDate().plusDays(2), now.toLocalDate()))
    }

    @Test
    fun noEnabledAlarmMeansNoNextAlarm() {
        assertNull(WidgetPlanner.nextAlarm(listOf(Alarm(id = 1, hour = 7, minute = 0, enabled = false)), now))
        assertNull(WidgetPlanner.nextAlarm(emptyList(), now))
    }

    @Test
    fun todayEventsSkipEndedOnesAndPutAllDayFirst() {
        val ended = Event(id = 1, title = "Desayuno", startMillis = ms(9, 4, 0), endMillis = ms(9, 5, 0))
        val meeting = Event(id = 2, title = "Reunión", startMillis = ms(9, 9, 0), location = "Oficina", category = EventCategory.WORK)
        val birthday = Event(id = 3, title = "Cumpleaños de Ana", startMillis = ms(9, 9, 0), allDay = true, category = EventCategory.BIRTHDAY)
        val tomorrow = Event(id = 4, title = "Viaje", startMillis = ms(10, 10, 0))
        val events = WidgetPlanner.todayEvents(listOf(ended, meeting, birthday, tomorrow), now)
        assertEquals(listOf("Cumpleaños de Ana", "Reunión"), events.map { it.title })
        assertEquals("Todo el día", events[0].time)
        assertEquals("09:00", events[1].time)
        assertEquals("Oficina", events[1].place)
        assertEquals(EventCategory.WORK, events[1].category)
    }

    @Test
    fun questionKeepsTheRightAnswerAmongThreeOptions() {
        val q = Question(QuestionCategory.SCIENCE, "¿Qué planeta tiene un día más largo que su año?", listOf("Mercurio", "Venus", "Marte", "Júpiter"), 1)
        repeat(20) { seed ->
            val three = QuestionOfTheDay.threeOptions(q, Random(seed))
            assertEquals(3, three.options.size)
            assertEquals("Venus", three.options[three.correctIndex])
            assertEquals(3, three.options.toSet().size)
        }
        assertTrue(QuestionOfTheDay.fits(QuestionOfTheDay.threeOptions(q, Random(1))))
    }

    @Test
    fun widgetTextIsReadableInEveryTheme() {
        val palettes = listOf(
            AccentPalette.Orange, AccentPalette.Ocean, AccentPalette.Forest, AccentPalette.Sunset,
            AccentPalette.Midnight, AccentPalette.Sand, AccentPalette.Gold,
        )
        palettes.forEach { palette ->
            listOf(Tones.light(palette), Tones.dark(palette)).forEach { t ->
                fun check(name: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color, min: Float = 4.5f) {
                    val ratio = Tones.contrast(fg, bg)
                    assertTrue("$name: ${"%.2f".format(ratio)} < $min ($palette)", ratio >= min)
                }
                check("texto", t.onSurface, t.surface)
                check("texto en fila", t.onSurface, t.tile)
                check("texto suave", t.onSurfaceSoft, t.surface)
                check("texto suave en fila", t.onSurfaceSoft, t.tile)
                check("acento", t.accentText, t.accentSoft)
                check("acento sobre fondo", t.accentText, t.surface)
                check("botón", t.onAccent, t.accent)
                EventCategory.entries.forEach { check("categoría $it", t.text(Hues.of(it)), t.soft(Hues.of(it))) }
                check("acierto", t.text(Hues.GREEN), t.soft(Hues.GREEN))
                check("fallo", t.text(Hues.PINK), t.soft(Hues.PINK))
                check("icono del tiempo", t.text(Hues.AMBER), t.surface, min = 3f)
            }
        }
    }
}
