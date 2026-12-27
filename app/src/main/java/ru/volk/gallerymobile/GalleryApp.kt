package ru.volk.gallerymobile

import android.app.Application
import androidx.work.Configuration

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
}
