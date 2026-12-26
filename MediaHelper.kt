package com.example.novaaiagent.platform.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

data class EncodedImagePayload(
    val base64: String,
    val mimeType: String,
    val byteSize: Int
)

object MediaHelper {
    const val MAX_DIMENSION_PX = 1024
    const val MAX_IMAGE_BYTES = 1_500_000

    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "nova_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun encodeImageForGemini(context: Context, uri: Uri): EncodedImagePayload? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_DIMENSION_PX ||
                bounds.outHeight / sampleSize > MAX_DIMENSION_PX
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val out = ByteArrayOutputStream()
            var quality = 82
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            while (out.size() > MAX_IMAGE_BYTES && quality > 40) {
                out.reset()
                quality -= 12
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            bitmap.recycle()

            val bytes = out.toByteArray()
            if (bytes.size > MAX_IMAGE_BYTES) return null

            EncodedImagePayload(
                base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                mimeType = "image/jpeg",
                byteSize = bytes.size
            )
        }.getOrNull()
    }
}
