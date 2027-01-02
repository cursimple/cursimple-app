package com.x500x.cursimple.feature.plugin

import androidx.compose.ui.graphics.vector.ImageVector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialVectorTest {
    @Test fun generatedVectorsMatchOfficialGeometryAndMirroring() {
        val icons = "androidx.compose.material.icons"
        for (style in listOf("rounded", "outlined", "automirrored.rounded", "automirrored.outlined")) {
            val pkg = "$icons.$style"
            val getters = Class.forName("$pkg.CompactIconsKt").declaredMethods.filter {
                it.returnType == ImageVector::class.java && it.name.startsWith("get")
            }
            assertTrue("No generated icons for $style", getters.isNotEmpty())
            for (getter in getters) {
                val receiver = getter.parameterTypes.single()
                val instance = receiver.getField("INSTANCE").get(null)
                val name = getter.name.removePrefix("get")
                val official = Class.forName("$pkg.${name}Kt").getMethod(getter.name, receiver)
                val icon = getter.invoke(null, instance)
                assertEquals("$style.$name", official.invoke(null, instance), icon)
                assertSame(icon, getter.invoke(null, instance))
            }
        }
    }
}
