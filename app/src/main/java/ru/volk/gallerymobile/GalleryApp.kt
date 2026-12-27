package ru.volk.gallerymobile

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.work.Configuration
import ru.volk.gallerymobile.data.PhoneUpload
import ru.volk.gallerymobile.data.Settings

/**
 * Своё Application — только чтобы отдать WorkManager конфигурацию.
 *
 * На части прошивок (в том числе HyperOS на Redmi) автоматическая инициализация
 * WorkManager не срабатывает, и `WorkManager.getInstance()` падает с
 * «WorkManager is not initialized properly». Реализация [Configuration.Provider]
 * плюс ручная инициализация в [ru.volk.gallerymobile.data.PhoneUpload] закрывают
 * этот случай.
 */
class GalleryApp : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    /** Когда последний раз будили выгрузку из-за нового снимка. */
    private var wokeAt = 0L

    /**
     * Новый снимок в галерее — повод отдать его на сервер, не дожидаясь
     * шестичасового расписания. Смотрим только «что-то изменилось»: MediaStore
     * сыплет уведомлениями пачками, поэтому не чаще раза в две минуты.
     */
    override fun onCreate() {
        super.onCreate()
        // Открыли приложение — сразу выгружаем всё, что накопилось в выбранных
        // каталогах. Ждать, пока человек зайдёт в настройки, нельзя: галочка
        // уже стоит, значит работа должна идти сама. Политика очереди KEEP,
        // поэтому повторные запуски не плодят копии.
        wakeOnLaunch()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                wakeUpload()
            }
        }
        try {
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer
            )
            contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer
            )
        } catch (e: Exception) {
            // Провайдер не дал подписаться — расписание всё равно работает.
        }
    }

    /** Запуск приложения: очередь на выгрузку, если галочка включена. */
    private fun wakeOnLaunch() {
        try {
            if (!Settings.phoneSyncOn(this)) return
            if (Settings.phoneDirs(this).isEmpty()) return
            PhoneUpload.schedule(this)
            PhoneUpload.start(this)
            wokeAt = System.currentTimeMillis()
        } catch (e: Exception) {
            // Приложение не должно падать из-за фоновой работы.
        }
    }

    private fun wakeUpload() {
        if (!Settings.phoneSyncOn(this)) return
        if (Settings.phoneDirs(this).isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - wokeAt < 120_000L) return
        wokeAt = now
        // Минута, чтобы файл успел дописаться: снимок появляется в MediaStore
        // раньше, чем камера заканчивает запись.
        PhoneUpload.start(this, delayMinutes = 1)
    }
}
