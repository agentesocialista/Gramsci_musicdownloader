package com.gramsci.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * YouTube thumbnails are often WebP even when the URL ends in .jpg. MP4 cover
 * atoms must contain JPEG or PNG data, so every cover is decoded and written
 * as a real JPEG before being embedded or saved next to the audio.
 */
object CoverStore {
    fun writeJpeg(dir: File, name: String, bytes: ByteArray): String? {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return try {
            val file = File(dir, name)
            file.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
            }
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
