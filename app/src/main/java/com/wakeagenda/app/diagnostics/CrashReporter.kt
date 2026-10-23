package com.wakeagenda.app.diagnostics

import android.app.Application
import android.content.Intent
import android.os.Process
import com.wakeagenda.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

/**
 * Solo en versiones de prueba (debug): si la app se cierra por un error, abre una pantalla con el error completo
 * para poder copiarlo o compartirlo sin Android Studio. Se instala lo antes posible (attachBaseContext), para
 * cubrir también los fallos de arranque. En la versión de Google Play no hace nada.
 */
object CrashReporter {

    fun install(app: Application) {
        if (!BuildConfig.DEBUG) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val report = buildReport(thread, error)
            runCatching { File(app.filesDir, FILE_NAME).writeText(report) }
            val shown = runCatching {
                app.startActivity(
                    Intent(app, CrashActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra(CrashActivity.EXTRA_REPORT, report),
                )
            }.isSuccess
            if (shown) {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } else {
                previous?.uncaughtException(thread, error)
            }
        }
    }

    private fun buildReport(thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("WakeAgenda ${BuildConfig.VERSION_NAME} (debug)")
            appendLine("Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            appendLine("Hilo: ${thread.name}")
            appendLine()
            append(trace.take(MAX_CHARS))
        }
    }

    const val FILE_NAME = "last_crash.txt"
    private const val MAX_CHARS = 20_000
}
