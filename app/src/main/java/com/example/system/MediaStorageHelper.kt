package com.example.system

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object MediaStorageHelper {

    fun photosDir(context: Context): File {
        return File(context.filesDir, "photos").apply { if (!exists()) mkdirs() }
    }

    fun voiceDir(context: Context): File {
        return File(context.filesDir, "voice_notes").apply { if (!exists()) mkdirs() }
    }

    fun createTempCameraUri(context: Context): Pair<Uri, File> {
        val file = File(photosDir(context), "cam_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    suspend fun copyUriToInternalPhoto(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            try {
                val dest = File(photosDir(context), "img_${UUID.randomUUID()}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                dest.absolutePath
            } catch (_: Exception) {
                null
            }
        }
}
