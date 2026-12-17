package com.tcltv.sahne.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads and caches the little team crests shown beside scores. They are decoded small once, kept in memory for the
 * session and saved in the cache folder so later launches and score refreshes don't fetch them again.
 */
class TeamLogos(context: Context) {

    private val dir = File(context.applicationContext.cacheDir, "team_logos")
    private val memory = LruCache<String, ImageBitmap>(MEMORY_ENTRIES)
    private val lock = Mutex()

    suspend fun load(url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        memory.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            lock.withLock {
                memory.get(url)?.let { return@withLock it }
                val file = File(dir, sha1(url) + ".png")
                var image = if (file.isFile) decode(file) else null
                if (image == null) {
                    val bytes = download(url) ?: return@withLock null
                    image = decode(bytes)
                    if (image != null) {
                        runCatching {
                            dir.mkdirs()
                            file.writeBytes(bytes)
                        }
                    }
                }
                image?.also { memory.put(url, it) }
            }
        }
    }

    private fun download(url: String): ByteArray? = try {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", BROWSER_UA)
            connection.setRequestProperty("Accept", "image/*,*/*;q=0.8")
            if (url.contains("flashscore")) connection.setRequestProperty("Referer", "https://www.flashscore.com/")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                null
            } else {
                connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (out.size() + read > MAX_BYTES) return null
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
            }
        } finally {
            connection.disconnect()
        }
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

    private fun decode(file: File): ImageBitmap? = decodeBytes { options -> BitmapFactory.decodeFile(file.path, options) }

    private fun decode(bytes: ByteArray): ImageBitmap? = decodeBytes { options -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }

    private fun decodeBytes(factory: (BitmapFactory.Options?) -> android.graphics.Bitmap?): ImageBitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        factory(bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= TARGET_PX) sample *= 2
        val bitmap = factory(BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
        // Binder-free copy into an immutable bitmap scaled to the slot size: logos are drawn at ~32dp, not 500px.
        val scale = minOf(1f, TARGET_PX.toFloat() / maxOf(bitmap.width, bitmap.height))
        val scaled = if (scale < 1f) {
            android.graphics.Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        if (scaled !== bitmap) bitmap.recycle()
        scaled.asImageBitmap()
    }.getOrNull()

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TARGET_PX = 112
        const val MAX_BYTES = 2 * 1024 * 1024
        const val TIMEOUT_MS = 6_000
        const val MEMORY_ENTRIES = 96
        const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}
