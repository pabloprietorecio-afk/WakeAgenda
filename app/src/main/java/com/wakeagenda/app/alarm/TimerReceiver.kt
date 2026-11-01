package com.wakeagenda.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Recibe el fin del temporizador y arranca el servicio que suena. */
@AndroidEntryPoint
class TimerReceiver : BroadcastReceiver() {
    @Inject lateinit var timer: TimerManager

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TimerManager.ACTION_FIRE) return
        timer.onFired()
        ContextCompat.startForegroundService(
            context,
            Intent(context, TimerService::class.java).setAction(TimerManager.ACTION_FIRE),
        )
    }
}
