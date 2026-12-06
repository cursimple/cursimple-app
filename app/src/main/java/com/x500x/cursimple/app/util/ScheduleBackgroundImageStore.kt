package com.x500x.cursimple.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.x500x.cursimple.core.data.BackgroundImageOwner
import java.io.File
import kotlin.math.roundToInt

internal object ScheduleBackgroundImageStore {

    fun readSize(context: Context, uri: Uri): Pair<Int, Int>? = runCatching {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { input ->
            BitmapFactory.decodeStream(requireNotNull(input), null, options)
        }
        options.outWidth.takeIf { it > 0 }?.let { it to options.outHeight }
    }.getOrNull()

    fun saveCropped(
        context: Context,
        owner: BackgroundImageOwner,
        source: Uri,
        sourceSize: Pair<Int, Int>,
        rect: CropSourceRect,
    ): Uri {
        val (srcWidth, srcHeight) = sourceSize
        val maxEdge = if (owner == BackgroundImageOwner.Widget) 768 else 2048
        // Map original crop coordinates to decoded dimensions after downsampling.
        val full = requireNotNull(decodeSampledBitmap(context, source, maxEdge * 2))
        val scaleX = full.width.toFloat() / srcWidth
        val scaleY = full.height.toFloat() / srcHeight
        val left = (rect.left * scaleX).toInt().coerceIn(0, full.width - 1)
        val top = (rect.top * scaleY).toInt().coerceIn(0, full.height - 1)
        val width = (rect.width * scaleX).toInt().coerceAtLeast(1).coerceAtMost(full.width - left)
        val height = (rect.height * scaleY).toInt().coerceAtLeast(1).coerceAtMost(full.height - top)
        try {
            val cropped = Bitmap.createBitmap(full, left, top, width, height)
            try {
                val scaled = cropped.downscaledToMaxEdge(maxEdge)
                try {
                    return save(context, owner, ".png") { target ->
                        target.outputStream().use { output ->
                            check(scaled.compress(Bitmap.CompressFormat.PNG, 100, output))
                        }
                    }
                } finally {
                    if (scaled !== cropped) scaled.recycle()
                }
            } finally {
                if (cropped !== full) cropped.recycle()
            }
        } finally {
            full.recycle()
        }
    }

    fun save(context: Context, owner: BackgroundImageOwner, suffix: String, write: (File) -> Unit): Uri {
        val directory = owner.directory(context)
        check(directory.isDirectory || directory.mkdirs())
        // Publish the unique URI only after the entire image has been written.
        val target = File.createTempFile("background-", suffix, directory)
        var complete = false
        try {
            write(target)
            complete = true
            return Uri.fromFile(target)
        } finally {
            if (!complete) target.delete()
        }
    }

    private fun Bitmap.downscaledToMaxEdge(maxEdge: Int): Bitmap {
        val longest = maxOf(width, height)
        if (longest <= maxEdge) return this
        val ratio = maxEdge.toFloat() / longest
        return Bitmap.createScaledBitmap(
            this,
            (width * ratio).roundToInt().coerceAtLeast(1),
            (height * ratio).roundToInt().coerceAtLeast(1),
            true,
        )
    }
}
