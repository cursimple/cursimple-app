package com.x500x.cursimple.feature.schedule

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Composable
internal fun MemoMediaPreview(
    file: File,
    name: String,
    video: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Boolean,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var retry by remember { mutableIntStateOf(0) }
    val playback = remember(file, retry) { MemoPlayback(context) }
    DisposableEffect(playback, lifecycle) {
        playback.prepare(file)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) playback.pause()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            playback.close()
        }
    }
    LaunchedEffect(playback, playback.playing) {
        while (playback.playing) {
            playback.updatePosition()
            delay(250)
        }
    }
    MemoAttachmentPreview(name, onDismiss) {
        if (playback.failed) {
            MemoAttachmentPreviewError(R.string.memo_attachment_play_error, { retry++ }, onOpenExternal)
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (video) {
                        key(playback) { MemoVideoSurface(playback) }
                    } else {
                        Icon(Icons.Rounded.MusicNote, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    if (!playback.prepared) CircularProgressIndicator()
                }
                if (playback.prepared) {
                    MemoPlaybackControls(playback)
                }
            }
        }
    }
}

@Composable
private fun MemoVideoSurface(playback: MemoPlayback) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val aspect = playback.videoAspect.takeIf { it > 0f } ?: (16f / 9f)
        val width = minOf(maxWidth, maxHeight * aspect)
        AndroidView(
            modifier = Modifier.size(width, width / aspect).testTag("memo-video-surface"),
            factory = { context ->
                SurfaceView(context).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) = playback.attach(holder)
                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                        override fun surfaceDestroyed(holder: SurfaceHolder) = playback.detach()
                    })
                }
            },
        )
    }
}

@Composable
private fun MemoPlaybackControls(playback: MemoPlayback) {
    var scrub by remember(playback) { mutableStateOf<Float?>(null) }
    val displayedPosition = scrub?.toInt() ?: playback.position
    val seekLabel = stringResource(R.string.memo_attachment_seek)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Slider(
            value = displayedPosition.toFloat(),
            onValueChange = { scrub = it },
            valueRange = 0f..playback.duration.coerceAtLeast(1).toFloat(),
            enabled = playback.duration > 0,
            onValueChangeFinished = {
                scrub?.let { playback.seek(it.toInt()) }
                scrub = null
            },
            modifier = Modifier.testTag("memo-media-seek").semantics { contentDescription = seekLabel },
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(playbackTime(displayedPosition), Modifier.weight(1f).testTag("memo-media-position"),
                style = MaterialTheme.typography.labelLarge)
            AppCircleIconButton(onClick = { playback.toggle() }, modifier = Modifier.testTag("memo-media-toggle")) {
                Icon(
                    if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (playback.playing) R.string.memo_attachment_pause else R.string.memo_attachment_play),
                )
            }
            Text(playbackTime(playback.duration), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.End)
        }
    }
}

private fun playbackTime(milliseconds: Int): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1000
    return if (seconds >= 3600) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
    }
}

/** All player callbacks, surface changes and controls run on the main thread. */
private class MemoPlayback(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change < 0) pause()
    }
    private val focusRequest = if (Build.VERSION.SDK_INT >= 26) AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener(focusListener)
        .build() else null
    private var hasFocus = false
    private var player: MediaPlayer? = null
    private var display: SurfaceHolder? = null
    private var completed = false
    var duration by mutableIntStateOf(0)
        private set
    var position by mutableIntStateOf(0)
        private set
    var prepared by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var videoAspect by mutableStateOf(0f)
        private set

    fun prepare(file: File) {
        val media = MediaPlayer().also { player = it }
        runCatching {
            display?.let(media::setDisplay)
            media.setAudioAttributes(attributes)
            media.setOnVideoSizeChangedListener { _, width, height ->
                if (height > 0) videoAspect = width.toFloat() / height
            }
            media.setOnPreparedListener {
                duration = it.duration.coerceAtLeast(0)
                prepared = true
            }
            media.setOnCompletionListener {
                completed = true
                position = duration
                playing = false
                abandonFocus()
            }
            media.setOnErrorListener { _, _, _ -> fail(); true }
            file.inputStream().use { media.setDataSource(it.fd) }
            media.prepareAsync()
        }.onFailure { fail() }
    }

    fun toggle() {
        val media = player?.takeIf { prepared } ?: return
        if (playing) {
            pause()
        } else if (requestFocus()) {
            runCatching {
                if (completed) seek(0)
                media.start()
                playing = true
            }.onFailure { fail() }
        }
    }

    fun pause() {
        if (playing) {
            playing = false
            runCatching { player?.pause() }.onFailure { fail() }
            updatePosition()
        }
        abandonFocus()
    }

    fun seek(target: Int) {
        val media = player?.takeIf { prepared } ?: return
        completed = false
        position = target
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) media.seekTo(target.toLong(), MediaPlayer.SEEK_CLOSEST)
            else media.seekTo(target)
        }.onFailure { fail() }
    }

    fun updatePosition() {
        val media = player?.takeIf { prepared } ?: return
        runCatching { position = media.currentPosition.coerceIn(0, duration) }
            .onFailure { fail() }
    }

    fun attach(holder: SurfaceHolder) {
        display = holder
        runCatching { player?.setDisplay(holder) }.onFailure { fail() }
    }

    fun detach() {
        display = null
        pause()
        runCatching { player?.setDisplay(null) }
    }

    fun close() {
        abandonFocus()
        player?.release()
        player = null
    }

    private fun fail() {
        failed = true
        prepared = false
        playing = false
        close()
    }

    @Suppress("DEPRECATION")
    private fun requestFocus(): Boolean {
        val audioManager = manager ?: return true
        val result = if (Build.VERSION.SDK_INT >= 26 && focusRequest != null) {
            audioManager.requestAudioFocus(focusRequest)
        } else {
            audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        hasFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasFocus
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        if (!hasFocus) return
        hasFocus = false
        if (Build.VERSION.SDK_INT >= 26 && focusRequest != null) manager?.abandonAudioFocusRequest(focusRequest)
        else manager?.abandonAudioFocus(focusListener)
    }
}
