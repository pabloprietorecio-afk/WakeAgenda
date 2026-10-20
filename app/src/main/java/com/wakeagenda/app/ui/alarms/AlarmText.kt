package com.wakeagenda.app.ui.alarms

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import java.time.DayOfWeek

val shortDayNames = listOf("L", "M", "X", "J", "V", "S", "D")
private val dayNames = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

fun Alarm.timeText(): String = "%02d:%02d".format(hour, minute)

fun Alarm.repeatSummary(): String = when (repeatMode) {
    RepeatMode.ONCE -> "Una vez"
    RepeatMode.DAILY -> "Todos los días"
    RepeatMode.WEEKDAYS -> "Lun a vie"
    RepeatMode.WEEKENDS -> "Sáb y dom"
    RepeatMode.CUSTOM -> {
        val days = DayOfWeek.entries.filter { DaysMask.has(customDaysMask, it) }
        if (days.isEmpty()) "Una vez" else days.joinToString(" · ") { dayNames[it.value - 1] }
    }
}
