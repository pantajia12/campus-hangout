package com.campushangout.android.core.image

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/**
 * Loads profile photos (server-relative addresses such as /api/v1/users/7/photo?v=ab12cd34) with the app's
 * HTTP client, which adds the server address and the token. Decoded photos stay in memory, and a photo
 * that changes gets a new address (the ?v= part), so the cache never shows an old one.
 *
 * Downloads run in their own scope: an avatar that scrolls off screen stops waiting, but the download
 * finishes and is cached for when it comes back.
 */
class ProfileImages(private val client: OkHttpClient) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * BYTES_PER_PIXEL
    }

    /** Two avatars of the same person on screen share one download. */
    private val loading = ConcurrentHashMap<String, Deferred<ImageBitmap?>>()

    /** Addresses that failed recently (deleted photo, offline), so a long list does not retry each frame. */
    private val failedAt = ConcurrentHashMap<String, Long>()

    fun cached(url: String): ImageBitmap? = cache.get(url)

    suspend fun load(url: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        val failed = failedAt[url]
        if (failed != null && System.currentTimeMillis() - failed < RETRY_AFTER_MS) return null
        return loading.computeIfAbsent(url) { scope.async { fetch(url) } }.await()
    }

    private fun fetch(url: String): ImageBitmap? {
        val bitmap = try {
            download(url)
        } catch (e: Exception) {
            null
        }
        if (bitmap != null) {
            cache.put(url, bitmap)
            failedAt.remove(url)
        } else {
            failedAt[url] = System.currentTimeMillis()
        }
        loading.remove(url)
        return bitmap
    }

    private fun download(url: String): ImageBitmap? {
        // The host here is replaced by the chosen server (BaseUrlInterceptor).
        val request = Request.Builder().url(PLACEHOLDER_HOST + url.trimStart('/')).get().build()
        val bytes = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.bytes() ?: return null
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= DECODE_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    private companion object {
        const val PLACEHOLDER_HOST = "http://localhost/"

        /** Avatars are small; this is plenty for the largest one (the edit profile screen). */
        const val DECODE_SIDE = 256
        const val CACHE_BYTES = 16 * 1024 * 1024
        const val BYTES_PER_PIXEL = 4
        const val RETRY_AFTER_MS = 30_000L
    }
}

/** Given to the UI next to the app container, so design-system avatars can show photos. */
val LocalProfileImages = staticCompositionLocalOf<ProfileImages?> { null }
