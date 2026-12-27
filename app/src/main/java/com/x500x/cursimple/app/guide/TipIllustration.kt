package com.x500x.cursimple.app.guide

import android.graphics.drawable.Animatable
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import com.x500x.cursimple.feature.widget.R as WidgetR
import kotlinx.coroutines.delay

@Composable
internal fun TipIllustration(@StringRes topic: Int) {
    val colors = MaterialTheme.colorScheme
    val panel = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainer)
    when (topic) {
        R.string.about_tip_week, R.string.about_tip_courses -> GestureDemo(topic == R.string.about_tip_week, panel)
        R.string.about_tip_widget -> Image(
            painterResource(WidgetR.drawable.widget_preview_today), stringResource(WidgetR.string.widget_label_today),
            panel.heightIn(max = 160.dp).padding(8.dp).testTag("tip-widget"),
        )
        else -> Column(panel.padding(12.dp).testTag("tip-steps-$topic"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (topic) {
                R.string.about_tip_export -> {
                    GuideHeading(Icons.Rounded.Share, R.string.ie_section_export)
                    GuideAction(Icons.Rounded.Image, R.string.ie_image_panel_title)
                    GuideOptions(R.string.ie_image_scope_single_week, R.string.ie_image_scope_all_weeks)
                }
                R.string.about_tip_components -> {
                    GuideHeading(Icons.Rounded.Storefront, R.string.components_hub_market)
                    GuideAction(Icons.Rounded.Extension, R.string.nav_components)
                    GuideAction(Icons.Rounded.NotificationsActive, R.string.settings_class_notice_skin_header, switch = true)
                }
                R.string.about_tip_ai -> {
                    GuideHeading(Icons.Rounded.AutoAwesome, R.string.screen_ai_assistant, chat = true)
                    GuideAction(Icons.Rounded.AddCircle, R.string.ai_chat_attach, end = Icons.AutoMirrored.Rounded.Send)
                    GuideAction(Icons.Rounded.CalendarMonth, R.string.ai_chat_preview, end = Icons.Rounded.CheckCircle)
                }
                R.string.about_tip_backup -> {
                    GuideHeading(Icons.Rounded.Folder, R.string.ie_section_backup)
                    GuideAction(Icons.Rounded.Backup, R.string.ie_local_backup_title)
                    GuideAction(Icons.Rounded.FolderZip, R.string.ie_local_backup_export)
                }
            }
        }
    }
}

@Composable
private fun GuideHeading(icon: ImageVector, @StringRes text: Int, chat: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(text), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        if (chat) {
            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.ai_history_title), Modifier.size(20.dp))
            Icon(Icons.Rounded.Share, stringResource(R.string.ai_chat_share_screenshot), Modifier.size(20.dp))
            Icon(Icons.Rounded.EditNote, stringResource(R.string.ai_chat_new), Modifier.size(20.dp))
        }
    }
}

@Composable
private fun GuideAction(icon: ImageVector, @StringRes text: Int,
                        end: ImageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight, switch: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = colors.surface) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.background(colors.primaryContainer, CircleShape).padding(6.dp).size(18.dp),
                tint = colors.onPrimaryContainer)
            Text(stringResource(text), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            if (switch) Box(Modifier.size(32.dp, 20.dp).background(colors.primary, CircleShape).padding(3.dp)) {
                Spacer(Modifier.align(Alignment.CenterEnd).size(14.dp).background(colors.onPrimary, CircleShape))
            } else Icon(end, null, Modifier.size(18.dp), tint = colors.primary)
        }
    }
}

@Composable
private fun GuideOptions(@StringRes selected: Int, @StringRes other: Int) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.medium, color = colors.primary) {
            Text(stringResource(selected), Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Text(stringResource(other), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun GestureDemo(week: Boolean, modifier: Modifier) {
    val motion = AppMotion.isMotionEnabled(LocalContext.current)
    var playing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val name = if (week) "week" else "courses"
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        delay(if (week) 850 else 1250)
        result = true
        delay(700)
        playing = false
    }
    Surface(
        onClick = { result = !motion && !result; playing = motion && !playing },
        modifier = modifier.testTag("tip-$name"), color = colors.surfaceContainer, shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (week) {
                Box(contentAlignment = Alignment.TopCenter) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Menu, null, Modifier.size(18.dp))
                            Spacer(Modifier.weight(1f))
                            Surface(shape = CircleShape, color = if (result) colors.primary else colors.surface) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (result) stringResource(R.string.main_this_week) else stringResource(R.string.ie_week_label, 8),
                                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Rounded.AddCircle, null, Modifier.size(18.dp), tint = colors.primary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(7) { day ->
                                val color = when ((day + if (result) 2 else 0) % 5) {
                                    0 -> colors.primaryContainer
                                    1 -> colors.tertiaryContainer
                                    3 -> colors.secondaryContainer
                                    else -> colors.surface
                                }
                                Box(Modifier.weight(1f).height(48.dp).background(colors.surface, RoundedCornerShape(6.dp))) {
                                    Spacer(Modifier.fillMaxWidth().height(30.dp).align(if (day % 2 == 0) Alignment.TopCenter else Alignment.BottomCenter)
                                        .background(color, RoundedCornerShape(6.dp)))
                                }
                            }
                        }
                    }
                    if (!result) GesturePointer(R.drawable.tip_double_tap, playing, Modifier.padding(top = 12.dp))
                }
            } else {
                Box {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(R.string.guide_example_physics, R.string.guide_example_english).forEachIndexed { index, label ->
                            val selected = result && index == 0
                            Surface(shape = MaterialTheme.shapes.medium, color = if (selected) colors.primaryContainer else colors.surface) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        null, Modifier.size(18.dp), tint = colors.primary)
                                    Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    if (!result) Icon(Icons.Rounded.MoreVert, null, Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    if (!result) GesturePointer(R.drawable.tip_long_press, playing, Modifier.align(Alignment.TopEnd).padding(end = 16.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val action = when {
                    !motion -> if (result) R.string.guide_previous else R.string.guide_next
                    playing -> R.string.tip_pause
                    else -> R.string.tip_play
                }
                Icon(if (!motion) Icons.Rounded.SwapHoriz else if (playing) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                    null, Modifier.size(20.dp), tint = colors.primary)
                Text(stringResource(action), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.primary)
                if (result && !week) Text(stringResource(ScheduleR.string.schedule_selected_count, 1),
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun GesturePointer(@DrawableRes gif: Int, playing: Boolean, modifier: Modifier = Modifier) {
    key(playing) {
        AndroidView(modifier = modifier.size(68.dp), factory = { context ->
            ImageView(context).apply {
                setImageResource(gif)
                if (playing) (drawable as? Animatable)?.start()
            }
        }, onRelease = { (it.drawable as? Animatable)?.stop() }, update = {})
    }
}
