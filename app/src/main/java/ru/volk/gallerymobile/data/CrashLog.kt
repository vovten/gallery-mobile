package ru.volk.gallerymobile.data

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Последний краш приложения — в файл, а при следующем запуске на сервер.
 *
 * Зачем: устройство у владельца, а не у разработчика. Без этого «приложение
 * закрылось» — это только факт, а не стектрейс. Пишем в filesDir, при старте
 * отправляем на /api/client-log и файл убираем.
 */
object CrashLog {

    private const val FILE = "last_crash.txt"

    /** Ставим обработчик: сохранить текст и отдать исключение системе как обычно. */
    fun install(context: Context) {
        val app = context.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, err ->
            try {
                save(app, thread, err)
            } catch (_: Throwable) {
                // сохранить не смогли — не мешаем системе показать «приложение закрылось»
            }
            prev?.uncaughtException(thread, err)
        }
    }

    fun save(context: Context, thread: Thread, err: Throwable) {
        val sw = StringWriter()
        err.printStackTrace(PrintWriter(sw))
        val when_ = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = buildString {
            append("когда: ").append(when_).append('\n')
            append("поток: ").append(thread.name).append('\n')
            append("android: ").append(Build.VERSION.SDK_INT).append('\n')
            append("устройство: ").append(Build.MANUFACTURER).append(' ')
            append(Build.MODEL).append('\n')
            append(sw)
        }
        File(context.filesDir, FILE).writeText(text.take(19000))
    }

    /** Отправить накопленное и убрать файл. Молча: сеть может быть недоступна. */
    suspend fun flush(context: Context) {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) { return }
        val text = try {
            f.readText()
        } catch (e: Exception) {
            return
        }
        try {
            ApiFactory.api(context).clientLog(ClientLogRequest(text))
            f.delete()
        } catch (e: Exception) {
            // не вышло — файл останется до следующего запуска
        }
    }

    /** Что показать человеку в настройках: первая строка исключения. */
    fun lastLine(context: Context): String {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) { return "" }
        return try {
            f.readLines().firstOrNull { it.contains("Exception") || it.contains("Error") }
                ?.trim()?.take(120) ?: ""
        } catch (e: Exception) {
            ""
        }
    }
}
