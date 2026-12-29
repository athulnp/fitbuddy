package com.fitbuddy.data.backup

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FileTooLargeException : IOException("File too large")

/** Reads and writes documents picked through the Storage Access Framework, off the main thread. */
class DocumentFiles(private val resolver: ContentResolver) {

    /** Throws [FileTooLargeException] past [maxBytes], so a wrong pick cannot exhaust memory. */
    suspend fun readText(uri: Uri, maxBytes: Long): String = withContext(Dispatchers.IO) {
        val stream = resolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
        val bytes = stream.use { it.readAtMost(maxBytes + 1) }
        if (bytes.size > maxBytes) throw FileTooLargeException()
        bytes.decodeToString()
    }

    suspend fun writeText(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        // "wt" truncates, so overwriting a longer file never leaves old bytes at the end.
        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write $uri")
        stream.use { it.write(text.encodeToByteArray()) }
    }

    private fun InputStream.readAtMost(limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (total < limit) {
            val read = read(buffer, 0, minOf(buffer.size.toLong(), limit - total).toInt())
            if (read < 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }
}
