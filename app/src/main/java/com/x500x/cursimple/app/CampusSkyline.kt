package com.x500x.cursimple.app

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp

/** Anchor the clock tower to the right edge. Only the landscape stretches on wide screens. */
@Composable
internal fun CampusSkyline(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.primary
    val paper = colors.surface
    val wall = lerp(paper, ink, 0.23f)
    val shade = lerp(paper, ink, 0.52f)
    val sun = lerp(colors.tertiaryContainer, colors.tertiary, 0.32f)
    Canvas(modifier) {
        val unit = size.height / 88f
        val width = size.width / unit
        scale(unit, pivot = Offset.Zero) {
            drawPath(Path().apply {
                moveTo(0f, 63f)
                cubicTo(width * 0.24f, 93f, width * 0.57f, 48f, width, 65f)
                lineTo(width, 88f)
                lineTo(0f, 88f)
                close()
            }, ink.copy(alpha = 0.13f))
            translate(left = width - 124f) {
                fun block(x: Float, y: Float, w: Float, h: Float, color: Color) =
                    drawRect(color, Offset(x, y), Size(w, h))
                fun tree(x: Float, y: Float, radius: Float, color: Color) {
                    drawCircle(color, radius, Offset(x, y))
                    drawLine(ink, Offset(x, y), Offset(x, 84f), 1.6f, StrokeCap.Round)
                }
                drawCircle(sun, 17f, Offset(93f, 29f))
                tree(114f, 56f, 16f, shade)
                tree(19f, 64f, 11f, shade)
                // Two classroom wings and a central clock tower.
                block(29f, 49f, 78f, 31f, paper)
                block(26f, 46f, 84f, 4f, ink)
                block(29f, 50f, 78f, 3f, wall)
                for (wing in 0..1) for (column in 0..2) for (floor in 0..1) {
                    block(33f + wing * 49f + column * 8f, 55f + floor * 11f, 4f, 7f, shade)
                }
                block(56f, 26f, 24f, 55f, wall)
                block(76f, 26f, 4f, 55f, shade)
                block(54f, 45f, 28f, 2f, shade)
                drawPath(Path().apply {
                    moveTo(52f, 27f)
                    lineTo(68f, 8f)
                    lineTo(84f, 27f)
                    close()
                }, ink)
                drawCircle(ink, 7.5f, Offset(68f, 36f))
                drawCircle(paper, 6f, Offset(68f, 36f))
                drawLine(ink, Offset(68f, 32f), Offset(68f, 36f), 1.5f, StrokeCap.Round)
                drawLine(ink, Offset(68f, 36f), Offset(71f, 38f), 1.5f, StrokeCap.Round)
                drawCircle(ink, 6f, Offset(68f, 65f))
                block(62f, 65f, 12f, 16f, ink)
                tree(33f, 65f, 9f, ink)
                tree(106f, 66f, 10f, ink)
            }
            drawPath(Path().apply {
                moveTo(0f, 76f)
                cubicTo(width * 0.27f, 50f, width * 0.45f, 99f, width - 124f, 78f)
                quadraticTo(width - 75f, 68f, width, 79f)
                lineTo(width, 88f)
                lineTo(0f, 88f)
                close()
            }, shade)
            drawPath(Path().apply {
                moveTo(0f, 86f)
                cubicTo(width * 0.32f, 61f, width * 0.67f, 108f, width, 69f)
                lineTo(width, 88f)
                lineTo(0f, 88f)
                close()
            }, ink)
        }
    }
}
