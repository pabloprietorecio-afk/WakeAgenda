package com.wakeagenda.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wakeagenda.app.domain.usecase.RescheduleAllUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Las alarmas de AlarmManager se pierden al reiniciar o actualizar la app: las reprogramamos. */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var rescheduleAll: RescheduleAllUseCase
    @Inject lateinit var timer: TimerManager
    @Inject lateinit var dailySummary: com.wakeagenda.app.agenda.DailySummary
    @Inject lateinit var smartAlerts: com.wakeagenda.app.assistant.SmartAlertStore

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                rescheduleAll()
                timer.restore()
                dailySummary.refresh()
                runCatching { com.wakeagenda.app.assistant.SmartAlertScheduler.arm(context, smartAlerts) }
                runCatching { com.wakeagenda.app.assistant.ScheduledOpens.restore(context) }
            } finally {
                pending.finish()
            }
        }
    }
}
