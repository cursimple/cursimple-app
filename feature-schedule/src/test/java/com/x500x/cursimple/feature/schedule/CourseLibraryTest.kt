package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.ScheduleEventSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseLibraryTest {

    private fun course(
        id: String,
        title: String = id,
        dayOfWeek: Int = 1,
        startNode: Int = 1,
        teacher: String = "",
        location: String = "",
        reminderOnly: Boolean = false,
    ) = CourseItem(
        id = id,
        title = title,
        teacher = teacher,
        location = location,
        reminderOnly = reminderOnly,
        time = CourseTimeSlot(dayOfWeek = dayOfWeek, startNode = startNode, endNode = startNode + 1),
    )

    @Test
    fun `event source filter keeps all events selected by default`() {
        val events = listOf(event("manual"), event("plugin", source = ScheduleEventSource("plugin", "item")))

        assertEquals(events, filterLibraryEvents(events, EventSourceKind.entries.toSet()))
    }

    @Test
    fun `event source filter supports plugin and user-created selections`() {
        val manual = event("manual")
        val plugin = event("plugin", source = ScheduleEventSource("plugin", "item"))
        val anotherPlugin = event("plugin-2", source = ScheduleEventSource("plugin", "item-2"))
        val events = listOf(manual, plugin, anotherPlugin)

        assertEquals(listOf(plugin, anotherPlugin), filterLibraryEvents(events, setOf(EventSourceKind.Plugin)))
        assertEquals(listOf(manual), filterLibraryEvents(events, setOf(EventSourceKind.UserCreated)))
        assertEquals(events, filterLibraryEvents(events, EventSourceKind.entries.toSet()))
        assertEquals(emptyList<ScheduleEvent>(), filterLibraryEvents(events, emptySet()))
    }

    @Test
    fun `event source filter preserves original order`() {
        val firstPlugin = event("plugin-1", source = ScheduleEventSource("plugin", "1"))
        val manual = event("manual")
        val secondPlugin = event("plugin-2", source = ScheduleEventSource("plugin", "2"))

        assertEquals(
            listOf(firstPlugin, secondPlugin),
            filterLibraryEvents(listOf(firstPlugin, manual, secondPlugin), setOf(EventSourceKind.Plugin)),
        )
    }

    private fun event(id: String, source: ScheduleEventSource? = null) = ScheduleEvent(
        id = id,
        title = id,
        date = "2026-09-25",
        startTime = "12:00",
        endTime = "13:00",
        source = source,
    )

    @Test
    fun `courses from both sources are merged and tagged`() {
        val library = buildCourseLibrary(
            pluginCourses = listOf(course("p1")),
            manualCourses = listOf(course("m1")),
        )

        assertEquals(2, library.size)
        assertEquals(CourseSource.Plugin, library.first { it.course.id == "p1" }.source)
        assertEquals(CourseSource.Manual, library.first { it.course.id == "m1" }.source)
    }

    @Test
    fun `every course is editable, plugin ones included`() {
        val library = buildCourseLibrary(listOf(course("p1")), listOf(course("m1")))

        assertTrue(library.first { it.course.id == "p1" }.editable)
        assertTrue(library.first { it.course.id == "m1" }.editable)
    }

    @Test
    fun `only self-added manual courses can be deleted`() {
        val library = buildCourseLibrary(listOf(course("p1")), listOf(course("m1")))

        assertFalse(library.first { it.course.id == "p1" }.removable)
        assertTrue(library.first { it.course.id == "m1" }.removable)
        assertFalse(library.first { it.course.id == "m1" }.restorable)
    }

    @Test
    fun `an edited plugin course is restorable instead of deletable`() {
        val library = buildCourseLibrary(
            pluginCourses = listOf(course("same", title = "插件版")),
            manualCourses = listOf(course("same", title = "改过的")),
        )

        val entry = library.single()
        assertTrue(entry.overridesPlugin)
        assertTrue(entry.editable)
        // Deleting an override restores the plugin original.
        assertFalse(entry.removable)
        assertTrue(entry.restorable)
    }

    @Test
    fun `reminder placeholders never reach the library`() {
        val library = buildCourseLibrary(
            pluginCourses = listOf(course("p1", reminderOnly = true)),
            manualCourses = listOf(course("m1", reminderOnly = true), course("m2")),
        )

        assertEquals(listOf("m2"), library.map { it.course.id })
    }

    @Test
    fun `hidden manual courses stay out of the active library`() {
        val library = buildCourseLibrary(
            pluginCourses = listOf(course("plugin")),
            manualCourses = listOf(course("deleted").copy(hidden = true)),
        )

        assertTrue(library.none { it.course.id == "deleted" })
    }

    @Test
    fun `hidden manual tombstones keep the matching plugin course out`() {
        val library = buildCourseLibrary(
            pluginCourses = listOf(course("deleted")),
            manualCourses = listOf(course("deleted").copy(hidden = true)),
        )

        assertTrue(library.isEmpty())
    }

    @Test
    fun `a manual course wins over a plugin course with the same id`() {
        val library = buildCourseLibrary(
            pluginCourses = listOf(course("same", title = "插件版")),
            manualCourses = listOf(course("same", title = "手动版")),
        )

        assertEquals(1, library.size)
        assertEquals("手动版", library.single().course.title)
        assertEquals(CourseSource.Manual, library.single().source)
    }

    @Test
    fun `the query matches title teacher and location`() {
        val target = course("c", title = "高数", teacher = "张三", location = "东13")

        assertTrue(matchesCourseQuery(target, "高数"))
        assertTrue(matchesCourseQuery(target, "张三"))
        assertTrue(matchesCourseQuery(target, "东13"))
        assertTrue(matchesCourseQuery(target, ""))
        assertTrue(matchesCourseQuery(target, "   "))
        assertFalse(matchesCourseQuery(target, "英语"))
    }

    @Test
    fun `the query ignores case`() {
        val target = course("c", title = "Linear Algebra")

        assertTrue(matchesCourseQuery(target, "linear"))
        assertTrue(matchesCourseQuery(target, "ALGEBRA"))
    }

    @Test
    fun `sorting by weekday orders by day then period`() {
        val entries = buildCourseLibrary(
            emptyList(),
            listOf(
                course("c", dayOfWeek = 3, startNode = 1),
                course("a", dayOfWeek = 1, startNode = 5),
                course("b", dayOfWeek = 1, startNode = 1),
            ),
        )

        assertEquals(listOf("b", "a", "c"), sortCourseLibrary(entries, CourseSortMode.ByWeekday).map { it.course.id })
    }

    @Test
    fun `sorting by title falls back to weekday for equal titles`() {
        val entries = buildCourseLibrary(
            emptyList(),
            listOf(
                course("late", title = "同名", dayOfWeek = 5),
                course("early", title = "同名", dayOfWeek = 2),
                course("first", title = "AAA", dayOfWeek = 7),
            ),
        )

        assertEquals(
            listOf("first", "early", "late"),
            sortCourseLibrary(entries, CourseSortMode.ByTitle).map { it.course.id },
        )
    }

    @Test
    fun `source filtering uses the same origin as the course badge`() {
        val entries = buildCourseLibrary(
            listOf(course("sync"), course("changed")),
            listOf(
                course("manual"),
                course("ai", dayOfWeek = 2).copy(aiRecognized = true),
                course("manual2", dayOfWeek = 3),
                course("changed").copy(aiRecognized = true),
            ),
            ScheduleImportOrigin.Plugin,
        )
        assertEquals(
            listOf(
                CourseDetailSourceKind.PluginImport,
                CourseDetailSourceKind.Manual,
                CourseDetailSourceKind.AiRecognized,
                CourseDetailSourceKind.Manual,
                CourseDetailSourceKind.ManualEdited,
            ),
            entries.map { it.sourceKind },
        )
        val filters = CourseLibraryFilters(sources = setOf(CourseDetailSourceKind.AiRecognized, CourseDetailSourceKind.ManualEdited))
        assertEquals(listOf("ai", "changed"), entries.filter(filters::matches).map { it.course.id })
        assertEquals(
            CourseDetailSourceKind.ExternalImport,
            buildCourseLibrary(listOf(course("ext")), emptyList(), ScheduleImportOrigin.External).single().sourceKind,
        )
        assertEquals(
            CourseDetailSourceKind.GenericImport,
            buildCourseLibrary(listOf(course("import")), emptyList()).single().sourceKind,
        )
    }

    @Test
    fun `combined filters select individual entries before same name cards are folded`() {
        val entries = buildCourseLibrary(
            emptyList(),
            listOf(
                course("manual", "高数"),
                course("mon", "高数").copy(aiRecognized = true),
                course("wed", "高数", dayOfWeek = 3).copy(aiRecognized = true),
                course("sun", "高数", dayOfWeek = 7).copy(aiRecognized = true),
                course("english", "英语").copy(aiRecognized = true),
            ),
        )
        val filters = CourseLibraryFilters(
            weekdays = setOf(1, 7),
            titles = setOf("高数"),
            sources = setOf(CourseDetailSourceKind.AiRecognized),
        )
        val group = groupCourseLibrary(entries.filter(filters::matches)).single()
        assertEquals(listOf("mon", "sun"), group.entries.map { it.course.id })
        assertEquals(listOf(1, 7), group.variants.map { it.time.dayOfWeek })
        assertEquals(entries, entries.filter(CourseLibraryFilters()::matches))
        assertFalse(filters.copy(weekdays = setOf(4)).let { entries.any(it::matches) })
    }

    @Test
    fun `name choices include distinct week titles and match exactly`() {
        val physics = course("lab", " 物理 ").copy(
            weeks = listOf(1, 2, 3),
            weekTitles = mapOf(2 to "实验", 3 to "实验", 4 to "停开"),
        )
        val entries = buildCourseLibrary(emptyList(), listOf(physics, course("other", "实验课")))
        assertEquals(setOf("物理", "实验"), entries.first().titles)
        val filters = CourseLibraryFilters(titles = setOf("实验"))
        assertEquals(listOf(physics), entries.filter(filters::matches).map { it.course })
        assertEquals(entries, entries.filter(filters.copy(titles = setOf("物理", "实验课"))::matches))
    }

    @Test
    fun `grouping follows the timetable column order`() {
        val entries = buildCourseLibrary(
            emptyList(),
            listOf(course("mon", dayOfWeek = 1), course("sun", dayOfWeek = 7)),
        )

        // Course-library weekday ordering follows the timetable's display start.
        assertEquals(
            listOf(7, 1),
            groupCourseLibraryByWeekday(entries, listOf(7, 1, 2, 3, 4, 5, 6)).map { it.first },
        )
        assertEquals(
            listOf(1, 7),
            groupCourseLibraryByWeekday(entries, listOf(1, 2, 3, 4, 5, 6, 7)).map { it.first },
        )
    }

    @Test
    fun `a day hidden from the timetable still shows its courses at the end`() {
        val entries = buildCourseLibrary(emptyList(), listOf(course("sat", dayOfWeek = 6)))

        assertEquals(listOf(6), groupCourseLibraryByWeekday(entries, listOf(1, 2, 3, 4, 5)).map { it.first })
    }

    @Test
    fun `a course without overrides stays a single arrangement`() {
        val group = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(course("a", "高数", location = "A101")))).single()

        assertFalse(group.hasVariants)
        assertEquals(emptySet<VariantField>(), group.variants.single().changed)
    }

    @Test
    fun `per-week location and teacher overrides split a course into variants`() {
        val math = course("m", "高数", location = "A101", teacher = "王老师").copy(
            weeks = (1..8).toList(),
            weekLocations = mapOf(3 to "B202", 4 to "B202"),
            weekTeachers = mapOf(4 to "李老师"),
        )
        val variants = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(math))).map { it.variants.single() }

        assertEquals(listOf(listOf(1, 2, 5, 6, 7, 8), listOf(3), listOf(4)), variants.map { it.weeks })
        assertEquals(listOf(emptySet(), setOf(VariantField.Location), setOf(VariantField.Location, VariantField.Teacher)), variants.map { it.changed })
        assertEquals("李老师", variants[2].teacher)
    }

    @Test
    fun `same-name courses at different periods share one card`() {
        val entries = buildCourseLibrary(
            emptyList(),
            listOf(course("mon", "高数", dayOfWeek = 1), course("eng", "英语"), course("thu", "高数", dayOfWeek = 4)),
        )
        val groups = groupCourseLibrary(entries)

        assertEquals(listOf("高数", "英语"), groups.map { it.main.course.title })
        assertEquals(listOf("mon", "thu"), groups[0].entries.map { it.course.id })
        assertEquals(listOf(emptySet(), setOf(VariantField.Time)), groups[0].variants.map { it.changed })
    }

    @Test
    fun `a course without listed weeks keeps a remaining-weeks variant`() {
        val math = course("m", "高数", location = "A101").copy(weekLocations = mapOf(5 to "B202"))
        val variants = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(math))).map { it.variants.single() }

        assertEquals(listOf(emptyList<Int>(), listOf(5)), variants.map { it.weeks })
        assertEquals("B202", variants[1].location)
    }

    @Test fun `duplicate imports tombstones and manual edits preserve the first visible entry and restore state`() {
        val hidden = course("a").copy(hidden = true)
        val entries = buildCourseLibrary(
            listOf(hidden, course("a"), course("b"), course("b", "second"), course("c"), course("d")),
            listOf(course("c", "edited"), course("c", "again"), course("d").copy(purged = true), hidden, course("a", "new")),
        )
        assertEquals(listOf("b", "edited", "new"), entries.map { it.course.title })
        assertEquals(listOf(false, true, false), entries.map { it.restorable })
    }

    @Test fun `main arrangement counts original slots and breaks ties by unedited source before weekday`() {
        val early = course("manual", "Math", dayOfWeek = 1, location = "A")
        val late = course("plugin", "Math", dayOfWeek = 4, location = "B")
        val edit = early.copy(id = "renamed", variantOf = "Math")
        val entries = buildCourseLibrary(listOf(early, late), listOf(early, edit))
        val groups = groupCourseLibrary(entries)
        assertEquals("B", groups.single { !it.isVariant }.main.course.location)
        val renamed = listOf(early.copy(variantOf = "Other"), late.copy(variantOf = " Math "))
        assertEquals("B", groupCourseLibrary(buildCourseLibrary(emptyList(), renamed)).single { !it.isVariant }.main.course.location)
        val visible = filterCourseCards(groups, CourseLibraryFilters(), "A", emptySet(), true, setOf("renamed"))
        assertEquals(listOf(edit), visible.single().editTarget.courses)
    }

    @Test fun `only the remaining slot is editable and its time is no longer a change`() {
        val first = course("a", "Algebra", dayOfWeek = 1)
        val second = course("b", "Algebra", dayOfWeek = 3).copy(weeks = listOf(4, 3, 4))
        val catalog = prepareCourseCatalog(buildCourseLibrary(emptyList(), listOf(first, second)),
            CourseSortMode.ByWeekday, listOf(1, 2, 3, 4, 5))
        val visible = filterCourseCards(catalog, CourseLibraryFilters(weekdays = setOf(3)), "", emptySet(), false, emptySet()).single()
        assertTrue(visible.editTarget.separateSlot)
        assertEquals(listOf(second), visible.editTarget.courses)
        assertEquals(listOf(3, 4), visible.variants.single().weeks)
        assertTrue(visible.variants.single().changed.isEmpty())
        assertEquals(listOf(first, second), catalog.single().editTarget.courses)
    }

    @Test fun `hiding the first slot keeps the remaining courses in timetable order`() {
        val entries = buildCourseLibrary(emptyList(), listOf(
            course("m1", "Math", dayOfWeek = 1), course("p", "Physics", dayOfWeek = 2), course("m2", "Math", dayOfWeek = 3),
        ))
        val catalog = prepareCourseCatalog(entries, CourseSortMode.ByWeekday, (1..7).toList())
        val visible = filterCourseCards(catalog, CourseLibraryFilters(weekdays = setOf(2, 3)), "", emptySet(), false, emptySet())
        assertEquals(listOf("p", "m2"), visible.map { it.main.course.id })
    }

    @Test fun `event order follows next date then start time and keeps past events newest first`() {
        val today = java.time.LocalDate.of(2026, 10, 5)
        val recurring = event("weekly").copy(repeatWeekly = true, repeatUntil = "2026-10-09")
        val expired = recurring.copy(id = "ended", repeatUntil = "2026-10-02")
        val picked = event("picked").copy(weekDates = listOf("2026-09-25", "2026-10-08"))
        val early = event("early").copy(date = "2026-10-09", startTime = "08:00")
        val recent = event("recent").copy(date = "2026-10-01")
        val ordered = chronologicalLibraryEvents(listOf(expired, recurring, recent, picked, early), today)
        assertEquals(listOf(picked, early, recurring, recent, expired), ordered)
    }

    @Test
    fun `the query reaches per-week locations`() {
        val math = course("m", "高数", location = "A101").copy(weeks = listOf(1, 2), weekLocations = mapOf(2 to "实验楼"))

        assertTrue(matchesCourseQuery(math, "实验楼"))
    }
}
