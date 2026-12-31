package com.glasstube.app.util

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight uncaught-exception recorder so if a crash occurs on a user device
 * without adb/logcat, the exact stack trace can be copied on the next launch.
 */
object CrashGuard {
    private const val TAG = "PixcleTubeCrash"
    private const val FILE_NAME = "last_crash.txt"
    private val installed = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val report = buildString {
                    appendLine("Thread: ${thread.name}")
                    appendLine("${throwable.javaClass.name}: ${throwable.message.orEmpty()}")
                    append(sw.toString().lineSequence().take(30).joinToString("\n"))
                }
                Log.e(TAG, report)
                val out = File(appContext.filesDir, FILE_NAME)
                out.writeText(report)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (file.exists() && file.length() > 0L) file.readText().take(4000) else null
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.exists()) file.delete()
        }
    }
}
