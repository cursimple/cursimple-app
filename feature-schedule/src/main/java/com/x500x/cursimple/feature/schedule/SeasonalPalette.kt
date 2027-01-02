package com.x500x.cursimple.feature.schedule

import androidx.compose.ui.graphics.Color
import com.x500x.cursimple.core.kernel.calendar.CalendarFestival

/** Pigments for the illustrations only. Paper is a painted fill, even on a dark surface. */
internal class SeasonalPalette(
    val ink: Color,
    val accent: Color,
    val paper: Color = Color(0xFFFFF6E3),
    val detail: Color = ink,
)

internal fun SeasonalArt.palette(dark: Boolean): SeasonalPalette {
    fun tone(light: Long, night: Long) = Color(if (dark) night else light)
    val vermilion = tone(0xFFBA453D, 0xFFEC7966)
    val gold = tone(0xFFB57B24, 0xFFE6B767)
    val indigo = tone(0xFF475E83, 0xFF98B4D9)
    val jade = tone(0xFF337960, 0xFF79B99A)
    val lake = tone(0xFF39769C, 0xFF84BEE0)
    val frost = Color(0xFFF0F9FF)
    return when (this) {
        is SeasonalArt.Festival -> when (day) {
            CalendarFestival.NewYear -> SeasonalPalette(vermilion, indigo, detail = Color(0xFF99423A))
            CalendarFestival.Laba -> SeasonalPalette(tone(0xFF904F52, 0xFFD78D81), gold, detail = Color(0xFF853D40))
            CalendarFestival.SpringFestivalEve, CalendarFestival.SpringFestival,
            CalendarFestival.NationalDay -> SeasonalPalette(vermilion, gold)
            CalendarFestival.LanternFestival -> SeasonalPalette(tone(0xFFB04056, 0xFFE47D8C), gold, detail = Color(0xFF57434A))
            CalendarFestival.Qingming -> SeasonalPalette(tone(0xFF396969, 0xFF89BBBC), tone(0xFF70904C, 0xFFA5C687))
            CalendarFestival.LabourDay -> SeasonalPalette(tone(0xFFBA691D, 0xFFE69A49), gold)
            CalendarFestival.YouthDay -> SeasonalPalette(lake, tone(0xFF478A87, 0xFF84C9BC), frost)
            CalendarFestival.ChildrensDay -> SeasonalPalette(tone(0xFF397CA7, 0xFF87C6E6), tone(0xFFCC5D53, 0xFFF48F83))
            CalendarFestival.DragonBoat -> SeasonalPalette(jade, tone(0xFF76913F, 0xFFA4C277), detail = Color(0xFF427555))
            CalendarFestival.Qixi -> SeasonalPalette(tone(0xFF766092, 0xFFB9A3D7), tone(0xFFC05E83, 0xFFE998B3))
            CalendarFestival.MidAutumn -> SeasonalPalette(indigo, tone(0xFFB97F25, 0xFFE1AC53), detail = Color(0xFF364D70))
            CalendarFestival.TeachersDay -> SeasonalPalette(indigo, tone(0xFFAE6644, 0xFFE39B69))
            CalendarFestival.DoubleNinth -> SeasonalPalette(tone(0xFF496F71, 0xFF83B5AF), gold)
            CalendarFestival.Christmas -> SeasonalPalette(jade, tone(0xFFB13F50, 0xFFE97781), frost)
        }
        is SeasonalArt.Term -> when (mark) {
            SeasonalMark.Snow -> SeasonalPalette(lake, tone(0xFF6893AD, 0xFFB6DEED), frost)
            SeasonalMark.Dumpling -> SeasonalPalette(lake, tone(0xFF97694E, 0xFFD8AC89), frost, Color(0xFF39769C))
            SeasonalMark.Rain -> SeasonalPalette(lake, jade, frost)
            SeasonalMark.Sprout -> SeasonalPalette(jade, tone(0xFF789341, 0xFFA7C477))
            SeasonalMark.Blossom -> SeasonalPalette(tone(0xFFB85170, 0xFFE68FA5), tone(0xFFD47C72, 0xFFEFB298))
            SeasonalMark.Wheat -> SeasonalPalette(gold, tone(0xFF78803C, 0xFFB2BA72))
            SeasonalMark.Leaf -> when (trail) {
                SeasonalMark.Rain -> SeasonalPalette(jade, lake)
                else -> SeasonalPalette(tone(0xFFB05B34, 0xFFE59C72), gold)
            }
            SeasonalMark.Sun, SeasonalMark.Fireworks -> SeasonalPalette(tone(0xFFC26527, 0xFFE99D5C), gold)
        }
    }
}
