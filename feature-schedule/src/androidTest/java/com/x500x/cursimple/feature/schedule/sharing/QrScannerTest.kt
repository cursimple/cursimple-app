package com.x500x.cursimple.feature.schedule.sharing

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.view.TextureView
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.descendants
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class QrScannerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun galleryReadsUnicodeAndInvertedCodesAndRejectsBlankImages() {
        val text = "CSV1:大学物理／Lab 3"
        val image = QrCodeCodec.encodeToBitmap(text, 384)
        assertEquals(text, QrCodeCodec.decodeBitmap(image))
        val inverted = requireNotNull(image.copy(Bitmap.Config.ARGB_8888, true))
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        for (i in pixels.indices) pixels[i] = pixels[i] xor 0x00ffffff
        inverted.setPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        assertEquals(text, QrCodeCodec.decodeBitmap(inverted))
        inverted.eraseColor(Color.WHITE)
        assertNull(QrCodeCodec.decodeBitmap(inverted))
        image.recycle()
        inverted.recycle()
    }

    @Test fun cameraPermissionAndResume() {
        val mode = InstrumentationRegistry.getArguments().getString("cameraQa")
        assumeTrue(mode == "denied" || mode == "preview")
        val granted = compose.activity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        assertEquals(mode == "preview", granted)
        val failed = AtomicBoolean()
        compose.setContent {
            QrScannerView({}, QrScanRegion(.1f, .2f, .9f, .8f), { failed.set(true) }, Modifier.fillMaxSize())
        }
        if (!granted) {
            compose.waitUntil(5000) { failed.get() }
            return
        }
        fun awaitFrames(after: Long): Long {
            var timestamp = after
            compose.waitUntil(10000) {
                compose.runOnUiThread {
                    val root = compose.activity.window.decorView as ViewGroup
                    val preview = root.descendants.filterIsInstance<TextureView>().firstOrNull()
                    timestamp = preview?.surfaceTexture?.timestamp ?: 0L
                }
                failed.get() || timestamp > after
            }
            assertFalse("Unable to start preview", failed.get())
            return timestamp
        }
        val first = awaitFrames(0)
        val running = awaitFrames(first)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        awaitFrames(running)
    }
}
