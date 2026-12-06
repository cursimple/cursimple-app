package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseRemovalAvailabilityTest {
    @Test
    fun `unmodified plugin courses can be removed from the timetable`() {
        assertTrue(canRemoveCourseFromSchedule(pluginOverride = false))
    }

    @Test
    fun `edited plugin courses keep restore as their removal action`() {
        assertTrue(canRemoveCourseFromSchedule(pluginOverride = true))
    }

    @Test
    fun `removing an edited plugin course keeps a hidden tombstone of the edited data`() {
        val plugin = CourseItem("p", "插件课", time = CourseTimeSlot(1, 1, 1))
        val edited = plugin.copy(title = "手动改名")

        assertEquals(edited.copy(hidden = true), courseToHideWhenRemoving(edited, plugin))
        assertEquals(plugin.copy(hidden = true), courseToHideWhenRemoving(null, plugin))
    }
}
