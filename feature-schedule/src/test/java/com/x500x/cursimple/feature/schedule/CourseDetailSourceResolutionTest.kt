package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.TermSchedule
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseDetailSourceResolutionTest {
    private fun labelFor(kind: CourseDetailSourceKind, sourceName: String? = null): String =
        resolveCourseDetailSourceLabel(
            kind = kind,
            sourceName = sourceName,
            aiLabel = "AI 识别",
            manualLabel = "手动添加",
            editedLabel = "手动修改",
            pluginLabel = "插件导入",
            pluginNamedLabel = { "插件导入（$it）" },
            genericLabel = "通用导入",
            genericNamedLabel = { "通用导入（$it）" },
        )

    @Test
    fun distinguishesPluginGenericExternalAndManualOrigins() {
        val pluginSchedule = TermSchedule("t1", "now", sourcePluginId = "school-plugin-v1", sourceName = "长江大学课表")
        val legacyPluginSchedule = TermSchedule("t2", "now", legacyDisplayPluginId = "school-plugin-v1")
        val genericSchedule = TermSchedule("t3", "now", sourcePluginId = null, sourceName = "清华大学", externalImport = false)
        val externalSchedule = TermSchedule("t4", "now", sourceName = "ICS 导入", externalImport = true)

        assertEquals(ScheduleImportOrigin.Plugin, pluginSchedule.toImportOrigin())
        assertEquals(ScheduleImportOrigin.Plugin, legacyPluginSchedule.toImportOrigin())
        assertEquals(ScheduleImportOrigin.Generic, genericSchedule.toImportOrigin())
        assertEquals(ScheduleImportOrigin.External, externalSchedule.toImportOrigin())
        assertEquals(ScheduleImportOrigin.Generic, (null as TermSchedule?).toImportOrigin())

        assertEquals(
            CourseDetailSourceKind.PluginImport,
            resolveCourseDetailSourceKind(false, false, false, ScheduleImportOrigin.Plugin, "长江大学课表"),
        )
        assertEquals(
            CourseDetailSourceKind.GenericImport,
            resolveCourseDetailSourceKind(false, false, false, ScheduleImportOrigin.Generic, "清华大学"),
        )
        assertEquals(
            CourseDetailSourceKind.ExternalImport,
            resolveCourseDetailSourceKind(false, false, false, ScheduleImportOrigin.External, "ICS 导入"),
        )
        assertEquals(
            CourseDetailSourceKind.Manual,
            resolveCourseDetailSourceKind(true, false, false, ScheduleImportOrigin.Plugin, "长江大学课表"),
        )
        assertEquals(
            CourseDetailSourceKind.AiRecognized,
            resolveCourseDetailSourceKind(true, false, true, ScheduleImportOrigin.External, "AI 识别"),
        )
    }

    @Test
    fun manualOverrideAlwaysResolvesToManualEditedRegardlessOfOriginalImport() {
        assertEquals(
            CourseDetailSourceKind.ManualEdited,
            resolveCourseDetailSourceKind(true, true, false, ScheduleImportOrigin.Plugin, "长江大学课表"),
        )
        assertEquals(
            CourseDetailSourceKind.ManualEdited,
            resolveCourseDetailSourceKind(true, true, false, ScheduleImportOrigin.Generic, "清华大学"),
        )
        assertEquals(
            CourseDetailSourceKind.ManualEdited,
            resolveCourseDetailSourceKind(true, true, true, ScheduleImportOrigin.External, "AI 识别"),
        )
        assertEquals("手动修改", labelFor(CourseDetailSourceKind.ManualEdited, "长江大学课表"))
    }

    @Test
    fun formatsDetailSourceLabelsClearlyForAllOrigins() {
        assertEquals("插件导入（长江大学课表）", labelFor(CourseDetailSourceKind.PluginImport, " 长江大学课表 "))
        assertEquals("插件导入", labelFor(CourseDetailSourceKind.PluginImport, "  "))
        assertEquals("通用导入（清华大学）", labelFor(CourseDetailSourceKind.GenericImport, "清华大学"))
        assertEquals("通用导入", labelFor(CourseDetailSourceKind.GenericImport, null))
        assertEquals("ICS 导入", labelFor(CourseDetailSourceKind.ExternalImport, "ICS 导入"))
        assertEquals("通用导入", labelFor(CourseDetailSourceKind.ExternalImport, null))
        assertEquals("手动添加", labelFor(CourseDetailSourceKind.Manual, "长江大学课表"))
        assertEquals("AI 识别", labelFor(CourseDetailSourceKind.AiRecognized, "AI 识别"))
    }
}
