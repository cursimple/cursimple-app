package com.x500x.cursimple.app.guide

import android.animation.ValueAnimator
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.VideoView
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun GuideAnimation(
    @RawRes resource: Int,
    @DrawableRes poster: Int,
    active: Boolean,
    description: String,
    modifier: Modifier = Modifier,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val context = LocalContext.current
    val motionEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ValueAnimator.areAnimatorsEnabled()
    } else {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val playing = active && motionEnabled && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    var failed by remember(resource) { mutableStateOf(false) }
    Box(modifier) {
        if (playing && !failed) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    VideoView(viewContext).apply {
                        contentDescription = description
                        setOnPreparedListener { player ->
                            player.isLooping = true
                            player.setVolume(0f, 0f)
                        }
                        setOnErrorListener { _, _, _ -> failed = true; true }
                        setVideoURI(Uri.parse("android.resource://${viewContext.packageName}/$resource"))
                        start()
                    }
                },
                onRelease = VideoView::stopPlayback,
                update = { it.contentDescription = description },
            )
        } else {
            Image(painterResource(poster), description, Modifier.fillMaxSize())
        }
    }
}
