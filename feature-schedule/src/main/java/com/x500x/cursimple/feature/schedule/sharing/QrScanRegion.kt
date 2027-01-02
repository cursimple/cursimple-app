package com.x500x.cursimple.feature.schedule.sharing

import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.floor

/** Fractional bounds in the displayed, upright camera viewport. */
data class QrScanRegion(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class QrPixelRegion(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Native sensor bounds visible after rotating and center-cropping the preview to fill the view. */
internal fun previewCrop(width: Int, height: Int, viewWidth: Int, viewHeight: Int, rotation: Int): QrPixelRegion {
    val swap = rotation % 180 != 0
    val w = if (swap) viewHeight else viewWidth
    val h = if (swap) viewWidth else viewHeight
    val insetX = (width - minOf(width, height * w / h) + 1) / 2
    val insetY = (height - minOf(height, width * h / w) + 1) / 2
    return QrPixelRegion(insetX, insetY, width - insetX, height - insetY)
}

/** YUV_420_888 stores one byte per Y sample, with possible padding between rows. */
internal fun copyQrRows(buffer: ByteBuffer, rowStride: Int, frame: QrPixelRegion, output: ByteArray) {
    val start = buffer.position() + frame.top * rowStride + frame.left
    for (row in 0 until frame.height) {
        buffer.position(start + row * rowStride)
        buffer.get(output, row * frame.width, frame.width)
    }
}

/** Undo clockwise display rotation before cropping the packed Y plane. */
fun QrScanRegion.inCameraCrop(crop: QrPixelRegion, rotationDegrees: Int): QrPixelRegion? {
    if (crop.width <= 0 || crop.height <= 0 ||
        listOf(left, top, right, bottom).any { !it.isFinite() } || left >= right || top >= bottom
    ) return null
    val l = left.coerceIn(0f, 1f)
    val t = top.coerceIn(0f, 1f)
    val r = right.coerceIn(0f, 1f)
    val b = bottom.coerceIn(0f, 1f)
    val native = when (((rotationDegrees % 360) + 360) % 360) {
        0 -> QrScanRegion(l, t, r, b)
        90 -> QrScanRegion(t, 1f - r, b, 1f - l)
        180 -> QrScanRegion(1f - r, 1f - b, 1f - l, 1f - t)
        270 -> QrScanRegion(1f - b, l, 1f - t, r)
        else -> return null
    }
    // Round inward: no camera pixels outside the visible frame participate in decoding.
    return QrPixelRegion(
        crop.left + ceil(native.left * crop.width).toInt(),
        crop.top + ceil(native.top * crop.height).toInt(),
        crop.left + floor(native.right * crop.width).toInt(),
        crop.top + floor(native.bottom * crop.height).toInt(),
    ).takeIf { it.width > 0 && it.height > 0 }
}
