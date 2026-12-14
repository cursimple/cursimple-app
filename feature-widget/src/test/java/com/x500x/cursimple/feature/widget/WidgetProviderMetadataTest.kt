package com.x500x.cursimple.feature.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.text.Collator
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class WidgetProviderMetadataTest {
    @Test
    fun `Huawei and Honor refresh actions reach standard providers even with vendor copies disabled`() {
        val receivers = manifest().getElementsByTagName("receiver")
        val providers = (0 until receivers.length).map { receivers.item(it) as Element }
            .filter { receiver ->
                val metadata = receiver.getElementsByTagName("meta-data")
                (0 until metadata.length).any { (metadata.item(it) as Element).androidAttribute("name") == "android.appwidget.provider" }
            }
        assertTrue(providers.any { it.androidAttribute("name") == ".CourseCapsuleWidgetReceiver" })
        providers.forEach { provider ->
            val actions = provider.getElementsByTagName("action")
            val names = (0 until actions.length).map { (actions.item(it) as Element).androidAttribute("name") }
            assertTrue(provider.androidAttribute("name"), names.containsAll(listOf(HUAWEI_WIDGET_UPDATE, HONOR_WIDGET_UPDATE)))
        }
    }

    @Test
    fun `vendor updates ignore unrelated placements and render each requested instance once`() {
        val installed = intArrayOf(28, 35)
        fun targets(ids: IntArray? = null, single: Int = 0) = widgetUpdateTargets(installed, ids, single).toList()
        assertEquals(listOf(28, 35), targets())
        assertEquals(listOf(35), targets(single = 35))
        assertEquals(listOf(28), targets(intArrayOf(99, 28, 28)))
        assertEquals(emptyList<Int>(), targets(intArrayOf()))
        assertEquals(emptyList<Int>(), targets(single = 99))
        assertTrue(widgetUpdateTargets(intArrayOf(), intArrayOf(28), 0).isEmpty())
    }

    @Test
    fun `daily schedule defaults to four columns and three rows`() {
        val provider = providerXml("schedule_widget_info.xml")

        assertEquals("4", provider.androidAttribute("targetCellWidth"))
        assertEquals("3", provider.androidAttribute("targetCellHeight"))
        assertEquals("250dp", provider.androidAttribute("minWidth"))
        assertEquals("180dp", provider.androidAttribute("minHeight"))
        assertEquals("110dp", provider.androidAttribute("minResizeWidth"))
        assertEquals("120dp", provider.androidAttribute("minResizeHeight"))
    }

    @Test
    fun `course calendar defaults to five rows with a readable minimum grid`() {
        val provider = providerXml("calendar_widget_info.xml")

        assertEquals("4", provider.androidAttribute("targetCellWidth"))
        assertEquals("5", provider.androidAttribute("targetCellHeight"))
        assertEquals("320dp", provider.androidAttribute("minHeight"))
        assertEquals("230dp", provider.androidAttribute("minResizeWidth"))
        assertEquals("232dp", provider.androidAttribute("minResizeHeight"))
    }

    @Test
    fun `next course and reminder providers span a full home row too`() {
        val next = providerXml("next_course_widget_info.xml")
        assertEquals("4", next.androidAttribute("targetCellWidth"))
        // Default two-row height preserves both title/status and time/location.
        assertEquals("2", next.androidAttribute("targetCellHeight"))
        assertEquals("110dp", next.androidAttribute("minHeight"))
        assertEquals("180dp", next.androidAttribute("minWidth"))

        val reminder = providerXml("reminder_widget_info.xml")
        assertEquals("4", reminder.androidAttribute("targetCellWidth"))
        assertEquals("2", reminder.androidAttribute("targetCellHeight"))
        assertEquals("180dp", reminder.androidAttribute("minWidth"))
    }

    @Test
    fun `previews are bitmaps so vendor pickers can render them`() {
        // Use bitmap previews because some launchers reject vector previewImage resources.
        listOf("today", "next", "reminder", "calendar").forEach { id ->
            assertTrue(
                "widget_preview_$id 必须是位图",
                sequenceOf("webp", "png")
                    .flatMap { extension -> resCandidates("drawable-nodpi/widget_preview_$id.$extension") }
                    .any(Files::isRegularFile),
            )
            assertFalse(
                "widget_preview_$id 不能再有矢量版本",
                resCandidates("drawable/widget_preview_$id.xml").any(Files::isRegularFile),
            )
        }
    }

    @Test
    fun `component widgets ship disabled and system widgets ship enabled`() {
        val path = sequenceOf(
            Paths.get(System.getProperty("user.dir")).resolve("src/main/AndroidManifest.xml"),
            Paths.get(System.getProperty("user.dir")).resolve("feature-widget/src/main/AndroidManifest.xml"),
        ).first(Files::isRegularFile)
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(path.toFile())
        val receivers = doc.getElementsByTagName("receiver")
        val enabled = (0 until receivers.length).map { receivers.item(it) as Element }
            .associate { it.androidAttribute("name") to (it.androidAttribute("enabled") != "false") }
        // Component task providers stay hidden without an installed enabled extension.
        assertFalse(enabled.getValue(".PendingTaskWidgetReceiver"))
        assertFalse(enabled.getValue(".PendingTaskWidgetReceiverMIUI"))
        // Slots appear only once a component widget is assigned to them.
        (0 until ComponentWidgetSlots.COUNT).forEach { slot ->
            assertFalse(enabled.getValue(".ComponentWidgetSlot${slot}Receiver"))
            assertFalse(enabled.getValue(".ComponentWidgetSlot${slot}ReceiverMIUI"))
        }
        // Course calendars depend only on app-owned timetable and event data.
        assertTrue(enabled.getValue(".CalendarWidgetReceiver"))
        assertTrue(enabled.getValue(".ScheduleGlanceWidgetReceiver"))
    }

    @Test
    fun `component slots ship no host placeholder or chooser`() {
        val slot = providerXml("component_widget_slot_info.xml")
        assertEquals("", slot.androidAttribute("configure"))
        assertEquals("", slot.androidAttribute("previewImage"))
        assertEquals("", slot.androidAttribute("previewLayout"))
        assertEquals("hide_from_picker", providerXml("tasks_widget_info.xml").androidAttribute("widgetFeatures"))
    }

    @Test
    fun `component widgets list after the built-in ones in every picker language`() {
        // Launchers order an app's widgets by label with the system collator.
        val builtIns = listOf("widget_label_today", "widget_label_next", "widget_label_reminder",
            "widget_label_calendar", "widget_label_memo")
        listOf("values" to Locale.SIMPLIFIED_CHINESE, "values-zh-rTW" to Locale.TRADITIONAL_CHINESE,
            "values-en" to Locale.ENGLISH).forEach { (dir, locale) ->
            val strings = strings(dir)
            val slot = strings.getValue("component_widget_slot_label")
            val collator = Collator.getInstance(locale)
            builtIns.map(strings::getValue).forEach { label ->
                assertTrue("$dir：「$slot」会排在「$label」前面", collator.compare(slot, label) > 0)
            }
        }
    }

    @Test
    fun `component slots carry the same picker subtitle as built-in widgets`() {
        val receivers = manifest().getElementsByTagName("receiver")
        val miui = (0 until receivers.length).map { receivers.item(it) as Element }
            .associateBy { it.androidAttribute("name") }
        (0 until ComponentWidgetSlots.COUNT).forEach { slot ->
            val metas = miui.getValue(".ComponentWidgetSlot${slot}ReceiverMIUI").getElementsByTagName("meta-data")
            val description = (0 until metas.length).map { metas.item(it) as Element }
                .firstOrNull { it.androidAttribute("name") == "vivo.widget.description" }
            assertEquals("slot $slot", "@string/component_widget_slot_description", description?.androidAttribute("resource"))
        }
    }

    private fun manifest() = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(sequenceOf(
            Paths.get(System.getProperty("user.dir")).resolve("src/main/AndroidManifest.xml"),
            Paths.get(System.getProperty("user.dir")).resolve("feature-widget/src/main/AndroidManifest.xml"),
        ).first(Files::isRegularFile).toFile())

    private fun strings(dir: String): Map<String, String> {
        val file = resCandidates("$dir/strings.xml").first(Files::isRegularFile).toFile()
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate { it.getAttribute("name") to it.textContent }
    }

    private fun resCandidates(relative: String): Sequence<Path> {
        val userDir = Paths.get(System.getProperty("user.dir"))
        return sequenceOf(
            userDir.resolve("src/main/res").resolve(relative),
            userDir.resolve("feature-widget/src/main/res").resolve(relative),
        )
    }

    private fun providerXml(fileName: String): Element {
        val path = widgetXmlCandidates(fileName).firstOrNull(Files::isRegularFile)
            ?: error("Cannot find widget metadata XML: $fileName")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        return factory.newDocumentBuilder().parse(path.toFile()).documentElement
    }

    private fun widgetXmlCandidates(fileName: String): Sequence<Path> {
        val userDir = Paths.get(System.getProperty("user.dir"))
        return sequenceOf(
            userDir.resolve("src/main/res/xml").resolve(fileName),
            userDir.resolve("feature-widget/src/main/res/xml").resolve(fileName),
        )
    }

    private fun Element.androidAttribute(name: String): String =
        getAttributeNS(ANDROID_NAMESPACE, name)

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
