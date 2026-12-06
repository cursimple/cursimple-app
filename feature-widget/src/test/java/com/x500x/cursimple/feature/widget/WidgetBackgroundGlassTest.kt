package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.widget.WidgetBackgroundMode
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetBackgroundGlassTest {
    @Test
    fun `image mode keeps content surface translucent`() {
        val theme = WidgetThemePreferences(
            themeAccent = ThemeAccent.Pink,
            backgroundMode = WidgetBackgroundMode.Image,
            backgroundOpacityPercent = 100,
        )

        assertEquals(28, widgetContentSurfaceOpacity(theme))
        assertEquals(0x18, widgetBackgroundScrimAlpha(theme))
    }

    @Test
    fun `theme mode keeps the existing opaque content surface`() {
        val theme = WidgetThemePreferences(backgroundOpacityPercent = 100)

        assertEquals(100, widgetContentSurfaceOpacity(theme))
        assertEquals(0x66, widgetBackgroundScrimAlpha(theme))
    }
}
