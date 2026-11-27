package com.shrey.reelvault.fetch

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Downloader(private val userAgent: () -> String) {
    class TooLarge(msg: String) : IOException(msg)

    /** Streams [url] to [dest] through a temp file; returns bytes written. */
    suspend fun download(url: String, dest: File, maxBytes: Long, freeBytes: Long): Long = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", userAgent())
            setRequestProperty("Referer", "https://www.instagram.com/")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val len = conn.contentLengthLong
            if (len > maxBytes) throw TooLarge("File is ${len / 1_000_000} MB")
            if (len > 0 && len > freeBytes - 50_000_000) throw IOException("Not enough storage")
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, dest.name + ".part")
            var total = 0L
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw TooLarge("File too large")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (total == 0L) throw IOException("Empty download")
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true); tmp.delete()
            }
            total
        } catch (e: Exception) {
            File(dest.parentFile, dest.name + ".part").delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }
}
