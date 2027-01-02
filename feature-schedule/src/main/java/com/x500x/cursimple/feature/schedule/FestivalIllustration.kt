package com.x500x.cursimple.feature.schedule

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.x500x.cursimple.core.kernel.calendar.CalendarFestival

/** A 36-unit illustration. The same silhouette is used at the rim, without the fine details. */
internal class FestivalIllustration(day: CalendarFestival, palette: SeasonalPalette) {
    private class Layer(val path: Path, val color: Color, val stroke: Stroke?)
    private val layers = mutableListOf<Layer>()
    private var rimLayers = 0
    private val hanging = day == CalendarFestival.SpringFestival || day == CalendarFestival.SpringFestivalEve

    private fun fill(color: Color, data: String) {
        layers.add(Layer(PathParser().parsePathString(data).toPath(), color, null))
    }

    private fun line(color: Color, width: Float, data: String) {
        val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        layers.add(Layer(PathParser().parsePathString(data).toPath(), color, stroke))
    }

    private fun details() { rimLayers = layers.size }

    init {
        val ink = palette.ink
        val accent = palette.accent
        val paper = palette.paper
        val detail = palette.detail
        when (day) {
            CalendarFestival.NewYear -> {
                // Tear-off calendar with a turned corner.
                fill(ink, "M7 5H29Q33 5 33 9V25L25 33H7Q3 33 3 29V9Q3 5 7 5Z")
                fill(paper, "M6 13H30V24L24 30H6Z")
                line(detail, 3.5f, "M14 19L18 16V27")
                line(accent, 3.5f, "M11 3V8M25 3V8")
                details()
                fill(accent, "M24 24H33L24 33Z")
                line(detail, 2f, "M14 27H22")
                line(paper, 2f, "M8 9H14M22 9H28")
            }
            CalendarFestival.Laba -> {
                // A spoon, steam and scattered beans in the porridge.
                line(accent, 3.4f, "M22 17L31 4M12 11C16 8 9 7 13 3M19 11C23 8 16 7 20 3")
                fill(ink, "M2 18C2 11 34 11 34 18Q33 27 24 30V33H12V30Q3 27 2 18Z")
                fill(paper, "M5 18C5 14 31 14 31 18C31 22 5 22 5 18Z")
                details()
                line(detail, 2.8f, "M10 18L11 17.6M18 19L19 18.5M24 17H25")
                line(paper, 1.7f, "M8 23Q17 27 28 23")
            }
            CalendarFestival.SpringFestivalEve -> {
                // A knotted string with staggered pairs of firecrackers.
                line(accent, 2.6f, "M18 3V30M8 12L18 7L28 12M8 23L18 18L28 23")
                fill(ink, "M9 7L15 11L9 20L3 16ZM27 7L33 16L27 20L21 11ZM9 19L15 23L9 32L3 28ZM27 19L33 28L27 32L21 23Z")
                fill(accent, "M18 1L23 6L18 11L13 6Z")
                details()
                line(paper, 1.7f, "M6 14L10 16.7M26 16.7L30 14M6 26L10 28.7M26 28.7L30 26")
                line(accent, 2f, "M15 33L18 29L21 33")
            }
            CalendarFestival.SpringFestival -> {
                line(accent, 3f, "M18 2V7M18 24V33M11 6H25M11 26H25")
                fill(ink, "M3 16C3 2 33 2 33 16C33 30 3 30 3 16Z")
                line(paper, 2f, "M15 7C9 11 9 21 15 25M21 7C27 11 27 21 21 25")
                details()
                fill(paper, "M18 11L22 16L18 21L14 16Z")
                line(accent, 1.7f, "M15 29L14 33M21 29L22 33")
            }
            CalendarFestival.LanternFestival -> {
                // Porcelain soup spoon with a split black-sesame tangyuan.
                fill(ink, "M2 22Q4 17 18 16L29 3C32 0 36 4 34 7L25 22Q20 34 9 32Q0 30 2 22Z")
                fill(paper, "M3 21C3 7 20 4 22 18L17 17L19 22Q11 27 3 21Z")
                line(accent, 2.3f, "M3 21C3 7 20 4 22 18L17 17L19 22Q11 27 3 21Z")
                fill(detail, "M12 18Q12 14 17 16L16 19L18 22Q11 23 12 18Z")
                details()
                line(paper, 1.6f, "M6 27Q13 31 20 24M31 6L25 14")
                line(accent, 1.8f, "M7 9C10 7 5 6 8 3M14 6Q16 4 14 2")
            }
            CalendarFestival.Qingming -> {
                // A fork-tailed swallow under hanging willow leaves.
                fill(ink, "M2 5Q13 6 19 16Q26 12 29 17L35 19L29 21Q24 27 14 25L3 32L8 23L2 19L13 20Q9 11 2 5Z")
                fill(accent, "M18 1Q28 2 24 12Q19 9 18 1ZM27 2Q37 5 32 14Q27 11 27 2Z")
                details()
                fill(paper, "M15 22Q20 18 26 21Q22 25 15 22Z")
                line(paper, 1.8f, "M26 17.5H26.2")
                line(accent, 1.4f, "M16 2Q26 3 33 1")
            }
            CalendarFestival.LabourDay -> {
                fill(ink, "M4 23Q4 6 18 6Q32 6 32 23L35 25V28Q18 33 1 28V25Z")
                fill(accent, "M13 19V6Q13 4 15 4H21Q23 4 23 6V19Z")
                line(paper, 2.2f, "M4 24Q18 28 32 24M12 9L13 19M24 9L23 19")
                details()
                line(paper, 1.7f, "M8 15L9 20M28 15L27 20")
            }
            CalendarFestival.YouthDay -> {
                fill(ink, "M1 15L34 2L25 33L15 23L9 30L10 19Z")
                fill(accent, "M9 30L10 19L31 5L15 23Z")
                line(paper, 2.2f, "M9 19L31 5L15 23")
                details()
                line(accent, 2f, "M2 26L6 23M13 34L17 30")
            }
            CalendarFestival.ChildrensDay -> {
                line(ink, 1.8f, "M9 19L18 33L28 19M18 15V33")
                fill(accent, "M9 23C-1 20 -1 8 9 8C19 8 19 20 9 23ZM27 23C17 20 17 8 27 8C37 8 37 20 27 23Z")
                fill(ink, "M18 20C6 15 7 2 18 2C29 2 30 15 18 20Z")
                details()
                line(paper, 2f, "M13 10Q13 7 16 6M5 15L6 13M29 12L31 15")
                line(accent, 2.5f, "M14 31L22 28M14 28L22 31")
            }
            CalendarFestival.DragonBoat -> {
                // Leaf-wrapped zongzi with a rice tip and a tied cord.
                fill(ink, "M14 4Q18 0 22 4L34 25Q36 30 30 31Q17 35 5 31Q0 30 3 24Z")
                fill(paper, "M17 6Q18 5 19 6L25 16L16 19L11 16Z")
                fill(accent, "M5 24L9 16L29 31Q12 34 5 30Q2 29 5 24Z")
                line(paper, 2.1f, "M8 19L27 29M28 19L9 29")
                details()
                line(detail, 1.6f, "M17 12L18 11M20 15L21 14")
                line(paper, 1.6f, "M18 24C11 16 9 25 18 24C27 25 25 16 18 24L21 30M18 24L15 30")
            }
            CalendarFestival.Qixi -> {
                fill(accent, "M18 18C-2 7 13 -2 18 6C23 -2 38 7 18 18Z")
                line(ink, 3.2f, "M3 30Q18 10 33 30M3 24V31M33 24V31")
                details()
                line(ink, 1.7f, "M4 23Q18 7 32 23M9 19V23M27 19V23M18 16V20")
                line(accent, 1.7f, "M11 31Q14 29 17 31T24 31M4 10V15M1.5 12.5H6.5")
            }
            CalendarFestival.MidAutumn -> {
                fill(accent, "M18 3C38 3 38 33 18 33C-2 33 -2 3 18 3Z")
                val rabbit = "M10 28Q7 22 14 17C3 4 11 2 17 15C16 0 24 0 21 16Q30 22 24 28Q17 33 10 28Z"
                fill(paper, rabbit)
                line(detail, 1.3f, rabbit)
                details()
                line(detail, 2f, "M14 22V23M21 22V23")
                line(detail, 1.4f, "M16 25L17.5 26L19 25")
                line(paper, 1.6f, "M27 10V15M24.5 12.5H29.5")
            }
            CalendarFestival.TeachersDay -> {
                fill(ink, "M2 8Q11 6 18 11Q25 6 34 8V29Q25 27 18 32Q11 27 2 29Z")
                line(paper, 2f, "M18 12V29M6 14L13 15M6 19L13 20")
                fill(accent, "M19 24L20 17L30 1L35 4L25 20Z")
                details()
                line(paper, 1.8f, "M29 5L32 7M21 17L24 19M23 25L30 23M6 24L11 24.5")
            }
            CalendarFestival.NationalDay -> {
                // Double eaves and the arched gates of Tiananmen.
                fill(ink, "M2 24H34V33H2ZM7 20H29V24H7ZM9 11H27V17H9Z")
                fill(accent, "M3 10Q9 10 12 6H24Q27 10 33 10L29 12H7ZM1 17Q8 18 11 14H25Q28 18 35 17L31 21H5Z")
                fill(paper, "M15 33V29C15 25 21 25 21 29V33Z")
                details()
                line(paper, 2.2f, "M8 33V29M28 33V29M6 24H30")
                line(paper, 1.3f, "M12 13H24")
                fill(ink, "M18 0L19 2L22 2L20 4L20 6L18 5L16 6L16 4L14 2H17Z")
            }
            CalendarFestival.DoubleNinth -> {
                fill(accent, "M25 3C34 3 34 16 25 16C16 16 16 3 25 3Z")
                fill(ink, "M1 31L13 6L21 21L26 15L35 31Z")
                fill(paper, "M8 22L13 12L18 22L13 19Z")
                details()
                line(accent, 2.5f, "M23 25V34M19 27L27 32M19 32L27 27")
                line(paper, 2.3f, "M23 29.5H23.2")
            }
            CalendarFestival.Christmas -> {
                fill(accent, "M15 26H21V34H15ZM18 0L20 4L25 4L21 7L22 12L18 9L14 12L15 7L11 4L16 4Z")
                fill(ink, "M18 7L28 17H24L32 24H27L35 30H1L9 24H4L12 17H8Z")
                details()
                line(paper, 2f, "M12 17Q17 20 24 16M9 24Q18 27 28 23")
                line(paper, 2.6f, "M18 13H18.2M14 22H14.2M23 28H23.2")
            }
        }
    }

    fun draw(scope: DrawScope, swing: Float, small: Boolean = false) = with(scope) {
        val amplitude = if (hanging) 10f else 4f
        rotate(swing * amplitude, if (hanging) Offset(0f, -15f) else Offset.Zero) {
            translate(-18f, -18f) {
                val count = if (small) rimLayers else layers.size
                val opacity = if (small) 0.64f else 1f
                for (i in 0 until count) {
                    val layer = layers[i]
                    if (layer.stroke == null) drawPath(layer.path, layer.color, alpha = opacity)
                    else drawPath(layer.path, layer.color, alpha = opacity, style = layer.stroke)
                }
            }
        }
    }
}
