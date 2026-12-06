package com.x500x.cursimple.app.util

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Mux individually compressed WebP images as full replacement frames. */
internal class AnimatedWebpWriter(
    target: File,
    width: Int,
    height: Int,
    private val maxBytes: Int,
) : Closeable {
    private val file = RandomAccessFile(target, "rw")
    private var hasAlpha = false
    private val frameOutput = ByteArrayOutputStream()

    init {
        try {
            file.setLength(0)
            file.writeBytes("RIFF")
            file.writeLittleEndian(0, 4)
            file.writeBytes("WEBPVP8X")
            file.writeLittleEndian(10, 4)
            file.writeLittleEndian(ANIMATION_FLAG, 4)
            file.writeLittleEndian(width - 1, 3)
            file.writeLittleEndian(height - 1, 3)
            file.writeBytes("ANIM")
            file.writeLittleEndian(6, 4)
            file.writeLittleEndian(0, 4) // Transparent background
            file.writeLittleEndian(0, 2) // Infinite loop
        } catch (error: Exception) {
            file.close()
            throw error
        }
    }

    fun append(bitmap: Bitmap, durationMs: Int) {
        frameOutput.reset()
        check(bitmap.compress(webpCompressionFormat(), WEBP_QUALITY, frameOutput))
        val bytes = frameOutput.toByteArray()
        val frameStart = file.filePointer
        check(frameStart + bytes.size + 24 <= maxBytes)
        file.writeBytes("ANMF")
        file.writeLittleEndian(0, 4)
        file.writeLittleEndian(0, 3) // X
        file.writeLittleEndian(0, 3) // Y
        file.writeLittleEndian(bitmap.width - 1, 3)
        file.writeLittleEndian(bitmap.height - 1, 3)
        file.writeLittleEndian(durationMs, 3)
        file.write(2) // Disable blending so transparent pixels replace the previous frame.

        val chunks = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        chunks.position(12)
        var hasImage = false
        while (chunks.remaining() >= 8) {
            val start = chunks.position()
            val id = String(bytes, start, 4, Charsets.US_ASCII)
            chunks.position(start + 4)
            val size = chunks.int
            val padding = size and 1
            require(size >= 0 && size <= chunks.remaining() - padding)
            if (id == "VP8 " || id == "VP8L" || id == "ALPH") {
                file.write(bytes, start, 8 + size + padding)
                if (id == "VP8 " || id == "VP8L") hasImage = true
                if (id == "ALPH" || (id == "VP8L" && size >= 5 && (bytes[start + 12].toInt() and 0x10) != 0)) {
                    hasAlpha = true
                }
            }
            chunks.position(start + 8 + size + padding)
        }
        check(hasImage)
        val end = file.filePointer
        file.seek(frameStart + 4)
        file.writeLittleEndian((end - frameStart - 8).toInt(), 4)
        file.seek(end)
    }

    fun finish() {
        val length = file.length()
        file.seek(4)
        file.writeLittleEndian((length - 8).toInt(), 4)
        if (hasAlpha) {
            file.seek(20)
            file.write(ANIMATION_FLAG or ALPHA_FLAG)
        }
    }

    override fun close() = file.close()

    private fun RandomAccessFile.writeLittleEndian(value: Int, bytes: Int) {
        repeat(bytes) { write(value ushr (it * 8) and 0xff) }
    }
}

@Suppress("DEPRECATION")
internal fun webpCompressionFormat(): Bitmap.CompressFormat =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
    else Bitmap.CompressFormat.WEBP

private const val ANIMATION_FLAG = 0x02
private const val ALPHA_FLAG = 0x10
