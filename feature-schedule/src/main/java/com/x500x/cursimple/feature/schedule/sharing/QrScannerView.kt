package com.x500x.cursimple.feature.schedule.sharing

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.abs

@Composable
fun QrScannerView(
    onScanned: (String) -> Unit,
    scanRegion: QrScanRegion?,
    onCameraError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scanned by rememberUpdatedState(onScanned)
    val cameraError by rememberUpdatedState(onCameraError)
    val preview = remember(context) { TextureView(context) }
    val scanner = remember(preview) { QrCamera(preview, { scanned(it) }, { cameraError() }) }
    SideEffect { scanner.region = scanRegion }
    LifecycleResumeEffect(scanner) {
        scanner.start()
        onPauseOrDispose { scanner.stop() }
    }
    AndroidView(factory = { preview }, modifier = modifier)
}

/** The TextureView and camera callbacks run on the main looper. Only Y-plane decoding runs off it. */
private class QrCamera(
    private val view: TextureView,
    private val scanned: (String) -> Unit,
    private val failed: () -> Unit,
) : TextureView.SurfaceTextureListener, DisplayManager.DisplayListener {
    private val main = Handler(Looper.getMainLooper())
    private val displays = view.context.getSystemService(DisplayManager::class.java)
    private val cameras = view.context.getSystemService(CameraManager::class.java)
    private var active: Stream? = null
    private var finished = false
    var region: QrScanRegion? = null
        set(value) {
            if (field == value) return
            field = value
            active?.updateViewport()
        }

    fun start() {
        if (finished) return
        view.surfaceTextureListener = this
        displays?.registerDisplayListener(this, main)
        view.surfaceTexture?.let { open(it) }
    }

    fun stop() {
        displays?.unregisterDisplayListener(this)
        view.surfaceTextureListener = null
        closeStream()
    }

    private fun closeStream() {
        val previous = active
        active = null
        previous?.close()
    }

    private fun finish(text: String?) {
        finished = true
        stop()
        if (text == null) failed() else scanned(text)
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = open(texture)
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        active?.updateViewport()
    }
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        closeStream()
        return true
    }
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onDisplayAdded(displayId: Int) = Unit
    override fun onDisplayRemoved(displayId: Int) = Unit
    override fun onDisplayChanged(displayId: Int) {
        if (view.display?.displayId == displayId) active?.updateViewport()
    }

    private inline fun withCamera(action: () -> Unit) {
        try {
            action()
        } catch (_: CameraAccessException) {
            finish(null)
        } catch (_: SecurityException) {
            finish(null)
        } catch (_: IllegalStateException) {
            finish(null)
        } catch (_: IllegalArgumentException) {
            finish(null)
        }
    }

    private fun open(texture: SurfaceTexture) = withCamera {
        if (view.context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return@withCamera finish(null)
        }
        val cameras = cameras ?: return@withCamera finish(null)
        val (id, info) = cameras.cameraIdList.firstNotNullOfOrNull { id ->
            val info = cameras.getCameraCharacteristics(id)
            if (info[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK) id to info else null
        } ?: return@withCamera finish(null)
        val map = info[CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP] ?: return@withCamera finish(null)
        val previewSizes = map.getOutputSizes(SurfaceTexture::class.java).orEmpty()
        // Matching PRIV and YUV streams share a sensor crop, including on LEGACY cameras.
        val sizes = map.getOutputSizes(ImageFormat.YUV_420_888).orEmpty().filter { it in previewSizes }
        val display = view.display?.mode ?: return@withCamera finish(null)
        val maxLong = minOf(1920, maxOf(display.physicalWidth, display.physicalHeight))
        val maxShort = minOf(1080, minOf(display.physicalWidth, display.physicalHeight))
        val size = sizes.filter { maxOf(it.width, it.height) <= maxLong && minOf(it.width, it.height) <= maxShort }
            .ifEmpty { sizes }.minByOrNull {
                abs(maxOf(it.width, it.height) - 1280) + abs(minOf(it.width, it.height) - 720)
            } ?: return@withCamera finish(null)
        texture.setDefaultBufferSize(size.width, size.height)
        val stream = Stream(size, info, texture)
        active = stream
        stream.updateViewport()
        cameras.openCamera(id, stream, main)
    }

    private inner class Stream(
        val size: Size,
        val info: CameraCharacteristics,
        texture: SurfaceTexture,
    ) : CameraDevice.StateCallback() {
        private var device: CameraDevice? = null
        private val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
        private val surface = Surface(texture)
        private val decoder = Handler(HandlerThread("QrDecoder").apply { start() }.looper)
        @Volatile private var bounds: QrPixelRegion? = null
        private var luminance = ByteArray(0)

        fun updateViewport() {
            val display = view.display ?: return
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0) return
            val displayDegrees = display.rotation * 90
            val rotation = ((info[CameraCharacteristics.SENSOR_ORIENTATION] ?: 0) - displayDegrees + 360) % 360
            val swap = rotation % 180 != 0
            val orientedWidth = if (swap) size.height else size.width
            val orientedHeight = if (swap) size.width else size.height
            val scale = maxOf(w.toFloat() / orientedWidth, h.toFloat() / orientedHeight)
            // TextureView already applies sensor orientation, but stretches its buffer to the view.
            val rotated = displayDegrees % 180 != 0
            view.setTransform(Matrix().apply {
                setScale((if (rotated) orientedHeight else orientedWidth) * scale / w,
                    (if (rotated) orientedWidth else orientedHeight) * scale / h, w / 2f, h / 2f)
                postRotate(-displayDegrees.toFloat(), w / 2f, h / 2f)
            })
            bounds = region?.inCameraCrop(previewCrop(size.width, size.height, w, h, rotation), rotation)
        }

        @Suppress("DEPRECATION") // The handler-based session API also supports Android 7 and 8.
        override fun onOpened(camera: CameraDevice) {
            if (active !== this) return camera.close()
            device = camera
            withCamera {
                reader.setOnImageAvailableListener({ decodeLatest() }, decoder)
                val outputs = listOf(surface, reader.surface)
                val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    outputs.forEach(::addTarget)
                    val modes = info[CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES]
                    if (modes != null && CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE in modes) {
                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                    }
                    if (Build.VERSION.SDK_INT >= 31 && CaptureRequest.SCALER_ROTATE_AND_CROP in info.availableCaptureRequestKeys) {
                        set(CaptureRequest.SCALER_ROTATE_AND_CROP, CaptureRequest.SCALER_ROTATE_AND_CROP_NONE)
                    }
                }.build()
                camera.createCaptureSession(outputs, object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (active !== this@Stream) return session.close()
                        withCamera { session.setRepeatingRequest(request, null, main) }
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        if (active === this@Stream) finish(null)
                    }
                }, main)
            }
        }

        private fun decodeLatest() {
            val image = reader.acquireLatestImage() ?: return
            val frame = image.use {
                val frame = bounds ?: return
                val plane = image.planes[0]
                val count = frame.width * frame.height
                if (luminance.size != count) luminance = ByteArray(count)
                copyQrRows(plane.buffer, plane.rowStride, frame, luminance)
                frame
            }
            val text = decodeQrLuminance(luminance, frame.width, frame.height) ?: return
            main.post { if (active === this && bounds == frame) finish(text) }
        }

        override fun onError(camera: CameraDevice, error: Int) = onDisconnected(camera)
        override fun onDisconnected(camera: CameraDevice) {
            if (active === this) {
                device = camera
                finish(null)
            } else camera.close()
        }

        fun close() {
            bounds = null
            device?.close()
            surface.release()
            reader.setOnImageAvailableListener(null, null)
            // Wait for any in-flight image to be released before closing its native buffers.
            decoder.post { reader.close() }
            decoder.looper.quitSafely()
        }
    }
}
