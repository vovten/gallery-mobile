package ru.volk.gallerymobile.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import ru.volk.gallerymobile.R
import ru.volk.gallerymobile.ui.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Фоновая заливка фото и видео.
 *
 * Зачем WorkManager: человек нажал «За 3 месяца», положил телефон в карман и
 * заблокировал экран. Обычная корутина из Compose-экрана после этого умирает,
 * а работа нужна долгая — сотни файлов. WorkManager держит задачу живой,
 * повторяет её после сбоя и не даёт запустить вторую копию.
 *
 * Прогресс идёт в двух местах: в StateFlow [PhoneUpload.status] (для экрана,
 * если он открыт) и в уведомлении (чтобы было видно, что происходит).
 */
class PhoneUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val days = inputData.getInt(KEY_DAYS, PhoneUpload.ALL_DAYS)
        return try {
            setForeground(info(0, 0))
            // Пока идёт работа — обновляем шторку теми же числами, что видит экран.
            // Раз в две секунды переписываем шторку: чаще — Android ругается на спам.
            // doWork — не CoroutineScope, поэтому заводим свой, привязанный к текущему.
            val tickerJob = Job(coroutineContext[Job])
            val ticker = CoroutineScope(coroutineContext + tickerJob).launch {
                while (true) {
                    val st = PhoneUpload.status.value
                    notifyProgress(st.done, st.total)
                    delay(2000)
                }
            }
            try {
                PhoneUpload.execute(applicationContext, days)
            } finally {
                ticker.cancel()
                tickerJob.cancel()
            }
            // За один заход берём ограниченную пачку. Если осталось — вернёмся
            // через десять минут, а не будем держать процесс часами.
            if (PhoneUpload.hasMore && Settings.phoneSyncOn(applicationContext)) {
                PhoneUpload.start(applicationContext, PhoneUpload.ALL_DAYS, delayMinutes = 10)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Один-два повтора — сеть моргнула. Дальше не мучаем: человек нажмёт сам.
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    /** Обновить шторку. Отдельным методом: из лямбды launch `this` — уже не воркер. */
    private suspend fun notifyProgress(done: Int, total: Int) {
        setForeground(info(done, total))
    }

    /**
     * С типом сервиса: с Android 14 приложение под targetSdk 34 обязано его
     * указывать, иначе setForeground падает с MissingForegroundServiceTypeException.
     */
    private fun info(done: Int, total: Int) = ForegroundInfo(
        NOTIF_ID,
        progressNotification(done, total),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    )

    private fun progressNotification(done: Int, total: Int) = NotificationCompat.Builder(
        applicationContext, CHANNEL
    )
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(t("Загрузка с телефона", "Uploading from phone"))
        .setContentText(
            if (total > 0) "$done / $total" else t("Готовлюсь", "Preparing")
        )
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setProgress(total.coerceAtLeast(0), done, total <= 0)
        .build()

    companion object {
        const val KEY_DAYS = "days"
        const val CHANNEL = "phone_upload"
        const val NOTIF_ID = 4211

        /** Канал уведомлений создаём один раз; без него прогресс не покажется. */
        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL) != null) return
            val ch = NotificationChannel(
                CHANNEL,
                t("Загрузка фото", "Photo upload"),
                NotificationManager.IMPORTANCE_LOW
            )
            ch.setShowBadge(false)
            mgr.createNotificationChannel(ch)
        }
    }
}
