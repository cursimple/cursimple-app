package com.x500x.cursimple.feature.schedule

import android.content.Context
import android.database.ContentObserver
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalScheduleBackgroundAnimations = staticCompositionLocalOf { true }

internal data class ScheduleBackgroundImage(
    val poster: ImageBitmap? = null,
    val animated: Boolean = false,
    val errorMessage: String? = null,
)

@Composable
internal fun rememberScheduleBackgroundImage(imageUri: String?): ScheduleBackgroundImage? {
    if (imageUri == null) return null
    val context = LocalContext.current
    val openFailed = stringResource(R.string.schedule_bg_open_failed)
    val decodeFailed = stringResource(R.string.schedule_bg_decode_failed)
    val readFailed = stringResource(R.string.schedule_bg_read_failed)
    // One poster shared across the pager, including its precomposed neighboring weeks.
    return key(imageUri) {
        val image by produceState<ScheduleBackgroundImage?>(null, context) {
            value = withContext(Dispatchers.IO) {
                val uri = Uri.parse(imageUri)
                runCatching {
                    val native = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        runCatching { decodePoster(context, uri) }.getOrNull()
                    } else null
                    native ?: decodeLegacyPoster(context, uri, openFailed, decodeFailed)
                }.getOrElse { ScheduleBackgroundImage(errorMessage = it.message ?: readFailed) }
            }
        }
        image
    }
}

@Composable
internal fun ScheduleBackgroundImageLayer(
    image: ScheduleBackgroundImage,
    imageUri: String?,
    active: Boolean,
    opacity: Float,
    modifier: Modifier = Modifier,
) {
    val animation = if (image.animated && imageUri != null && active && opacity > 0f &&
        LocalScheduleBackgroundAnimations.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    ) {
        rememberAnimatedBackground(imageUri)
    } else null
    if (animation == null) {
        image.poster?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier.alpha(opacity),
            )
        }
    } else {
        AndroidView(
            factory = { context ->
                ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            },
            modifier = modifier,
            update = { view ->
                if (view.drawable !== animation) view.setImageDrawable(animation)
                view.imageAlpha = (opacity * 255).roundToInt()
                (animation as? Animatable)?.let { if (!it.isRunning) it.start() }
            },
            onRelease = { view ->
                (view.drawable as? Animatable)?.stop()
                view.setImageDrawable(null)
            },
        )
    }
}

@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun rememberAnimatedBackground(imageUri: String): Drawable? {
    val context = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val resolver = context.contentResolver
    fun motionSettingEnabled(): Boolean =
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

    var motionEnabled by remember(resolver) { mutableStateOf(motionSettingEnabled()) }
    DisposableEffect(context, lifecycle) {
        motionEnabled = motionSettingEnabled()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                motionEnabled = motionSettingEnabled()
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    if (!motionEnabled || !lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return null
    return key(imageUri) {
        val animation by produceState<Drawable?>(null, context) {
            value = withContext(Dispatchers.IO) {
                runCatching { decodeAnimation(context, Uri.parse(imageUri)) }.getOrNull()
            }
        }
        animation
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeAnimation(context: Context, uri: Uri): Drawable? {
    val animation = ImageDecoder.decodeDrawable(backgroundSource(context, uri)) { decoder, info, _ ->
        decoder.limitEdge(info.size.width, info.size.height, ANIMATED_EDGE)
    } as? AnimatedImageDrawable ?: return null
    animation.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
    return animation
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decodePoster(context: Context, uri: Uri): ScheduleBackgroundImage {
    var animated = false
    val bitmap = ImageDecoder.decodeBitmap(backgroundSource(context, uri)) { decoder, info, _ ->
        animated = info.isAnimated
        decoder.limitEdge(info.size.width, info.size.height, if (animated) ANIMATED_EDGE else STATIC_EDGE)
    }
    return ScheduleBackgroundImage(bitmap.asImageBitmap(), animated)
}

@RequiresApi(Build.VERSION_CODES.P)
private fun backgroundSource(context: Context, uri: Uri): ImageDecoder.Source =
    if (uri.scheme == "file") ImageDecoder.createSource(File(requireNotNull(uri.path)))
    else ImageDecoder.createSource(context.contentResolver, uri)

@RequiresApi(Build.VERSION_CODES.P)
private fun ImageDecoder.limitEdge(width: Int, height: Int, limit: Int) {
    val longest = maxOf(width, height)
    if (longest <= limit) return
    val ratio = limit.toFloat() / longest
    setTargetSize((width * ratio).roundToInt().coerceAtLeast(1), (height * ratio).roundToInt().coerceAtLeast(1))
}

private fun decodeLegacyPoster(
    context: Context,
    uri: Uri,
    openFailed: String,
    decodeFailed: String,
): ScheduleBackgroundImage {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    requireNotNull(context.contentResolver.openInputStream(uri)) { openFailed }.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    require(longest > 0) { decodeFailed }
    var sample = 1
    while (longest / sample > STATIC_EDGE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = requireNotNull(context.contentResolver.openInputStream(uri)) { openFailed }.use {
        requireNotNull(BitmapFactory.decodeStream(it, null, options)) { decodeFailed }
    }
    return ScheduleBackgroundImage(bitmap.asImageBitmap())
}

private const val ANIMATED_EDGE = 960
private const val STATIC_EDGE = 2048
