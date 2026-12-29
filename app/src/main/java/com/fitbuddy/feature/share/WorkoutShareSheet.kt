package com.fitbuddy.feature.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.fitbuddy.data.backup.SharedFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hands a shared-workout file to the Android Sharesheet through a FileProvider URI. */
object WorkoutShareSheet {
    const val MIME_TYPE = "application/json"
    private const val DIRECTORY = "shared"

    /** Writes the file to the app's cache, replacing earlier shares, and returns its content URI. */
    suspend fun prepare(context: Context, file: SharedFile): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, DIRECTORY).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, file.fileName)
        target.writeText(file.json)
        FileProvider.getUriForFile(context, "${context.packageName}.files", target)
    }

    fun open(context: Context, uri: Uri, planName: String, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(MIME_TYPE)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, planName)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // ClipData lets the Sharesheet show a preview and carries the read grant.
        send.clipData = ClipData.newRawUri(planName, uri)
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }

    /** The document in a VIEW or SEND intent from another app, if it carries one. */
    fun incomingUri(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> intent.streamUri()
        else -> null
    }

    @Suppress("DEPRECATION") // The typed overload needs API 33.
    private fun Intent.streamUri(): Uri? = getParcelableExtra(Intent.EXTRA_STREAM)
}
