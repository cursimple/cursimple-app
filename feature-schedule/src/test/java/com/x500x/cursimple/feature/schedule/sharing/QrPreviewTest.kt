package com.x500x.cursimple.feature.schedule.sharing

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrPreviewTest {
    @Test fun centerCropAccountsForRotationAndLetterboxOverflow() {
        val full = QrPixelRegion(0, 0, 1280, 720)
        val cropped = QrPixelRegion(0, 72, 1280, 648)
        for (angle in listOf(90, 270)) {
            assertEquals(full, previewCrop(1280, 720, 1080, 1920, angle))
            assertEquals(cropped, previewCrop(1280, 720, 864, 1920, angle))
        }
        for (angle in listOf(0, 180)) {
            assertEquals(full, previewCrop(1280, 720, 1920, 1080, angle))
            assertEquals(cropped, previewCrop(1280, 720, 1920, 864, angle))
        }
        assertEquals(QrPixelRegion(280, 0, 1000, 720), previewCrop(1280, 720, 600, 600, 0))
    }

    @Test fun paddedPlaneDecodesOnlyTheUprightScanBox() {
        val stride = 1344
        val offset = 23
        val bytes = ByteArray(offset + 719 * stride + 1280) { -1 }
        val code = QRCodeWriter().encode("CSV1:课程", BarcodeFormat.QR_CODE, 256, 256,
            mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8"))
        for (y in 0 until 256) for (x in 0 until 256) {
            if (code[x, y]) bytes[offset + (240 + y) * stride + 190 + x] = 0
        }
        val crop = previewCrop(1280, 720, 864, 1920, 90)
        fun read(region: QrScanRegion): String? {
            val frame = requireNotNull(region.inCameraCrop(crop, 90))
            val packed = ByteArray(frame.width * frame.height)
            val buffer = ByteBuffer.wrap(bytes).apply { position(offset) }
            copyQrRows(buffer, stride, frame, packed)
            return decodeQrLuminance(packed, frame.width, frame.height)
        }
        assertEquals("CSV1:课程", read(QrScanRegion(.15f, .10f, .85f, .40f)))
        assertNull(read(QrScanRegion(.15f, .60f, .85f, .90f)))
    }
}
