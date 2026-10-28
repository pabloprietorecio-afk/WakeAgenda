package com.wakeagenda.app.domain

import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.data.local.toDomain
import com.wakeagenda.app.data.local.toEntity
import com.wakeagenda.app.domain.model.DescriptionFamily
import com.wakeagenda.app.domain.model.DescriptionSuggestion
import com.wakeagenda.app.domain.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventAlarmAndDescriptionTest {

    @Test fun eventAlarmIdsRoundTripAndNeverClashWithRealAlarms() {
        val id = AlarmConstants.eventAlarmId(42)
        assertTrue(AlarmConstants.isEventAlarm(id))
        assertEquals(42L, AlarmConstants.eventIdOf(id))
        assertFalse(AlarmConstants.isEventAlarm(1L))
        assertFalse(AlarmConstants.isEventAlarm(999_999L))
        // Cabe en un Int, que es lo que usan los códigos de PendingIntent.
        assertTrue(id <= Int.MAX_VALUE)
    }

    @Test fun alarmReminderSurvivesTheDatabaseMapping() {
        val event = Event(id = 7, title = "Vuelo", startMillis = 1_000L, alarmReminder = true)
        assertTrue(event.toEntity().alarmReminder)
        assertTrue(event.toEntity().toDomain().alarmReminder)
        assertFalse(Event(id = 8, title = "x", startMillis = 1L).toEntity().toDomain().alarmReminder)
    }

    @Test fun recognisesFamiliesIgnoringCaseAndAccents() {
        assertEquals(DescriptionFamily.BIRTHDAY, DescriptionSuggestion.familyOf("Cumpleaños de Ana"))
        assertEquals(DescriptionFamily.MEAL, DescriptionSuggestion.familyOf("COMIDA José"))
        assertEquals(DescriptionFamily.HEALTH, DescriptionSuggestion.familyOf("Médico de cabecera"))
        assertEquals(DescriptionFamily.MEETING, DescriptionSuggestion.familyOf("Reunión de equipo"))
        assertEquals(DescriptionFamily.TRAVEL, DescriptionSuggestion.familyOf("Flight to Rome"))
    }

    @Test fun unknownOrBlankTitlesHaveNoFamily() {
        assertNull(DescriptionSuggestion.familyOf("Pintar la valla"))
        assertNull(DescriptionSuggestion.familyOf("   "))
        assertEquals("", DescriptionSuggestion.suggest("  "))
    }
}
