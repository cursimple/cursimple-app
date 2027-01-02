package com.x500x.cursimple.feature.schedule

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.core.kernel.calendar.CalendarFestival
import com.x500x.cursimple.core.kernel.calendar.SolarTerm
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import java.time.LocalDate

@Composable
internal fun SeasonalInfoButton(date: LocalDate, scene: SeasonalScene) {
    val art = scene.art
    val name = stringResource(when (art) {
        is SeasonalArt.Festival -> art.day.nameRes
        is SeasonalArt.Term -> art.term.nameRes
    })
    val description = stringResource(R.string.seasonal_info_open, name)
    var open by rememberSaveable(date, name) { mutableStateOf(false) }
    AppCircleIconButton(
        onClick = { open = true },
        modifier = Modifier.testTag("schedule-seasonal-$date").semantics { contentDescription = description },
        size = 38.dp,
        borderColor = Color.Transparent,
        containerColor = Color.Transparent,
        contentColor = scene.ink,
    ) {
        SeasonalIllustration(scene, Modifier.size(30.dp).testTag("seasonal-illustration"))
    }
    if (open) {
        SeasonalInfoCard(scene, name, formatPickerDate(date), onDismiss = { open = false })
    }
}

@Composable
private fun SeasonalInfoCard(scene: SeasonalScene, name: String, dateLabel: String, onDismiss: () -> Unit) {
    val story = remember(scene.art) { scene.art.story() }
    val tip = when (val art = scene.art) {
        is SeasonalArt.Festival -> art.day.tipRes
        is SeasonalArt.Term -> art.term.tipRes
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val paper = lerp(colors.surface, scene.accent, 0.035f)
    val ink = lerp(colors.onSurface, scene.ink, 0.48f)
    val motion = AppMotion.isMotionEnabled(LocalContext.current)
    val entrance = remember(motion) { Animatable(if (motion) 0f else 1f) }
    val closeLabel = stringResource(R.string.schedule_action_close)
    val introduction = stringResource(story.text)
    val greeting = stringResource(tip)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(entrance) {
            if (motion) entrance.animateTo(1f, AppMotion.dialogEnterSpec)
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = closeLabel,
                onClick = onDismiss,
            ))
            Surface(
                modifier = Modifier.padding(20.dp).widthIn(max = 360.dp).fillMaxWidth()
                    .testTag("seasonal-info-card")
                    .graphicsLayer {
                        alpha = entrance.value
                        scaleX = 0.94f + 0.06f * entrance.value
                        scaleY = scaleX
                        translationY = 12.dp.toPx() * (1f - entrance.value)
                    },
                shape = RoundedCornerShape(28.dp),
                color = paper,
                shadowElevation = 16.dp,
            ) {
                Box {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Image(
                            painter = painterResource(story.cover),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(2.04f),
                        )
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                name, modifier = Modifier.semantics { heading() }, color = ink,
                                style = type.headlineSmall, fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            )
                            Text(
                                dateLabel, modifier = Modifier.padding(top = 4.dp),
                                style = type.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                            )
                            Text(
                                introduction, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                style = type.bodyLarge, fontSize = 15.sp, lineHeight = 23.sp, color = colors.onSurface,
                            )
                            HorizontalDivider(color = scene.ink.copy(alpha = 0.18f))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SeasonalIllustration(scene, Modifier.size(28.dp))
                                Text(greeting, style = type.bodyMedium, color = ink, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    AppCircleIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).testTag("seasonal-info-close"),
                        size = 36.dp,
                        containerColor = paper.copy(alpha = 0.94f),
                        borderColor = Color.Transparent,
                        contentColor = colors.onSurface,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = closeLabel, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

private class SeasonalStory(@StringRes val text: Int, @DrawableRes val cover: Int)

private fun SeasonalArt.story() = when (this) {
    is SeasonalArt.Festival -> when (day) {
        CalendarFestival.NewYear -> SeasonalStory(R.string.story_new_year, R.drawable.season_new_year)
        CalendarFestival.SpringFestivalEve -> SeasonalStory(R.string.story_spring_eve, R.drawable.season_spring_eve)
        CalendarFestival.SpringFestival -> SeasonalStory(R.string.story_spring, R.drawable.season_spring)
        CalendarFestival.LanternFestival -> SeasonalStory(R.string.story_lantern, R.drawable.season_lantern)
        CalendarFestival.Qingming -> SeasonalStory(R.string.story_qingming, R.drawable.season_qingming)
        CalendarFestival.LabourDay -> SeasonalStory(R.string.story_labour, R.drawable.season_labour)
        CalendarFestival.YouthDay -> SeasonalStory(R.string.story_youth, R.drawable.season_youth)
        CalendarFestival.ChildrensDay -> SeasonalStory(R.string.story_children, R.drawable.season_children)
        CalendarFestival.DragonBoat -> SeasonalStory(R.string.story_dragon_boat, R.drawable.season_dragon_boat)
        CalendarFestival.Qixi -> SeasonalStory(R.string.story_qixi, R.drawable.season_qixi)
        CalendarFestival.TeachersDay -> SeasonalStory(R.string.story_teachers, R.drawable.season_teachers)
        CalendarFestival.MidAutumn -> SeasonalStory(R.string.story_mid_autumn, R.drawable.season_mid_autumn)
        CalendarFestival.NationalDay -> SeasonalStory(R.string.story_national, R.drawable.season_national)
        CalendarFestival.DoubleNinth -> SeasonalStory(R.string.story_double_ninth, R.drawable.season_double_ninth)
        CalendarFestival.Christmas -> SeasonalStory(R.string.story_christmas, R.drawable.season_christmas)
        CalendarFestival.Laba -> SeasonalStory(R.string.story_laba, R.drawable.season_laba)
    }
    is SeasonalArt.Term -> when (term) {
        SolarTerm.MinorCold -> SeasonalStory(R.string.story_minor_cold, R.drawable.season_minor_cold)
        SolarTerm.MajorCold -> SeasonalStory(R.string.story_major_cold, R.drawable.season_major_cold)
        SolarTerm.StartOfSpring -> SeasonalStory(R.string.story_start_of_spring, R.drawable.season_start_of_spring)
        SolarTerm.RainWater -> SeasonalStory(R.string.story_rain_water, R.drawable.season_rain_water)
        SolarTerm.AwakeningOfInsects -> SeasonalStory(R.string.story_awakening, R.drawable.season_awakening)
        SolarTerm.SpringEquinox -> SeasonalStory(R.string.story_spring_equinox, R.drawable.season_spring_equinox)
        SolarTerm.PureBrightness -> SeasonalStory(R.string.story_pure_brightness, R.drawable.season_pure_brightness)
        SolarTerm.GrainRain -> SeasonalStory(R.string.story_grain_rain, R.drawable.season_grain_rain)
        SolarTerm.StartOfSummer -> SeasonalStory(R.string.story_start_of_summer, R.drawable.season_start_of_summer)
        SolarTerm.GrainBuds -> SeasonalStory(R.string.story_grain_buds, R.drawable.season_grain_buds)
        SolarTerm.GrainInEar -> SeasonalStory(R.string.story_grain_in_ear, R.drawable.season_grain_in_ear)
        SolarTerm.SummerSolstice -> SeasonalStory(R.string.story_summer_solstice, R.drawable.season_summer_solstice)
        SolarTerm.MinorHeat -> SeasonalStory(R.string.story_minor_heat, R.drawable.season_minor_heat)
        SolarTerm.MajorHeat -> SeasonalStory(R.string.story_major_heat, R.drawable.season_major_heat)
        SolarTerm.StartOfAutumn -> SeasonalStory(R.string.story_start_of_autumn, R.drawable.season_start_of_autumn)
        SolarTerm.EndOfHeat -> SeasonalStory(R.string.story_end_of_heat, R.drawable.season_end_of_heat)
        SolarTerm.WhiteDew -> SeasonalStory(R.string.story_white_dew, R.drawable.season_white_dew)
        SolarTerm.AutumnEquinox -> SeasonalStory(R.string.story_autumn_equinox, R.drawable.season_autumn_equinox)
        SolarTerm.ColdDew -> SeasonalStory(R.string.story_cold_dew, R.drawable.season_cold_dew)
        SolarTerm.FrostsDescent -> SeasonalStory(R.string.story_frost, R.drawable.season_frost)
        SolarTerm.StartOfWinter -> SeasonalStory(R.string.story_start_of_winter, R.drawable.season_start_of_winter)
        SolarTerm.MinorSnow -> SeasonalStory(R.string.story_minor_snow, R.drawable.season_minor_snow)
        SolarTerm.MajorSnow -> SeasonalStory(R.string.story_major_snow, R.drawable.season_major_snow)
        SolarTerm.WinterSolstice -> SeasonalStory(R.string.story_winter_solstice, R.drawable.season_winter_solstice)
    }
}
