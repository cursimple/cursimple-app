package com.x500x.cursimple.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import com.bumptech.glide.gifdecoder.GifDecoder
import com.bumptech.glide.gifdecoder.GifHeaderParser
import com.bumptech.glide.gifdecoder.StandardGifDecoder
import com.x500x.cursimple.core.data.BackgroundImageOwner
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class AnimatedBackgroundFormat { Gif, Webp }

internal fun animatedBackgroundFormat(context: Context, source: Uri): AnimatedBackgroundFormat? {
    val header = ByteArray(21)
    val input = requireNotNull(context.contentResolver.openInputStream(source))
    input.use { stream ->
        var read = 0
        while (read < header.size) {
            val count = stream.read(header, read, header.size - read)
            if (count < 0) break
            read += count
        }
    }
    return when {
        String(header, 0, 6, Charsets.US_ASCII) in setOf("GIF89a", "GIF87a") ->
            AnimatedBackgroundFormat.Gif
        String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(header, 8, 8, Charsets.US_ASCII) == "WEBPVP8X" &&
            header[20].toInt() and 0x02 != 0 -> AnimatedBackgroundFormat.Webp
        else -> null
    }
}

internal suspend fun saveAnimatedScheduleBackground(
    context: Context,
    source: Uri,
    format: AnimatedBackgroundFormat,
): Uri {
    val playAnimations = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    if (!playAnimations && format == AnimatedBackgroundFormat.Webp) {
        val first = requireNotNull(decodeSampledBitmap(context, source, ANIMATED_MAX_EDGE))
        try {
            return ScheduleBackgroundImageStore.save(context, BackgroundImageOwner.Schedule, ".png") {
                it.outputStream().use { output -> check(first.compress(Bitmap.CompressFormat.PNG, 100, output)) }
            }
        } finally {
            first.recycle()
        }
    }

    val jobContext = coroutineContext
    return ScheduleBackgroundImageStore.save(context, BackgroundImageOwner.Schedule, ".webp") { target ->
        val input = requireNotNull(context.contentResolver.openInputStream(source))
        input.use { stream ->
            when (format) {
                AnimatedBackgroundFormat.Gif -> {
                    val staged = File.createTempFile("background-import-", ".gif", context.cacheDir)
                    try {
                        staged.outputStream().use { output ->
                            stream.copyBounded(MAX_GIF_BYTES, jobContext, output::write)
                        }
                        staged.inputStream().use { stored ->
                            val data = stored.channel.map(FileChannel.MapMode.READ_ONLY, 0, staged.length())
                            val delays = readGifFrameDelays(data)
                            val decoder = loadGif(data, delays.size)
                            try {
                                writeGifAsWebp(target, decoder, delays, playAnimations, jobContext)
                            } finally {
                                decoder.clear()
                            }
                        }
                    } finally {
                        staged.delete()
                    }
                }
                AnimatedBackgroundFormat.Webp -> target.outputStream().use { output ->
                    stream.copyBounded(MAX_WEBP_BYTES, jobContext, output::write)
                }
            }
        }
        jobContext.ensureActive()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) validateWebp(target, format)
    }
}

private fun loadGif(data: ByteBuffer, frameCount: Int): StandardGifDecoder {
    val header = GifHeaderParser().setData(data).parseHeader()
    require(header.status == GifDecoder.STATUS_OK && header.numFrames == frameCount)
    var sample = 1
    val longest = maxOf(header.width, header.height)
    while (longest / sample >= ANIMATED_MAX_EDGE * 2) sample *= 2
    return StandardGifDecoder(GifBitmapProvider, header, data, sample)
}

private fun writeGifAsWebp(
    target: File,
    decoder: StandardGifDecoder,
    delays: List<Int>,
    animate: Boolean,
    jobContext: CoroutineContext,
) {
    val longest = maxOf(decoder.width, decoder.height)
    val width = minOf(decoder.width, (decoder.width.toLong() * ANIMATED_MAX_EDGE / longest).toInt())
        .coerceAtLeast(1)
    val height = minOf(decoder.height, (decoder.height.toLong() * ANIMATED_MAX_EDGE / longest).toInt())
        .coerceAtLeast(1)
    val frameCount = if (animate) decoder.frameCount else 1
    val writer = if (frameCount > 1) AnimatedWebpWriter(target, width, height, MAX_WEBP_BYTES) else null
    writer.use {
        var index = 0
        while (index < frameCount) {
            jobContext.ensureActive()
            var duration = delays[index]
            var next = index + 1
            // Merge very short frames to limit playback work while preserving total duration.
            while (next < frameCount && duration < MIN_PLAYBACK_FRAME_MS) {
                if (index == 0 && next == frameCount - 1) break
                duration += delays[next++]
            }
            if (duration < MIN_PLAYBACK_FRAME_MS) duration = MIN_PLAYBACK_FRAME_MS
            decoder.advance()
            val frame = requireNotNull(decoder.nextFrame)
            try {
                check(decoder.status == GifDecoder.STATUS_OK)
                val resized = Bitmap.createScaledBitmap(frame, width, height, true)
                try {
                    if (writer == null) {
                        target.outputStream().use { output ->
                            check(resized.compress(webpCompressionFormat(), WEBP_QUALITY, output))
                        }
                    } else {
                        writer.append(resized, duration)
                    }
                } finally {
                    if (resized !== frame) resized.recycle()
                }
            } finally {
                frame.recycle()
            }
            // Decode intervening frames so their disposal and transparency still affect later frames.
            repeat(next - index - 1) {
                decoder.advance()
                requireNotNull(decoder.nextFrame).recycle()
                check(decoder.status == GifDecoder.STATUS_OK)
            }
            index = next
        }
        writer?.finish()
    }
}

/** Validate frame bounds before allocation and read delays before decoder normalization. */
private fun readGifFrameDelays(source: ByteBuffer): List<Int> {
    val data = source.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    fun unsignedByte() = data.get().toInt() and 0xff
    fun unsignedShort() = data.short.toInt() and 0xffff
    fun skip(length: Int) { data.position(data.position() + length) }
    fun skipColorTable(flags: Int) {
        if (flags and 0x80 != 0) skip(3 * (2 shl (flags and 7)))
    }
    fun skipSubBlocks() {
        var length = unsignedByte()
        while (length != 0) {
            skip(length)
            length = unsignedByte()
        }
    }

    skip(6)
    val width = unsignedShort()
    val height = unsignedShort()
    require(validAnimationSize(width, height))
    val tableFlags = unsignedByte()
    skip(2)
    skipColorTable(tableFlags)
    val delays = ArrayList<Int>()
    var delay = DEFAULT_GIF_FRAME_MS
    while (true) {
        when (unsignedByte()) {
            0x3b -> return delays.also { require(it.isNotEmpty()) }
            0x21 -> {
                val extension = unsignedByte()
                if (extension == 0xf9) {
                    require(unsignedByte() == 4)
                    skip(1)
                    val centiseconds = unsignedShort()
                    delay = if (centiseconds == 0) DEFAULT_GIF_FRAME_MS else centiseconds * 10
                    skip(1)
                    require(unsignedByte() == 0)
                } else {
                    skipSubBlocks()
                    if (extension == 0x01) delay = DEFAULT_GIF_FRAME_MS
                }
            }
            0x2c -> {
                val left = unsignedShort()
                val top = unsignedShort()
                val frameWidth = unsignedShort()
                val frameHeight = unsignedShort()
                require(frameWidth > 0 && frameHeight > 0 && left + frameWidth <= width && top + frameHeight <= height)
                skipColorTable(unsignedByte())
                require(unsignedByte() in 2..8)
                skipSubBlocks()
                delays.add(delay)
                val count = delays.size
                require(count <= MAX_GIF_FRAMES && width.toLong() * height * count <= MAX_GIF_FRAME_PIXELS)
                delay = DEFAULT_GIF_FRAME_MS
            }
            else -> error("Invalid GIF block")
        }
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
private fun validateWebp(target: File, format: AnimatedBackgroundFormat) {
    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(target)) { decoder, info, _ ->
        require(validAnimationSize(info.size.width, info.size.height))
        if (format == AnimatedBackgroundFormat.Webp) require(info.isAnimated)
        decoder.setTargetSampleSize(sampleSizeForMaxEdge(info.size.width, info.size.height, ANIMATED_MAX_EDGE))
    }
    (drawable as? AnimatedImageDrawable)?.stop()
}

private fun validAnimationSize(width: Int, height: Int): Boolean =
    width in 1..4096 && height in 1..4096 && width.toLong() * height <= 8_400_000

private inline fun InputStream.copyBounded(
    limit: Int,
    jobContext: CoroutineContext,
    write: (ByteArray, Int, Int) -> Unit,
) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var size = 0
    while (true) {
        jobContext.ensureActive()
        val read = read(buffer)
        if (read < 0) return
        size += read
        require(size <= limit)
        write(buffer, 0, read)
    }
}

private object GifBitmapProvider : GifDecoder.BitmapProvider {
    override fun obtain(width: Int, height: Int, config: Bitmap.Config): Bitmap =
        Bitmap.createBitmap(width, height, config)

    override fun obtainByteArray(size: Int): ByteArray = ByteArray(size)
    override fun obtainIntArray(size: Int): IntArray = IntArray(size)
    override fun release(bitmap: Bitmap) = bitmap.recycle()
    override fun release(bytes: ByteArray) = Unit
    override fun release(array: IntArray) = Unit
}

internal const val ANIMATED_MAX_EDGE = 960
internal const val WEBP_QUALITY = 77
private const val MIN_PLAYBACK_FRAME_MS = 32
private const val DEFAULT_GIF_FRAME_MS = 100
private const val MAX_GIF_BYTES = 24 * 1024 * 1024
private const val MAX_WEBP_BYTES = 12 * 1024 * 1024
private const val MAX_GIF_FRAMES = 360
private const val MAX_GIF_FRAME_PIXELS = 420_000_000L
