package com.x500x.cursimple.app

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.util.AnimatedBackgroundFormat
import com.x500x.cursimple.app.util.CropSourceRect
import com.x500x.cursimple.app.util.ScheduleBackgroundImageStore
import com.x500x.cursimple.app.util.saveAnimatedScheduleBackground
import com.x500x.cursimple.core.data.BackgroundImageOwner
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackgroundImageImportTest {
    private val appContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val testFiles = File(appContext.cacheDir, "background-test-${UUID.randomUUID()}").apply {
        check(mkdir())
    }
    private val context = object : ContextWrapper(appContext) {
        override fun getFilesDir(): File = testFiles
    }

    @After
    fun cleanUp() {
        testFiles.deleteRecursively()
    }

    @Test
    fun savingWidgetCropDoesNotReplaceScheduleOrLegacyImage() {
        val legacy = File(testFiles, "schedule-background.png")
        writeColor(legacy, Color.YELLOW)
        val legacyBytes = legacy.readBytes()
        val red = File(testFiles, "red.png").also { writeColor(it, Color.RED) }
        val blue = File(testFiles, "blue.png").also { writeColor(it, Color.BLUE) }
        val rect = CropSourceRect(0, 0, 8, 8)
        val schedule = ScheduleBackgroundImageStore.saveCropped(
            context, BackgroundImageOwner.Schedule, Uri.fromFile(red), 8 to 8, rect,
        )
        val widget = ScheduleBackgroundImageStore.saveCropped(
            context, BackgroundImageOwner.Widget, Uri.fromFile(blue), 8 to 8, rect,
        )

        assertNotEquals(schedule, widget)
        assertEquals(Color.RED, readColor(schedule))
        assertEquals(Color.BLUE, readColor(widget))
        assertArrayEquals(legacyBytes, legacy.readBytes())
    }

    @SdkSuppress(minSdkVersion = 28)
    @Test
    fun gifImportKeepsAnimationAndFailedImportLeavesTheSavedFile() = runBlocking(Dispatchers.IO) {
        val source = File(testFiles, "motion.gif")
        source.writeBytes(Base64.decode(TWO_FRAME_GIF, Base64.DEFAULT))
        val saved = saveAnimatedScheduleBackground(context, Uri.fromFile(source), AnimatedBackgroundFormat.Gif)
        val output = File(requireNotNull(saved.path))
        val bytes = output.readBytes()
        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(output))
        assertTrue(drawable is AnimatedImageDrawable)
        assertEquals(8, drawable.intrinsicWidth)
        assertEquals(8, drawable.intrinsicHeight)

        source.writeBytes(source.readBytes().copyOf(35))
        val failed = runCatching {
            saveAnimatedScheduleBackground(context, Uri.fromFile(source), AnimatedBackgroundFormat.Gif)
        }
        assertTrue(failed.isFailure)
        assertArrayEquals(bytes, output.readBytes())
        assertEquals(listOf(output.name), output.parentFile?.list()?.toList())
    }

    private fun writeColor(file: File, color: Int) {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun readColor(uri: Uri): Int {
        val bitmap = requireNotNull(BitmapFactory.decodeFile(uri.path))
        return bitmap.getPixel(4, 4).also { bitmap.recycle() }
    }
}

private const val TWO_FRAME_GIF =
    "R0lGODlhCAAIAPAAAP8AAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACAAAACwAAAAACAAIAAACB4SPqcvtXQAA" +
        "IfkEAAwAAAAsAAAAAAgACACAAAD/AAAAAgeEj6nL7V0AADs="
