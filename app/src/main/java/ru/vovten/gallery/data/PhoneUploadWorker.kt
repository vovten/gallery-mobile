package ru.vovten.gallery.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.vovten.gallery.R
import ru.vovten.gallery.ui.t

/**
 * Background upload of photos and videos.
 *
 * Why WorkManager: the person taps "Last 3 months", puts the phone in a pocket
 * and locks the screen. A plain coroutine from a Compose screen dies at that
 * point, while the work is long — hundreds of files. WorkManager keeps the task
 * alive, retries it after a failure and does not let a second copy start.
 *
 * Progress goes to two places: a StateFlow [PhoneUpload.status] (for the screen,
 * if it is open) and the notification (so it is visible what is going on).
 */
class PhoneUploadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val days = inputData.getInt(KEY_DAYS, PhoneUpload.ALL_DAYS)
        return try {
            setForeground(info(0, 0))
            // While the work runs, the shade is updated with the same numbers the
            // screen sees. Once every two seconds: Android complains about spam.
            // doWork is not a CoroutineScope, so we create our own bound to it.
            val tickerJob = Job(coroutineContext[Job])
            val ticker =
                CoroutineScope(coroutineContext + tickerJob).launch {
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
            // One run takes a limited batch. If work is left, we come back in ten
            // minutes instead of keeping the process alive for hours.
            if (PhoneUpload.hasMore && Settings.phoneSyncOn(applicationContext)) {
                PhoneUpload.start(applicationContext, PhoneUpload.ALL_DAYS, delayMinutes = 10)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // One or two retries — the network blinked. No more torture: the person can tap again.
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    /** Refresh the shade. A separate method: inside a launch lambda `this` is not the worker. */
    private suspend fun notifyProgress(
        done: Int,
        total: Int,
    ) {
        setForeground(info(done, total))
    }

    /**
     * With a service type: on Android 14 an app targeting SDK 34 must pass one,
     * or setForeground throws MissingForegroundServiceTypeException.
     */
    private fun info(
        done: Int,
        total: Int,
    ) = ForegroundInfo(
        NOTIF_ID,
        progressNotification(done, total),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )

    private fun progressNotification(
        done: Int,
        total: Int,
    ) = NotificationCompat.Builder(
        applicationContext,
        CHANNEL,
    )
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(t("Загрузка с телефона", "Uploading from phone"))
        .setContentText(
            if (total > 0) "$done / $total" else t("Готовлюсь", "Preparing"),
        )
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setProgress(total.coerceAtLeast(0), done, total <= 0)
        .build()

    companion object {
        const val KEY_DAYS = "days"
        const val CHANNEL = "phone_upload"
        const val NOTIF_ID = 4211

        /** We create the notification channel once; without it the progress will not show. */
        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL) != null) return
            val ch =
                NotificationChannel(
                    CHANNEL,
                    t("Загрузка фото", "Photo upload"),
                    NotificationManager.IMPORTANCE_LOW,
                )
            ch.setShowBadge(false)
            mgr.createNotificationChannel(ch)
        }
    }
}
