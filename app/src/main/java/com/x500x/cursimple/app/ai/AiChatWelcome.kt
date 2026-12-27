package com.x500x.cursimple.app.ai

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import java.time.LocalDate

private data class Suggestion(val id: Int, val icon: ImageVector, val label: Int, val prompt: Int)

private val suggestions = listOf(
    Suggestion(2, Icons.Rounded.CalendarMonth, R.string.ai_start_week, R.string.ai_chat_quick_explain),
    Suggestion(3, Icons.Rounded.Layers, R.string.ai_all_timetables, R.string.ai_all_timetables),
    Suggestion(0, Icons.Rounded.ImageSearch, R.string.ai_start_import, R.string.ai_chat_quick_extract),
    Suggestion(1, Icons.Rounded.EventBusy, R.string.ai_start_conflicts, R.string.ai_chat_quick_check),
)

@Composable
internal fun AiChatWelcome(
    configured: Boolean,
    today: LocalDate,
    source: AiSchedulePreviewContext,
    onOpenSettings: () -> Unit,
    onPrompt: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val haptics = rememberAppHaptics()
    val week = remember(source.termStart, today) {
        source.termStart?.let { resolveTermWeekNumber(it, today) }?.takeIf { it > 0 }
    }
    val date = stringResource(R.string.ai_start_date, today.monthValue, today.dayOfMonth,
        stringResource(weekdayNameRes(today.dayOfWeek.value)))
    val caption = if (week == null) date else "$date  ·  ${stringResource(R.string.ie_week_label, week)}"
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val scale = LocalDensity.current.fontScale
        val compact = maxHeight < 520.dp || scale >= 1.2f
        val showHeading = maxHeight >= 388.dp
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().fillMaxHeight().testTag("ai-chat-welcome")
                .verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (!compact) {
                Surface(shape = CircleShape, color = colors.primaryContainer.copy(alpha = 0.76f),
                    contentColor = colors.onPrimaryContainer) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(28.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (showHeading) {
                Text(stringResource(R.string.ai_chat_welcome), color = colors.onBackground,
                    style = if (compact) type.titleLarge else type.headlineSmall,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(caption, style = type.bodyMedium, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
            }
            suggestions.forEachIndexed { index, action ->
                key(action.id) {
                    val prompt = stringResource(action.prompt)
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { haptics.click(); onPrompt(prompt) },
                        modifier = Modifier.fillMaxWidth().pressFeedback(interaction).testTag("ai-chat-quick-${action.id}"),
                        interactionSource = interaction,
                        color = Color.Transparent, contentColor = colors.onBackground, shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(Modifier.heightIn(min = if (compact) 48.dp else 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(action.icon, null, Modifier.size(22.dp), tint = colors.primary)
                            Text(stringResource(action.label), Modifier.weight(1f), style = if (compact) type.bodyMedium else type.bodyLarge)
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                        }
                    }
                    if (index < suggestions.lastIndex) HorizontalDivider(Modifier.padding(start = 46.dp, end = 12.dp),
                        color = colors.outlineVariant.copy(alpha = 0.52f))
                }
            }
            if (!configured) {
                Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
                Text(stringResource(R.string.ai_start_local), style = type.bodySmall,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                AppOutlinedButton(onClick = { haptics.click(); onOpenSettings() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ie_go_configure))
                }
            }
        }
    }
}
