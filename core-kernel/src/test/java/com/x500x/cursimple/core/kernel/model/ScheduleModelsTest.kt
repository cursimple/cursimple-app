package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleModelsTest {

    @Test
    fun coursesOfDay_returnsMatchedCourses() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-25T08:00:00Z",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "c1",
                            title = "高等数学",
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(1, schedule.coursesOfDay(1).size)
        assertEquals(0, schedule.coursesOfDay(2).size)
    }

    @Test
    fun placeholderCourseRoundTripsAndCanBeFilteredForDisplay() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val course = CourseItem(
            id = "placeholder",
            title = "早自习",
            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 1),
            reminderOnly = true,
            slotLabelOverride = "早自习",
            reminderStartTime = "07:10",
            reminderEndTime = "07:50",
        )

        val decoded = json.decodeFromString(CourseItem.serializer(), json.encodeToString(CourseItem.serializer(), course))

        assertEquals(true, decoded.isReminderOnly())
        assertEquals("早自习", decoded.slotLabelOverride)
        assertEquals(emptyList<CourseItem>(), listOf(decoded).visibleScheduleCourses())
        assertEquals(listOf(decoded), listOf(decoded))
    }

    @Test
    fun typedTimesWinOverThePeriodTimes() {
        val period = ClassSlotTime(1, 2, "08:00", "09:35", "上午一")
        val profile = TermTimingProfile(termStartDate = "2026-09-07", slotTimes = listOf(period))
        val course = CourseItem(
            id = "c", title = "实验", time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
            reminderStartTime = " 08:20 ", reminderEndTime = "09:10",
        )

        assertEquals(ClassSlotTime(1, 2, "08:20", "09:10", "上午一"), profile.slotFor(course))
        assertEquals(period, profile.slotFor(course.copy(reminderStartTime = null)))
        assertEquals(period, profile.slotFor(course.copy(reminderEndTime = "08:00")))
        assertEquals(java.time.LocalTime.of(8, 20) to java.time.LocalTime.of(9, 10), course.typedClock())
    }

    @Test fun typedTimesFollowEditsAndRoundTripWithoutSavingDerivedFields() {
        val course = courseOf("lab").copy(reminderStartTime = " 07:40 ", reminderEndTime = "08:39:45")
        val raw = Json.encodeToString(CourseItem.serializer(), course)
        assertEquals(false, "parsedClock" in raw)
        val restored = Json.decodeFromString(CourseItem.serializer(), raw)
        assertEquals(java.time.LocalTime.of(7, 40) to java.time.LocalTime.of(8, 39, 45), restored.typedClock())
        assertEquals(null, restored.copy(reminderStartTime = "bad").typedClock())
        assertEquals(null, restored.copy(reminderStartTime = "09:00").typedClock())
        assertEquals(java.time.LocalTime.of(8, 0), restored.copy(reminderStartTime = "08:00").typedClock()?.first)
    }

    @Test
    fun occurrencesUseTypedTimesBeforeThePeriod() {
        val profile = TermTimingProfile(termStartDate = "2026-09-07", slotTimes = listOf(ClassSlotTime(1, 2, "08:00", "09:35")))
        val course = CourseItem(
            id = "c", title = "实验", weeks = listOf(1), time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
            reminderStartTime = "12:10", reminderEndTime = "13:00",
        )
        val occurrence = scheduledCourseOccurrencesOn(
            java.time.LocalDate.of(2026, 9, 7), listOf(course), profile, java.time.LocalDate.of(2026, 9, 7),
            emptyList(), HolidayCalendarSettings.NONE,
        ).single()

        assertEquals(java.time.LocalTime.of(12, 10), occurrence.start)
        assertEquals(java.time.LocalTime.of(13, 0), occurrence.end)
    }

    @Test
    fun reminderSlotLabelUsesOverrideBeforeTimingProfileLabel() {
        val timingProfile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(ClassSlotTime(1, 1, "08:00", "08:45", "第一节课")),
        )
        val course = CourseItem(
            id = "placeholder",
            title = "早自习",
            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 1),
            reminderOnly = true,
            slotLabelOverride = "早自习",
        )

        assertEquals("早自习", course.reminderSlotLabel(timingProfile))
    }

    @Test
    fun manualCourseOverridesThePluginCourseWithTheSameId() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-25T08:00:00Z",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        courseOf("shared", "插件版"),
                        courseOf("plugin-only", "只有插件有"),
                    ),
                ),
            ),
        )

        val merged = schedule.allCoursesWith(listOf(courseOf("shared", "改过的"), courseOf("m1", "自己加的")))

        // An edited course appears once, including reminder consumers.
        assertEquals(listOf("plugin-only", "shared", "m1"), merged.map { it.id })
        assertEquals("改过的", merged.first { it.id == "shared" }.title)
    }

    @Test
    fun mergingWithoutManualCoursesKeepsThePluginListIntact() {
        val plugin = listOf(courseOf("a"), courseOf("b"))

        assertEquals(plugin, mergeCourseSources(plugin, emptyList()))
        assertEquals(plugin, TermSchedule("t", "now", listOf(DailySchedule(1, plugin))).allCoursesWith(emptyList()))
    }

    @Test
    fun mergingWithoutAScheduleLeavesOnlyManualCourses() {
        val manual = listOf(courseOf("m1"))

        assertEquals(manual, (null as TermSchedule?).allCoursesWith(manual))
    }

    @Test
    fun deletingAPluginCourseHidesItEverywhereWhileKeepingTheTombstone() {
        val schedule = TermSchedule(
            termId = "t",
            updatedAt = "now",
            dailySchedules = listOf(DailySchedule(1, listOf(courseOf("plugin-a"), courseOf("plugin-b")))),
        )
        // A manual hidden record masks its plugin course by ID.
        val manual = listOf(courseOf("plugin-a").copy(hidden = true))

        assertEquals(listOf("plugin-b"), schedule.allCoursesWith(manual).map { it.id })
        assertEquals(listOf("plugin-a"), manual.hiddenCourses().map { it.id })
    }

    @Test
    fun permanentlyDeletedTombstonesStayHiddenButLeaveTheRestoreList() {
        val schedule = TermSchedule(
            termId = "t",
            updatedAt = "now",
            dailySchedules = listOf(DailySchedule(1, listOf(courseOf("plugin-a"), courseOf("plugin-b")))),
        )
        val manual = listOf(courseOf("plugin-a").copy(hidden = true, purged = true), courseOf("plugin-b").copy(hidden = true))

        assertEquals(emptyList<String>(), schedule.allCoursesWith(manual).map { it.id })
        assertEquals(listOf("plugin-b"), manual.hiddenCourses().map { it.id })
    }

    @Test
    fun deletingAManualCourseNeedsNoTombstone() {
        val manual = listOf(courseOf("m1"), courseOf("m2").copy(hidden = true))

        assertEquals(listOf("m1"), (null as TermSchedule?).allCoursesWith(manual).map { it.id })
    }

    private fun courseOf(id: String, title: String = id) = CourseItem(
        id = id,
        title = title,
        time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
    )

    @Test
    fun locationForWeek_usesOverrideThenFallsBack() {
        val course = courseOf("phy", "物理实验").copy(
            location = "默认实验楼",
            weekLocations = mapOf(3 to "东13-A-101", 5 to "东13-A-203"),
        )

        assertEquals("东13-A-101", course.locationForWeek(3))
        assertEquals("东13-A-203", course.locationForWeek(5))
        assertEquals("默认实验楼", course.locationForWeek(4))
        assertEquals("默认实验楼", course.locationForWeek(null))
    }

    @Test
    fun weekLocations_survivesJsonRoundTripAndDefaultsEmpty() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val course = courseOf("phy").copy(weekLocations = mapOf(3 to "A101", 10 to "B202"))

        val decoded = json.decodeFromString(CourseItem.serializer(), json.encodeToString(CourseItem.serializer(), course))
        assertEquals(mapOf(3 to "A101", 10 to "B202"), decoded.weekLocations)

        // Legacy payloads default weekLocations empty and retain the default location.
        val legacy = """{"id":"c","title":"高数","location":"东1","time":{"dayOfWeek":1,"startNode":1,"endNode":2}}"""
        val old = json.decodeFromString(CourseItem.serializer(), legacy)
        assertEquals(emptyMap<Int, String>(), old.weekLocations)
        assertEquals("东1", old.locationForWeek(3))
    }

    @Test
    fun weeklyTeachersRoundTripAndLegacyFallback() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val original = courseOf("lab").copy(
            teacher = "Default teacher", weekTeachers = mapOf(2 to "Teacher A", 3 to "Teacher B", 4 to " "),
            weekLocations = mapOf(2 to "Lab 204"),
        )
        val restored = json.decodeFromString(CourseItem.serializer(), json.encodeToString(CourseItem.serializer(), original))
        assertEquals("Teacher A", restored.teacherForWeek(2))
        assertEquals("Teacher B", restored.teacherForWeek(3))
        assertEquals("Default teacher", restored.teacherForWeek(4))
        assertEquals("Default teacher", restored.teacherForWeek(5))
        assertEquals("Default teacher", restored.teacherForWeek(null))
        assertEquals(original.weekLocations, restored.weekLocations)
        val legacy = json.decodeFromString(CourseItem.serializer(), """{"id":"old","title":"Lab","teacher":"Old teacher","time":{"dayOfWeek":2,"startNode":1,"endNode":2}}""")
        assertEquals(emptyMap<Int, String>(), legacy.weekTeachers)
        assertEquals("Old teacher", legacy.teacherForWeek(2))
    }

    @Test
    fun weeklyTitlesRoundTripAndLegacyFallback() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val original = courseOf("exp").copy(
            title = "Default Title", weekTitles = mapOf(2 to "Exp 1", 3 to "Exp 2", 4 to " "),
        )
        val restored = json.decodeFromString(CourseItem.serializer(), json.encodeToString(CourseItem.serializer(), original))
        assertEquals("Exp 1", restored.titleForWeek(2))
        assertEquals("Exp 2", restored.titleForWeek(3))
        assertEquals("Default Title", restored.titleForWeek(4))
        assertEquals("Default Title", restored.titleForWeek(5))
        assertEquals("Default Title", restored.titleForWeek(null))
        val legacy = json.decodeFromString(CourseItem.serializer(), """{"id":"old","title":"Old Title","time":{"dayOfWeek":2,"startNode":1,"endNode":2}}""")
        assertEquals(emptyMap<Int, String>(), legacy.weekTitles)
        assertEquals("Old Title", legacy.titleForWeek(2))
    }
}

