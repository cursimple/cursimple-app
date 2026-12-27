package com.x500x.cursimple.app.ai

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.View.MeasureSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ComposeViewContext
import androidx.compose.ui.platform.ExperimentalComposeViewContextApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.app.util.imageShareIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

private const val MAX_IMAGE_WIDTH = 1080
internal const val AI_CHAT_IMAGE_MAX_HEIGHT = 4096
private const val CACHE_KEEP_MS = 24 * 60 * 60 * 1000L

@OptIn(ExperimentalComposeViewContextApi::class)
internal suspend fun exportAiChatImages(
    host: View,
    composition: CompositionContext,
    density: Density,
    colors: ColorScheme,
    turns: List<AiScheduleTurn>,
    interruptedReceipt: AiReplyReceipt?,
    session: AiChatSession,
): Intent {
    require(turns.isNotEmpty())
    val context = host.context
    val viewContext = ComposeViewContext(host, composition)
    val layoutWidth = minOf(host.width, with(density) { 480.dp.roundToPx() })
    check(layoutWidth > 0)
    val width = minOf(layoutWidth, MAX_IMAGE_WIDTH)
    val renderDensity = Density(density.density * width / layoutWidth, density.fontScale)
    val root = File(context.cacheDir, "images/ai-chat")
    val directory = File(root, UUID.randomUUID().toString())
    val pages = AiChatImagePages(directory, width, renderDensity, colors)
    var complete = false
    try {
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - CACHE_KEEP_MS
            root.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
            check(directory.mkdirs())
        }

        suspend fun render(content: @Composable () -> Unit) {
            yield()
            val view = ComposeView(context)
            try {
                view.setContent {
                    CompositionLocalProvider(LocalDensity provides renderDensity) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { content() }
                    }
                }
                view.createComposition(viewContext)
                view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
                view.layout(0, 0, width, view.measuredHeight)
                pages.add(view)
            } finally {
                view.disposeComposition()
            }
        }

        turns.forEachIndexed { index, turn ->
            val thumbnail = turn.sourceKey?.takeIf { turn.arrivedWithImage }?.let { session.thumbnail(it).preview }
            render {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (index == 0) {
                        Text(stringResource(R.string.screen_ai_assistant), style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground)
                    }
                    UserMessage(turn.prompt, thumbnail, turn.documentLabel, position = turn.batch)
                }
            }
            render { AiChatImageReply(turn) }
        }
        if (interruptedReceipt != null) render {
            AiReplySummary(interruptedReceipt, Modifier.padding(start = 8.dp))
        }
        pages.finish()
        val intent = withContext(Dispatchers.IO) { imageShareIntent(context, pages.files) }
        complete = true
        return intent
    } finally {
        pages.release()
        if (!complete) withContext(NonCancellable + Dispatchers.IO) { directory.deleteRecursively() }
    }
}

@Composable
private fun AiChatImageReply(turn: AiScheduleTurn) {
    AssistantMessage(turn.modelLabel, footer = {
        AiReplySummary(AiReplyReceipt(if (turn.attachmentFailed) AiReplyStatus.Failed else AiReplyStatus.Completed, turn.elapsedMs, turn.usage, turn.localSchedule))
    }) {
        if (turn.reply.isNotBlank()) AiChatMarkdown(turn.reply, wrapWideContent = true, assistantReply = true)
        turn.question?.let { question ->
            Text(question.text.withoutAiDividers(), style = MaterialTheme.typography.titleSmall)
            question.options.forEach { option -> Text(option.withoutAiDividers()) }
        }
        val count = turn.courses.size
        if (count > 0) {
            Text(pluralStringResource(R.plurals.ai_chat_review, count, count), style = MaterialTheme.typography.labelMedium)
        } else if (turn.reply.isBlank() && turn.question == null) {
            Text(stringResource(R.string.ai_chat_empty_draft))
        }
    }
}

private class AiChatImagePages(
    private val directory: File,
    private val width: Int,
    density: Density,
    colors: ColorScheme,
) {
    private val background = colors.background.toArgb()
    private val blankColors = listOf(
        colors.background, colors.primaryContainer, colors.surfaceContainerLow, colors.surfaceContainerHigh,
        colors.secondaryContainer, colors.outlineVariant,
    ).map { it.toArgb() }.toIntArray()
    private val padding = with(density) { 16.dp.roundToPx() }
    private val gap = with(density) { 16.dp.roundToPx() }
    // Use a short overlap if the rendered content has no clear gap near the cut.
    private val overlap = (36 * density.density * density.fontScale).roundToInt().coerceIn(1, 256)
    private val fullHeight = AI_CHAT_IMAGE_MAX_HEIGHT - padding * 2
    private var bitmap: Bitmap? = null
    private var bottom = padding
    private val outputFiles = mutableListOf<File>()
    val files: List<File> get() = outputFiles

    suspend fun add(view: View) {
        if (view.height == 0) return
        val remaining = AI_CHAT_IMAGE_MAX_HEIGHT - padding - bottom - gap
        if (bottom > padding && view.height > remaining && (view.height <= fullHeight || remaining < fullHeight / 3)) {
            finish()
        }
        var offset = 0
        while (offset < view.height) {
            val top = if (bottom == padding) padding else bottom + gap
            val height = minOf(view.height - offset, AI_CHAT_IMAGE_MAX_HEIGHT - padding - top)
            val target = bitmap ?: Bitmap.createBitmap(width, AI_CHAT_IMAGE_MAX_HEIGHT, Bitmap.Config.ARGB_8888)
                .also { it.eraseColor(background); bitmap = it }
            Canvas(target).apply {
                clipRect(0, top, width, top + height)
                translate(0f, (top - offset).toFloat())
                view.draw(this)
            }
            bottom = top + height
            offset += height
            if (offset < view.height) {
                val cut = findBlankRow(target, bottom)
                if (cut != null) {
                    Canvas(target).apply {
                        clipRect(0, cut, width, bottom)
                        drawColor(background)
                    }
                    offset -= bottom - cut
                    bottom = cut
                } else {
                    offset -= overlap
                }
                finish()
            }
        }
    }

    private fun findBlankRow(target: Bitmap, end: Int): Int? {
        val start = end - overlap
        val pixels = IntArray(width * overlap)
        target.getPixels(pixels, 0, width, 0, start, width, overlap)
        var consecutive = 0
        for (row in overlap - 1 downTo 0) {
            val first = row * width
            val blank = (first until first + width).all { pixels[it] in blankColors }
            consecutive = if (blank) consecutive + 1 else 0
            if (consecutive == 3) return start + row + 1
        }
        return null
    }

    suspend fun finish() {
        val target = bitmap ?: return
        if (bottom == padding) return
        val height = bottom + padding
        val file = File(directory, "cursimple-chat-${(outputFiles.size + 1).toString().padStart(3, '0')}.png")
        withContext(Dispatchers.IO) {
            val image = Bitmap.createBitmap(target, 0, 0, width, height)
            try {
                file.outputStream().buffered().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                if (image !== target) image.recycle()
            }
        }
        outputFiles += file
        target.eraseColor(background)
        bottom = padding
    }

    fun release() {
        bitmap?.recycle()
    }
}
