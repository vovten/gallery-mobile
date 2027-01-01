package ru.vovten.gallery.data

import android.content.Context
import android.provider.MediaStore

/**
 * A phone folder: how many photos and videos it holds and how much space that is.
 *
 * Why: the app used to decide by itself what to upload, and people had no idea
 * where the files came from. Now the whole folder list is shown and only the
 * ticked ones are uploaded.
 */
data class MediaFolder(
    /** Same as MediaStore: "DCIM/Camera", no trailing slash. */
    val path: String,
    val photos: Int,
    val videos: Int,
    val size: Long,
) {
    val name: String get() = path.substringAfterLast('/').ifBlank { path }
}

object MediaFolders {
    /** Every folder with media. One pass over images, one over videos. */
    fun list(context: Context): List<MediaFolder> {
        // key is the path, value is [photos, videos, bytes]
        val acc = HashMap<String, LongArray>()
        for ((uri, video) in listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true,
        )) {
            val cols =
                arrayOf(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    MediaStore.MediaColumns.SIZE,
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
                // No permission — the list stays empty and the screen says so.
            }
        }
        return acc.map { (p, v) -> MediaFolder(p, v[0].toInt(), v[1].toInt(), v[2]) }
            .sortedWith(compareByDescending<MediaFolder> { it.size }.thenBy { it.path })
    }
}
