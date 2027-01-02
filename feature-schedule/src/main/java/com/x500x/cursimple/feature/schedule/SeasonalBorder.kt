package com.x500x.cursimple.feature.schedule

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.data.ScheduleBannerPreferences
import com.x500x.cursimple.core.kernel.calendar.CalendarFestival
import com.x500x.cursimple.core.kernel.calendar.ChineseCalendarSignals
import com.x500x.cursimple.core.kernel.calendar.SolarTerm
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

internal enum class SeasonalMark { Snow, Dumpling, Sprout, Blossom, Rain, Sun, Wheat, Leaf, Fireworks }

internal sealed class SeasonalArt(val trail: SeasonalMark, val count: Int) {
    class Term(val term: SolarTerm, val mark: SeasonalMark, trail: SeasonalMark, count: Int = 12) : SeasonalArt(trail, count)
    class Festival(val day: CalendarFestival, trail: SeasonalMark, count: Int = 12) : SeasonalArt(trail, count)
}

internal fun SolarTerm.art(): SeasonalArt.Term = when (this) {
    SolarTerm.StartOfSpring -> SeasonalArt.Term(this, SeasonalMark.Sprout, SeasonalMark.Blossom)
    SolarTerm.RainWater -> SeasonalArt.Term(this, SeasonalMark.Rain, SeasonalMark.Rain, 18)
    SolarTerm.AwakeningOfInsects -> SeasonalArt.Term(this, SeasonalMark.Sprout, SeasonalMark.Rain)
    SolarTerm.SpringEquinox -> SeasonalArt.Term(this, SeasonalMark.Blossom, SeasonalMark.Blossom, 16)
    SolarTerm.PureBrightness -> SeasonalArt.Term(this, SeasonalMark.Leaf, SeasonalMark.Rain)
    SolarTerm.GrainRain -> SeasonalArt.Term(this, SeasonalMark.Wheat, SeasonalMark.Rain, 16)
    SolarTerm.StartOfSummer -> SeasonalArt.Term(this, SeasonalMark.Blossom, SeasonalMark.Leaf)
    SolarTerm.GrainBuds -> SeasonalArt.Term(this, SeasonalMark.Wheat, SeasonalMark.Leaf)
    SolarTerm.GrainInEar -> SeasonalArt.Term(this, SeasonalMark.Wheat, SeasonalMark.Wheat)
    SolarTerm.SummerSolstice -> SeasonalArt.Term(this, SeasonalMark.Sun, SeasonalMark.Sun)
    SolarTerm.MinorHeat -> SeasonalArt.Term(this, SeasonalMark.Sun, SeasonalMark.Leaf)
    SolarTerm.MajorHeat -> SeasonalArt.Term(this, SeasonalMark.Sun, SeasonalMark.Fireworks, 16)
    SolarTerm.StartOfAutumn -> SeasonalArt.Term(this, SeasonalMark.Leaf, SeasonalMark.Leaf, 8)
    SolarTerm.EndOfHeat -> SeasonalArt.Term(this, SeasonalMark.Leaf, SeasonalMark.Sun)
    SolarTerm.WhiteDew -> SeasonalArt.Term(this, SeasonalMark.Rain, SeasonalMark.Leaf)
    SolarTerm.AutumnEquinox -> SeasonalArt.Term(this, SeasonalMark.Leaf, SeasonalMark.Wheat, 16)
    SolarTerm.ColdDew -> SeasonalArt.Term(this, SeasonalMark.Rain, SeasonalMark.Snow)
    SolarTerm.FrostsDescent -> SeasonalArt.Term(this, SeasonalMark.Leaf, SeasonalMark.Snow)
    SolarTerm.StartOfWinter -> SeasonalArt.Term(this, SeasonalMark.Dumpling, SeasonalMark.Leaf)
    SolarTerm.MinorSnow -> SeasonalArt.Term(this, SeasonalMark.Snow, SeasonalMark.Snow, 10)
    SolarTerm.MajorSnow -> SeasonalArt.Term(this, SeasonalMark.Snow, SeasonalMark.Snow, 24)
    SolarTerm.WinterSolstice -> SeasonalArt.Term(this, SeasonalMark.Dumpling, SeasonalMark.Snow, 16)
    SolarTerm.MinorCold -> SeasonalArt.Term(this, SeasonalMark.Snow, SeasonalMark.Leaf)
    SolarTerm.MajorCold -> SeasonalArt.Term(this, SeasonalMark.Snow, SeasonalMark.Snow, 18)
}

internal fun CalendarFestival.art(): SeasonalArt.Festival = when (this) {
    CalendarFestival.Qingming -> SeasonalArt.Festival(this, SeasonalMark.Rain)
    CalendarFestival.DragonBoat, CalendarFestival.LabourDay, CalendarFestival.DoubleNinth ->
        SeasonalArt.Festival(this, SeasonalMark.Leaf)
    CalendarFestival.TeachersDay, CalendarFestival.YouthDay, CalendarFestival.Qixi ->
        SeasonalArt.Festival(this, SeasonalMark.Blossom)
    CalendarFestival.Christmas, CalendarFestival.Laba -> SeasonalArt.Festival(this, SeasonalMark.Snow)
    CalendarFestival.NewYear, CalendarFestival.SpringFestivalEve, CalendarFestival.SpringFestival,
    CalendarFestival.LanternFestival, CalendarFestival.MidAutumn, CalendarFestival.ChildrensDay,
    CalendarFestival.NationalDay -> SeasonalArt.Festival(this, SeasonalMark.Fireworks, 16)
}

internal fun seasonalArtOn(date: LocalDate, settings: ScheduleBannerPreferences): SeasonalArt? {
    if (!settings.enabled) return null
    if (settings.festivalsEnabled) ChineseCalendarSignals.festivalOn(date)?.let { return it.art() }
    return if (settings.solarTermsEnabled) ChineseCalendarSignals.solarTermOn(date)?.art() else null
}

// A single clock for the rim, the falling details and the illustration. Only drawing reads it.
internal class SeasonalScene(val art: SeasonalArt, dark: Boolean, motion: Boolean) {
    private val palette = art.palette(dark)
    val ink = palette.ink
    val accent = palette.accent
    val paper = palette.paper
    val detail = palette.detail
    val progress = Animatable(if (motion) 0f else 1f)
    val festival = if (art is SeasonalArt.Festival) FestivalIllustration(art.day, palette) else null
    val termMark = (art as? SeasonalArt.Term)?.mark
    val dumpling = if (termMark == SeasonalMark.Dumpling) dumplingOutline() else null
    val line = Stroke(1.9f)
    val fold = Stroke(1.6f, cap = StrokeCap.Round)
    val fineLine = Stroke(1.4f, cap = StrokeCap.Round)
    val phase = Random.nextFloat()
    val direction = if (Random.nextBoolean()) 1f else -1f
    val particles = List(art.count) { index ->
        Particle((index / 2 + Random.nextFloat()) * 2f / art.count, Random.nextFloat(), Random.nextFloat())
    }
    class Particle(val start: Float, val drift: Float, val speed: Float)
}

@Composable
internal fun rememberSeasonalScene(key: Any, art: SeasonalArt?): SeasonalScene? {
    if (art == null) return null
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val motion = AppMotion.isMotionEnabled(LocalContext.current)
    val scene = remember(key, art, dark, motion) {
        SeasonalScene(art, dark, motion)
    }
    if (motion) LaunchedEffect(scene) {
        scene.progress.animateTo(1f, tween(4600, easing = LinearEasing))
    }
    return scene
}

private fun wave(turns: Float) = sin(turns * (2 * PI).toFloat())

internal fun Modifier.seasonalBorder(scene: SeasonalScene?, radius: Dp, weekFrame: Boolean = false): Modifier {
    if (scene == null) return this
    return drawWithCache {
        val inset = 1.dp.toPx()
        val r = radius.toPx() - inset
        val frame = Path().apply {
            addRoundRect(RoundRect(inset, inset, size.width - inset, size.height - inset, CornerRadius(r)))
        }
        val measure = PathMeasure().apply { setPath(frame, true) }
        val glint = Path()
        val rim = Stroke(1.dp.toPx())
        val light = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
        val compact = size.height < 128.dp.toPx()
        val count = if (compact) 6 else scene.art.count
        val verticalSpan = (size.height - 2 * r).coerceAtLeast(0f)
        val horizontalSpan = (size.width - 2 * r).coerceAtLeast(0f)
        // Leave the day heading clear of the miniature motifs.
        val heading = if (scene.festival != null && !weekFrame && !compact) 40.dp.toPx() else 0f
        val horizontalCount = if (weekFrame) maxOf(6, count / 4 * 2) else 0
        val trail = scene.art.trail
        val rain = trail == SeasonalMark.Rain
        val dumpling = scene.dumpling
        val pleats = Stroke(if (weekFrame) 3.2f else 2.6f, cap = StrokeCap.Round)
        val dumplingScale = (if (weekFrame) 0.29f else 0.36f) * density
        val festivalScale = (if (weekFrame) 11.dp else 13.dp).toPx() / 36f
        onDrawWithContent {
            drawContent()
            val time = scene.progress.value
            val energy = wave(time * 0.5f).coerceAtLeast(0f)
            drawPath(frame, scene.ink, alpha = 0.16f, style = rim)
            if (energy > 0f) {
                val length = measure.length
                val start = (1f + scene.phase + scene.direction * time) % 1f * length
                val end = start + length * 0.12f
                glint.reset()
                measure.getSegment(start, end, glint, true)
                if (end > length) measure.getSegment(0f, end - length, glint, true)
                drawPath(glint, scene.accent, alpha = 0.56f * energy, style = light)
            }
            repeat(count + horizontalCount) { i ->
                val horizontal = i >= count
                val pair = (if (horizontal) i - count else i) / 2
                val edgeCount = if (horizontal) horizontalCount else count
                val index = (pair * scene.art.count / edgeCount) * 2 + i % 2
                val p = scene.particles[index]
                val floating = dumpling != null && i % 5 == 0
                val festivalEdge = !compact && scene.festival != null && (!weekFrame || horizontal || i % 2 == 1)
                val badge = festivalEdge && pair % 3 == 0
                val travel = time * (0.68f + p.speed * 0.6f) * when {
                    floating -> -0.42f
                    rain -> 2.4f
                    trail == SeasonalMark.Fireworks -> 0f
                    else -> 0.68f
                }
                val position = when {
                    festivalEdge -> (pair + 0.5f + 0.22f * wave(time + p.drift)) * 2f / edgeCount
                    horizontal -> (1f + p.start + scene.phase + time * scene.direction * 0.24f) % 1f
                    else -> (1f + p.start + travel) % 1f
                }
                val fade = minOf(1f, position * 12f, (1f - position) * 12f)
                val drift = wave(time * 1.6f + p.drift)
                val edge = when {
                    badge -> if (weekFrame) 5.5f else 7f
                    weekFrame && floating -> 5.2f
                    weekFrame -> 4.5f + drift * 0.3f
                    else -> 6.5f + drift * if (rain) 0.4f else 1.3f
                } * density
                val x = if (horizontal) r + position * horizontalSpan else if (i % 2 == 0) edge else size.width - edge
                val y = if (!horizontal) r + heading + position * (verticalSpan - heading)
                    else if (i % 2 == 0) edge else size.height - edge
                val ink = if (i % 3 == 0) scene.accent else scene.ink
                val color = ink.copy(alpha = fade * (0.30f + energy * 0.24f))
                val extent = (2.4f + p.speed * if (weekFrame) 1.2f else 2.3f) * density
                translate(x, y) {
                    when {
                        badge && scene.festival != null -> scale(festivalScale, pivot = Offset.Zero) {
                            scene.festival.draw(this, drift * energy, small = true)
                        }
                        floating && dumpling != null -> rotate(drift * 15f, Offset.Zero) {
                            scale(dumplingScale, pivot = Offset.Zero) {
                                drawPath(dumpling, color, style = pleats)
                                drawPleats(color)
                            }
                        }
                        trail == SeasonalMark.Fireworks -> {
                            val burst = (p.drift + 3f * time) % 1f
                            val pulse = wave(burst * 0.5f)
                            val radius = extent * (0.5f + burst * if (weekFrame) 0.5f else 1f)
                            drawTrailMark(trail, color.copy(alpha = color.alpha * pulse), radius, drift * 24f)
                        }
                        i % 3 == 1 -> drawCircle(color, extent * 0.38f, Offset.Zero)
                        else -> drawTrailMark(trail, color, extent, drift * 32f)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawTrailMark(mark: SeasonalMark, ink: Color, radius: Float, tilt: Float, stroke: Float = density * 1.1f) {
    when (mark) {
        SeasonalMark.Rain -> drawLine(ink, Offset(radius * 0.4f, -radius), Offset(-radius * 0.4f, radius), stroke * 1.5f, StrokeCap.Round)
        SeasonalMark.Blossom -> repeat(5) { petal ->
            rotate(tilt + petal * 72f, Offset.Zero) {
                drawCircle(ink, radius * 0.36f, Offset(0f, -radius * 0.66f))
            }
        }
        SeasonalMark.Leaf, SeasonalMark.Wheat -> rotate(tilt + 30f, Offset.Zero) {
            drawOval(ink, Offset(-radius * 0.55f, -radius), Size(radius * 1.1f, radius * 2))
        }
        else -> {
            val rays = if (mark == SeasonalMark.Snow) 3 else 4
            repeat(rays) { i ->
                rotate(tilt + i * 180f / rays, Offset.Zero) {
                    drawLine(ink, Offset(0f, -radius), Offset(0f, radius), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
internal fun SeasonalIllustration(scene: SeasonalScene, modifier: Modifier) {
    val outline = remember { Path() }
    Canvas(modifier) {
        val t = scene.progress.value
        val swing = wave(2f * t + scene.phase) * wave(t * 0.5f)
        val ink = scene.ink
        val accent = scene.accent
        val origin = Offset.Zero
        translate(center.x, center.y) {
            scale(size.minDimension / 36f, pivot = origin) {
                when (val mark = scene.termMark) {
                    null -> checkNotNull(scene.festival).draw(this, swing)
                    SeasonalMark.Dumpling -> drawDumpling(scene, checkNotNull(scene.dumpling), outline, swing)
                    SeasonalMark.Snow -> repeat(6) { i ->
                        rotate(i * 60f + 120f * t * scene.direction, origin) {
                            drawLine(ink, origin, Offset(0f, -15f), 2f, StrokeCap.Round)
                            for (side in -1..1 step 2) drawLine(ink, Offset(0f, -8f), Offset(side * 4f, -12f), 2f, StrokeCap.Round)
                        }
                    }
                    SeasonalMark.Sun, SeasonalMark.Fireworks -> {
                        drawCircle(ink, 7.5f, origin)
                        repeat(10) { i ->
                            rotate(i * 36f + t * 72f * scene.direction, origin) {
                                val length = 14f + 2f * swing
                                val color = if (i % 2 == 0) accent else ink
                                drawLine(color, Offset(0f, -11f), Offset(0f, -length), 2f, StrokeCap.Round)
                            }
                        }
                    }
                    SeasonalMark.Blossom -> {
                        repeat(5) { i ->
                            rotate(i * 72f + 72f * t * scene.direction, origin) {
                                drawOval(if (i % 2 == 0) ink else accent, Offset(-5.2f, -15f), Size(10.4f, 14f))
                            }
                        }
                        drawCircle(scene.paper, 4.5f, origin)
                        drawCircle(ink, 2.5f, origin)
                    }
                    SeasonalMark.Sprout, SeasonalMark.Leaf, SeasonalMark.Wheat -> rotate(swing * 12f, Offset(0f, 14f)) {
                        val wheat = mark == SeasonalMark.Wheat
                        drawLine(ink, Offset(0f, 14f), Offset(0f, -8f), 2f, StrokeCap.Round)
                        if (wheat) drawOval(ink, Offset(-2.5f, -16f), Size(5f, 8f))
                        val rows = if (wheat) 3 else if (mark == SeasonalMark.Leaf) 2 else 1
                        repeat(rows) { i ->
                            for (side in -1..1 step 2) {
                                val y = i * (if (wheat) 6f else 10f) - 6f
                                val w = if (wheat) 5f else 8f
                                val h = if (wheat) 11f else 16f
                                rotate(side * 48f, Offset(0f, y + h * 0.4f)) {
                                    drawOval(if (side == 1) ink else accent, Offset(-w / 2, y - h * 0.6f), Size(w, h))
                                }
                            }
                        }
                    }
                    SeasonalMark.Rain -> translate(0f, 2f * swing) {
                        outline.reset()
                        outline.moveTo(0f, -15f)
                        outline.cubicTo(3f, -9f, 10f, -2f, 10f, 4f)
                        outline.cubicTo(10f, 17f, -10f, 17f, -10f, 4f)
                        outline.cubicTo(-10f, -2f, -3f, -9f, 0f, -15f)
                        drawPath(outline, ink)
                        drawCircle(scene.paper, 2.2f, Offset(-4f, 5f))
                    }
                }
            }
        }
    }
}

private fun dumplingOutline() = Path().apply {
    moveTo(-15f, 6f)
    cubicTo(-13f, 4f, -12f, -4f, -8f, -3f)
    cubicTo(-6f, -7f, -4f, -7f, -2f, -6f)
    cubicTo(0f, -8f, 3f, -7f, 4f, -5f)
    cubicTo(9f, -6f, 10f, 2f, 14f, 5f)
    cubicTo(9f, 12f, -9f, 13f, -15f, 6f)
    close()
}

private fun DrawScope.drawPleats(ink: Color) {
    for (i in -1..1) drawLine(ink, Offset(i * 5.8f - 2f, -5f + i * i), Offset(i * 4f - 1f, -1f), 1.7f, StrokeCap.Round)
}

private fun DrawScope.drawDumpling(scene: SeasonalScene, outline: Path, path: Path, swing: Float) {
    val ink = scene.ink
    val accent = scene.accent
    drawOval(ink.copy(alpha = 0.20f), Offset(-15f, 11f), Size(28f, 4f))
    translate(0f, -2.5f * swing) {
        for (i in 0..1) drawLine(accent, Offset(15f, -14f + i * 4f), Offset(1f, -4f + i * 2f), 1.8f, StrokeCap.Round)
        drawPath(outline, scene.paper)
        drawPath(outline, scene.detail, style = scene.line)
        drawPleats(scene.detail)
        path.reset()
        path.moveTo(-10f, 5f)
        path.cubicTo(-6f, 8f, 4f, 8f, 9f, 5f)
        drawPath(path, accent, alpha = 0.55f, style = scene.fold)
    }
    repeat(2) { i ->
        val rise = (scene.progress.value * 3 + i * 0.5f + scene.phase) % 1f
        val x = -12f + i * 5f
        val y = -6f - 5f * rise
        path.reset()
        path.moveTo(x, y)
        path.cubicTo(x + 3f, y - 2f, x - 2f, y - 3f, x, y - 6f)
        drawPath(path, accent, alpha = 0.3f + 0.6f * wave(rise * 0.5f), style = scene.fineLine)
    }
}
