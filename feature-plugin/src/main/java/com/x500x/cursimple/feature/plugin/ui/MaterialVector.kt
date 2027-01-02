package com.x500x.cursimple.feature.plugin.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The generated properties cache their vector after the first read, just like Material Icons. */
internal fun materialVector(name: String, autoMirror: Boolean, vararg paths: String): ImageVector {
    val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = autoMirror)
    for (path in paths) {
        val evenOdd = path.startsWith('!')
        builder.addPath(
            pathData = PathParser().parsePathString(if (evenOdd) path.substring(1) else path).toNodes(),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            fill = SolidColor(Color.Black),
            strokeLineWidth = 1f,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
        )
    }
    return builder.build()
}
