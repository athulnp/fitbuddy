package com.fitbuddy.core.media

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** HTTP status that is not a network failure, such as 404. */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/** Thrown when the server sends more than allowed, which also guards against a wrong manifest. */
class TooLargeException : IOException("Response larger than allowed")

/** The network boundary of the media manager, so its logic can be tested without a server. */
interface MediaDownloader {
    /** Streams [url] into [output]; stops with [TooLargeException] past [maxBytes]. Cancellable between chunks. */
    suspend fun download(url: String, output: OutputStream, maxBytes: Long, onProgress: (Long) -> Unit)
}

/** Platform `HttpURLConnection`: no extra networking library for a handful of small static files. */
class HttpMediaDownloader(
    private val connectTimeoutMillis: Int = 10_000,
    private val readTimeoutMillis: Int = 20_000,
) : MediaDownloader {

    override suspend fun download(url: String, output: OutputStream, maxBytes: Long, onProgress: (Long) -> Unit) =
        withContext(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = connectTimeoutMillis
                connection.readTimeout = readTimeoutMillis
                connection.instanceFollowRedirects = true
                val code = connection.responseCode
                if (code !in 200..299) throw HttpStatusException(code)
                if (connection.contentLengthLong > maxBytes) throw TooLargeException()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) throw TooLargeException()
                        output.write(buffer, 0, read)
                        onProgress(total)
                    }
                }
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        const val BUFFER_BYTES = 16 * 1024
    }
}

internal fun File.ensureDirectory(): File = apply { mkdirs() }
