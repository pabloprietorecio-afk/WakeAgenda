package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportedEditsTest {
    private val hour = 60L * 60 * 1000
    private val base = Event(
        id = 3, title = "Dentista", startMillis = 1_800_000_000_000L, endMillis = 1_800_000_000_000L + hour,
        location = "Calle Mayor 1", description = "Llevar informe", reminders = listOf(15), externalId = "cal:42:1800000000000",
    )

    @Test
    fun nothingChangedMeansNothingToWrite() {
        assertTrue(ImportedEdits.changedFields(base, base.copy()).isEmpty())
        assertFalse(ImportedEdits.remindersChanged(base, base.copy()))
    }

    @Test
    fun onlyTheFieldsTheUserChangedAreWritten() {
        val edited = base.copy(title = "Dentista (revisión)", location = "Calle Mayor 3")
        assertEquals(setOf(DeviceField.TITLE, DeviceField.LOCATION), ImportedEdits.changedFields(base, edited))
    }

    @Test
    fun spacesAndSecondsAreNotChanges() {
        // El editor recorta espacios y trabaja al minuto: no son cambios del usuario.
        val edited = base.copy(title = " Dentista ", startMillis = base.startMillis + 30_000, endMillis = base.endMillis + 30_000)
        assertTrue(ImportedEdits.changedFields(base.copy(startMillis = base.startMillis), edited).isEmpty())
    }

    @Test
    fun aDefaultEndAndTheSameExplicitEndAreEqual() {
        // Sin fin guardado (0 = una hora) y con el fin explícito a la hora: es lo mismo.
        val noEnd = base.copy(endMillis = 0L)
        assertTrue(ImportedEdits.changedFields(noEnd, base).isEmpty())
    }

    @Test
    fun movingTheEventIsATimingChange() {
        val edited = base.copy(startMillis = base.startMillis + hour, endMillis = base.endMillis + hour)
        assertEquals(setOf(DeviceField.TIMING), ImportedEdits.changedFields(base, edited))
    }

    @Test
    fun changingTheRepetitionAlsoRewritesTheTimes() {
        val edited = base.copy(repeat = EventRepeat.WEEKLY)
        val changed = ImportedEdits.changedFields(base, edited)
        assertEquals(setOf(DeviceField.REPEAT), changed)
        val plan = ImportedEdits.plan(changed, rowRecurring = false, rowIsException = false, seriesKey = false, descriptionWasCut = false)!!
        assertEquals(setOf(DeviceField.REPEAT, DeviceField.TIMING), plan.fields)
        assertFalse(plan.skipped)
    }

    @Test
    fun remindersAreComparedAsASet() {
        assertFalse(ImportedEdits.remindersChanged(base.copy(reminders = listOf(60, 15)), base.copy(reminders = listOf(15, 60))))
        assertTrue(ImportedEdits.remindersChanged(base, base.copy(reminders = emptyList())))
    }

    @Test
    fun oneOccurrenceOfASeriesTheAppCannotRepresentIsNotWritten() {
        // La fila del móvil es la serie entera: cambiarla movería todas las fechas.
        assertNull(ImportedEdits.plan(setOf(DeviceField.TITLE), rowRecurring = true, rowIsException = false, seriesKey = false, descriptionWasCut = false))
    }

    @Test
    fun aSeriesImportedAsSuchCanBeEdited() {
        val plan = ImportedEdits.plan(setOf(DeviceField.TITLE, DeviceField.TIMING), rowRecurring = true, rowIsException = false, seriesKey = true, descriptionWasCut = false)
        assertEquals(setOf(DeviceField.TITLE, DeviceField.TIMING), plan!!.fields)
    }

    @Test
    fun aModifiedOccurrenceCannotStartRepeating() {
        assertNull(ImportedEdits.plan(setOf(DeviceField.REPEAT), rowRecurring = false, rowIsException = true, seriesKey = false, descriptionWasCut = false))
        assertEquals(
            setOf(DeviceField.TITLE),
            ImportedEdits.plan(setOf(DeviceField.TITLE), rowRecurring = false, rowIsException = true, seriesKey = false, descriptionWasCut = false)!!.fields,
        )
    }

    @Test
    fun notesCutOnImportAreNeverWrittenBack() {
        val long = base.copy(description = "x".repeat(ImportedEdits.IMPORTED_DESCRIPTION_MAX))
        assertTrue(ImportedEdits.descriptionWasCut(long))
        assertFalse(ImportedEdits.descriptionWasCut(base))
        val plan = ImportedEdits.plan(setOf(DeviceField.DESCRIPTION, DeviceField.TITLE), rowRecurring = false, rowIsException = false, seriesKey = false, descriptionWasCut = true)!!
        assertEquals(setOf(DeviceField.TITLE), plan.fields)
        assertTrue(plan.skipped)
    }

    @Test
    fun instanceBeginIsReadFromTheImportKey() {
        assertEquals(1_800_000_000_000L, CalendarImport.instanceBeginOf("cal:42:1800000000000"))
        assertNull(CalendarImport.instanceBeginOf("cal:42:series"))
        assertNull(CalendarImport.instanceBeginOf(null))
        assertNull(CalendarImport.instanceBeginOf("gmail:1"))
    }

    @Test
    fun onlyProblemsAreReportedToTheUser() {
        assertFalse(CalendarWriteResult.DONE.needsNotice)
        assertFalse(CalendarWriteResult.NOTHING.needsNotice)
        assertTrue(CalendarWriteResult.NO_PERMISSION.needsNotice)
        assertTrue(CalendarWriteResult.READ_ONLY.needsNotice)
        assertTrue(CalendarWriteResult.FAILED.needsNotice)
    }

    @Test
    fun eventsTiedToThePhoneCalendarAreDetected() {
        assertTrue(base.touchesPhoneCalendar)
        assertTrue(base.copy(externalId = null, calendarLinks = "5:77:v2abc").touchesPhoneCalendar)
        assertFalse(base.copy(externalId = null).touchesPhoneCalendar)
    }
}
