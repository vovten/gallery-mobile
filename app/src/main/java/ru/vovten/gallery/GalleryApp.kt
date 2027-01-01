package ru.vovten.gallery

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.work.Configuration
import ru.vovten.gallery.data.PhoneUpload
import ru.vovten.gallery.data.Settings

/**
 * A custom Application — only to hand WorkManager its configuration.
 *
 * On some firmware (HyperOS on Redmi among them) WorkManager's automatic
 * initialisation does not happen and `WorkManager.getInstance()` throws
 * "WorkManager is not initialized properly". Implementing [Configuration.Provider]
 * plus manual initialisation in [ru.vovten.gallery.data.PhoneUpload] covers that
 * case.
 */
class GalleryApp : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    /** When the upload was last woken up because of a new photo. */
    private var wokeAt = 0L

    /**
     * A new photo in the gallery is a reason to send it to the server without
     * waiting for the six-hour schedule. We only look at "something changed":
     * MediaStore fires notifications in bursts, so no oftener than once in two
     * minutes.
     */
    override fun onCreate() {
        super.onCreate()
        // The app was opened — upload everything that piled up in the chosen
        // folders right away. Waiting for the person to open settings is wrong:
        // the tick is already set, so the work must run by itself. The queue
        // policy is KEEP, so repeated runs do not create copies.
        wakeOnLaunch()
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(
                    selfChange: Boolean,
                    uri: Uri?,
                ) {
                    wakeUpload()
                }
            }
        try {
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
            contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
        } catch (e: Exception) {
            // The provider refused to register — the schedule still works.
        }
    }

    /** App start: queue the upload if the tick is on. */
    private fun wakeOnLaunch() {
        try {
            if (!Settings.phoneSyncOn(this)) return
            if (Settings.phoneDirs(this).isEmpty()) return
            PhoneUpload.schedule(this)
            PhoneUpload.start(this)
            wokeAt = System.currentTimeMillis()
        } catch (e: Exception) {
            // The app must not crash because of background work.
        }
    }

    private fun wakeUpload() {
        if (!Settings.phoneSyncOn(this)) return
        if (Settings.phoneDirs(this).isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - wokeAt < 120_000L) return
        wokeAt = now
        // A minute, so the file has time to be written: a photo appears in
        // MediaStore before the camera finishes saving it.
        PhoneUpload.start(this, delayMinutes = 1)
    }
}
