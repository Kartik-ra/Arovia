package com.arovia.app.util

import android.content.Context
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Very small crash recorder. If the app ever crashes, the stack trace is saved on the phone and shown
 * on the next launch (with a Copy button) so the exact error can be pasted back for fixing.
 * It stays on the phone — nothing is sent anywhere.
 */
object CrashLog {
    private const val FILE = "arovia_crash"
    private const val KEY = "trace"

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val text = "Thread: ${t.name}\n" + sw.toString().take(6000)
                app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, text).commit()
            } catch (_: Throwable) { }
            previous?.uncaughtException(t, e)
        }
    }

    fun read(ctx: Context): String? =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)

    fun clear(ctx: Context) {
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
