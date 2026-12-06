package com.x500x.cursimple.app

import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.x500x.cursimple.R
import com.x500x.cursimple.app.util.AnimatedBackgroundFormat
import com.x500x.cursimple.app.util.CropPanBounds
import com.x500x.cursimple.app.util.PREVIEW_MAX_EDGE_PX
import com.x500x.cursimple.app.util.CropSourceRect
import com.x500x.cursimple.app.util.ScheduleBackgroundImageStore
import com.x500x.cursimple.app.util.animatedBackgroundFormat
import com.x500x.cursimple.app.util.cropOffsetFraction
import com.x500x.cursimple.app.util.cropPanBounds
import com.x500x.cursimple.app.util.cropSourceRect
import com.x500x.cursimple.app.util.decodeSampledImage
import com.x500x.cursimple.app.util.saveAnimatedScheduleBackground
import com.x500x.cursimple.core.data.BackgroundImageOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon

@Composable
internal fun rememberBackgroundImagePicker(
    owner: BackgroundImageOwner,
    frameAspect: Float,
    onSaved: (String) -> Unit,
): () -> Unit {
    var source by remember { mutableStateOf<Uri?>(null) }
    source?.let { selected ->
        key(selected) {
            BackgroundCropDialog(
                source = selected,
                owner = owner,
                frameAspect = frameAspect,
                onDismiss = { source = null },
                onSaved = {
                    source = null
                    onSaved(it.toString())
                },
            )
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        source = it
    }
    return { launcher.launch(arrayOf("image/*")) }
}

private data class BackgroundCropPreview(
    val bitmap: ImageBitmap,
    val sourceSize: Pair<Int, Int>,
    val animationFormat: AnimatedBackgroundFormat?,
)

@Composable
private fun BackgroundCropDialog(
    source: Uri,
    owner: BackgroundImageOwner,
    frameAspect: Float,
    onDismiss: () -> Unit,
    onSaved: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var frameSize by remember { mutableStateOf(IntSize.Zero) }
    var working by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }

    val result by produceState<Result<BackgroundCropPreview>?>(initialValue = null, source) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BackgroundCropPreview(
                    bitmap = requireNotNull(decodeSampledImage(context, source, PREVIEW_MAX_EDGE_PX)),
                    sourceSize = requireNotNull(ScheduleBackgroundImageStore.readSize(context, source)),
                    animationFormat = if (owner == BackgroundImageOwner.Schedule) {
                        animatedBackgroundFormat(context, source)
                    } else null,
                )
            }
        }
    }
    val preview = result?.getOrNull()
    val animated = preview?.animationFormat != null

    val panBounds = preview?.bitmap?.let { bitmap ->
        cropPanBounds(
            frameWidth = frameSize.width.toFloat(),
            frameHeight = frameSize.height.toFloat(),
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            zoom = zoom,
        )
    } ?: CropPanBounds(0f, 0f)
    // Read current pan limits inside the gesture closure; initial limits become stale after zooming.
    val currentPanBounds = rememberUpdatedState(panBounds)

    AppAlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        icon = { Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.settings_background_crop_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        when {
                            !animated -> R.string.settings_background_crop_hint
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> R.string.settings_background_animated_crop_hint
                            else -> R.string.settings_background_animated_legacy_hint
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (result?.isFailure == true || saveFailed) {
                    Text(
                        text = stringResource(R.string.settings_background_import_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(frameAspect.coerceIn(0.2f, 3f))
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .onSizeChanged { frameSize = it }
                        .then(
                            if (preview != null && !animated && !working) {
                                Modifier.pointerInput(source) {
                                    detectTransformGestures { _, pan, gestureZoom, _ ->
                                        zoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                                        val bounds = currentPanBounds.value
                                        offsetX = (offsetX + cropOffsetFraction(pan.x, bounds.maxX)).coerceIn(-1f, 1f)
                                        offsetY = (offsetY + cropOffsetFraction(pan.y, bounds.maxY)).coerceIn(-1f, 1f)
                                    }
                                }
                            } else Modifier,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    preview?.bitmap?.let { bitmap ->
                        CropPreviewImage(
                            bitmap = bitmap,
                            frameAspect = frameAspect,
                            zoom = zoom,
                            offsetX = offsetX,
                            offsetY = offsetY,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (preview != null && !animated) CropFrameOverlay(modifier = Modifier.fillMaxSize())
                    if (result == null) CircularProgressIndicator(Modifier.size(24.dp))
                }
                if (preview != null && !animated) Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_background_crop_zoom, zoom),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    AppOutlinedButton(
                        enabled = !working && (zoom != 1f || offsetX != 0f || offsetY != 0f),
                        onClick = {
                            zoom = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                    ) { Text(stringResource(R.string.settings_background_crop_reset)) }
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(
                enabled = preview != null && !working,
                onClick = {
                    val image = preview ?: return@AppDialogPrimaryButton
                    working = true
                    saveFailed = false
                    scope.launch {
                        try {
                            val saved = withContext(Dispatchers.IO) {
                                val animation = image.animationFormat
                                if (animation != null) {
                                    saveAnimatedScheduleBackground(context, source, animation)
                                } else {
                                    val (width, height) = image.sourceSize
                                    val rect: CropSourceRect = requireNotNull(
                                        cropSourceRect(width, height, frameAspect, zoom, offsetX, offsetY),
                                    )
                                    ScheduleBackgroundImageStore.saveCropped(context, owner, source, image.sourceSize, rect)
                                }
                            }
                            onSaved(saved)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            saveFailed = true
                        } finally {
                            working = false
                        }
                    }
                },
            ) {
                Text(stringResource(if (working) R.string.settings_background_import_working else R.string.settings_confirm))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(enabled = !working, onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

/** Use [cropSourceRect] for both preview and saved crop. */
@Composable
private fun CropPreviewImage(
    bitmap: ImageBitmap,
    frameAspect: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val rect = cropSourceRect(
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            frameAspect = frameAspect,
            zoom = zoom,
            offsetXFraction = offsetX,
            offsetYFraction = offsetY,
        ) ?: return@Canvas
        drawImage(
            image = bitmap,
            srcOffset = IntOffset(rect.left, rect.top),
            srcSize = IntSize(rect.width, rect.height),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        )
    }
}

@Composable
private fun CropFrameOverlay(modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val borderColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val stroke = 1.dp.toPx()
        for (index in 1..2) {
            val x = size.width * index / 3f
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), stroke)
            val y = size.height * index / 3f
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), stroke)
        }
        drawRect(
            color = borderColor,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

