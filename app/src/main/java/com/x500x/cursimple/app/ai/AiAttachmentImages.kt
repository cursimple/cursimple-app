package com.x500x.cursimple.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Base64OutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.io.ByteArrayOutputStream
import java.util.UUID

@Serializable
internal data class PreparedAiScheduleImage(
    val dataUrl: String,
    @Transient val preview: Bitmap? = null,
    @Transient val previousDataUrl: String? = null,
    val documentName: String? = null,
    val documentFormat: String? = null,
    val documentText: String? = null,
    val extraImageUrls: List<String> = emptyList(),
    val key: String = UUID.randomUUID().toString(),
) {
    val documentLabel: String? get() = documentName?.let { name ->
        documentFormat?.let { "$it  $name" } ?: name
    }

    fun withPreview(): PreparedAiScheduleImage {
        if (dataUrl.isBlank() || preview != null) return this
        val bytes = Base64.decode(dataUrl.substringAfter(','), Base64.DEFAULT)
        val limit = if (documentName != null) 720 else 1600
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > limit * 2) options.inSampleSize *= 2
        val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
        return copy(preview = bitmap.scaleDown(limit))
    }
}

internal fun Bitmap.aiJpegUrl(quality: Int, error: Int): String {
    val output = ByteArrayOutputStream()
    output.write("data:image/jpeg;base64,".toByteArray())
    Base64OutputStream(output, Base64.NO_WRAP).use { encoded ->
        aiImportRequire(compress(Bitmap.CompressFormat.JPEG, quality, encoded), error)
    }
    return output.toString("US-ASCII")
}

internal fun Bitmap.scaleDown(maxSide: Int): Bitmap {
    val side = maxOf(width, height)
    if (side <= maxSide) return this
    val ratio = maxSide.toFloat() / side
    return Bitmap.createScaledBitmap(this, (width * ratio).toInt().coerceAtLeast(1), (height * ratio).toInt().coerceAtLeast(1), true)
}
