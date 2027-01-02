package com.x500x.cursimple.feature.schedule.sharing

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

private val qrHints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.CHARACTER_SET to "UTF-8")

internal fun decodeQrSource(source: LuminanceSource): String? {
    val reader = QRCodeReader()
    fun read(input: LuminanceSource): String? = try {
        reader.decode(BinaryBitmap(HybridBinarizer(input)), qrHints).text
    } catch (_: ReaderException) {
        null
    } catch (_: IllegalArgumentException) {
        // Malformed bit streams can request more bits than are left in the payload.
        null
    }
    return read(source) ?: read(source.invert())
}

/** Outside pixels never enter the binarizer. */
fun decodeQrLuminance(
    bytes: ByteArray,
    width: Int,
    height: Int,
    region: QrPixelRegion = QrPixelRegion(0, 0, width, height),
): String? {
    return decodeQrSource(PlanarYUVLuminanceSource(bytes, width, height,
        region.left, region.top, region.width, region.height, false))
}
