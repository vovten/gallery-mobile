package ru.vovten.gallery.data

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The last app crash — into a file, and on the next launch to the server.
 *
 * Why: the device is at the owner's place, not at the developer's. Without it
 * "the app closed" is only a fact, not a stack trace. We write to filesDir, send
 * to /api/client-log on start and remove the file.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"

    /** Install the handler: save the text and hand the exception to the system as usual. */
    fun install(context: Context) {
        val app = context.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, err ->
            try {
                save(app, thread, err)
            } catch (_: Throwable) {
                // saving failed — do not stop the system from saying "app has stopped"
            }
            prev?.uncaughtException(thread, err)
        }
    }

    fun save(
        context: Context,
        thread: Thread,
        err: Throwable,
    ) {
        val sw = StringWriter()
        err.printStackTrace(PrintWriter(sw))
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text =
            buildString {
                append("когда: ").append(stamp).append('\n')
                append("поток: ").append(thread.name).append('\n')
                append("android: ").append(Build.VERSION.SDK_INT).append('\n')
                append("устройство: ").append(Build.MANUFACTURER).append(' ')
                append(Build.MODEL).append('\n')
                append(sw)
            }
        File(context.filesDir, FILE).writeText(text.take(19000))
    }

    /** Send what has piled up and remove the file. Silently: the network may be down. */
    suspend fun flush(context: Context) {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) {
            return
        }
        val text =
            try {
                f.readText()
            } catch (e: Exception) {
                return
            }
        try {
            ApiFactory.api(context).clientLog(ClientLogRequest(text))
            f.delete()
        } catch (e: Exception) {
            // it did not work — the file stays until the next launch
        }
    }

    /**
     * One line of "which version the person runs" at start-up.
     *
     * Why: the question "the spinner is still huge" cannot be answered without
     * knowing which APK is actually installed. Let the server know instead of me
     * guessing.
     */
    suspend fun hello(context: Context) {
        val pm = context.packageManager
        val ver: String
        val code: String
        try {
            @Suppress("DEPRECATION")
            val pi = pm.getPackageInfo(context.packageName, 0)
            ver = pi.versionName ?: "?"
            @Suppress("DEPRECATION")
            val c = pi.versionCode
            code = c.toString()
        } catch (e: Exception) {
            return
        }
        val text =
            "запуск: версия $ver ($code), android ${Build.VERSION.SDK_INT}, " +
                "${Build.MANUFACTURER} ${Build.MODEL}"
        try {
            ApiFactory.api(context).clientLog(ClientLogRequest(text))
        } catch (e: Exception) {
            // network is down — no problem, the next attempt comes on the next launch
        }
    }

    /**
     * A short note about a person's action — into the same server journal.
     *
     * Needed for complaints like "the button does not work": the server journal
     * only shows requests, while "there was a tap but no handler was called" and
     * "the tap never reached the screen" look identical. One line per action
     * settles the argument.
     */
    suspend fun note(
        context: Context,
        text: String,
    ) {
        try {
            ApiFactory.api(context).clientLog(ClientLogRequest(text.take(500)))
        } catch (e: Exception) {
            // network is down — no problem, this is diagnostics, not data
        }
    }

    /** What to show the person in the settings: the first line of the exception. */
    fun lastLine(context: Context): String {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) {
            return ""
        }
        return try {
            f.readLines().firstOrNull { it.contains("Exception") || it.contains("Error") }
                ?.trim()?.take(120) ?: ""
        } catch (e: Exception) {
            ""
        }
    }
}
