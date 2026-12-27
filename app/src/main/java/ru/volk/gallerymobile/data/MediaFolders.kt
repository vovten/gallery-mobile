package ru.volk.gallerymobile.data

import android.content.Context
import android.provider.MediaStore

/**
 * Каталог телефона: сколько в нём снимков и видео и сколько это места.
 *
 * Зачем: раньше приложение само решало, что выгружать, и человек не понимал,
 * откуда берутся файлы. Теперь список каталогов показывается целиком, а
 * выгружаются только отмеченные.
 */
data class MediaFolder(
    /** Как в MediaStore: «DCIM/Camera», без хвостового слэша. */
    val path: String,
    val photos: Int,
    val videos: Int,
    val size: Long
) {
    val name: String get() = path.substringAfterLast('/').ifBlank { path }
}

object MediaFolders {

    /** Все каталоги с медиа. Один проход по картинкам и один по видео. */
    fun list(context: Context): List<MediaFolder> {
        // ключ — путь, значение — [фото, видео, байты]
        val acc = HashMap<String, LongArray>()
        for ((uri, video) in listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true
        )) {
            val cols = arrayOf(
                MediaStore.MediaColumns.RELATIVE_PATH,
                MediaStore.MediaColumns.SIZE
            )
            try {
                context.contentResolver.query(uri, cols, null, null, null)?.use { c ->
                    val iPath = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    val iSize = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    if (iPath < 0) return@use
                    while (c.moveToNext()) {
                        val rel = (c.getString(iPath) ?: return@use).trimEnd('/')
                        if (rel.isBlank()) continue
                        val v = acc.getOrPut(rel) { LongArray(3) }
                        if (video) v[1]++ else v[0]++
                        v[2] += c.getLong(iSize)
                    }
                }
            } catch (e: Exception) {
                // Нет разрешения — список будет пустым, экран скажет об этом.
            }
        }
        return acc.map { (p, v) -> MediaFolder(p, v[0].toInt(), v[1].toInt(), v[2]) }
            .sortedWith(compareByDescending<MediaFolder> { it.size }.thenBy { it.path })
    }
}
