package ru.vovten.gallery.data

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import ru.vovten.gallery.logic.cacheKey
import java.io.File

/**
 * Disk cache of clips the player has already downloaded.
 *
 * A clip is written to the cache as it streams, so the second viewing of the same
 * file comes from the phone and does not touch the server at all. The cache lives
 * in the app's private storage, survives restarts and is trimmed least-recently-used
 * once it grows past [MAX_BYTES].
 *
 * The player asks for a URL with the access token inside, and the token changes
 * between sessions: [cacheKey] drops it, so the same clip is found in the cache no
 * matter which token is current.
 */
@UnstableApi
object VideoCache {
    /** Two gigabytes holds roughly twenty phone-uploaded clips. */
    private const val MAX_BYTES = 2L * 1024 * 1024 * 1024

    private var instance: SimpleCache? = null
    private var factory: CacheDataSource.Factory? = null

    /** The single cache instance; media3 forbids two on the same folder. */
    @Synchronized
    private fun cache(context: Context): SimpleCache {
        instance?.let { return it }
        val dir = File(context.filesDir, "video-cache")
        val made =
            SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(MAX_BYTES),
                StandaloneDatabaseProvider(context.applicationContext),
            )
        instance = made
        return made
    }

    /** Data source that reads from the cache first and downloads only what is missing. */
    @Synchronized
    fun dataSource(context: Context): CacheDataSource.Factory {
        factory?.let { return it }
        val app = context.applicationContext
        val made =
            CacheDataSource.Factory()
                .setCache(cache(app))
                .setUpstreamDataSourceFactory(DefaultDataSource.Factory(app))
                // A broken cache entry must not stop playback: the clip is fetched again.
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .setCacheKeyFactory { spec -> cacheKey(spec.uri.toString()) }
        factory = made
        return made
    }

    /** How much disk the cache uses, for the settings screen. */
    @Synchronized
    fun usedBytes(context: Context): Long {
        val dir = File(context.filesDir, "video-cache")
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /** Empties the cache; the files on the server are untouched. */
    @Synchronized
    fun clear() {
        instance?.let { cache ->
            cache.keys.toList().forEach { cache.removeResource(it) }
        }
    }
}
