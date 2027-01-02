package com.x500x.cursimple.feature.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.theme.AccentColors
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import com.x500x.cursimple.core.kernel.model.CourseEndWarning
import kotlin.math.max
import kotlin.math.min

internal data class CalendarRenderLabels(
    val weekdays: List<String>,
    val holidayTag: String,
    val makeUpTag: String,
    val legendClass: String,
    val legendExam: String,
    val legendEvent: String,
    val emptyMessage: String?,
)

/**
 * Render spanning cells into a bitmap for consistent RemoteViews geometry; transparent click
 * cells share its dimensions.
 */
internal object CalendarWidgetRenderer {
    /** Month cell vertical anchors: holiday tag, date number, and event dots stack top to bottom. */
    internal const val MONTH_TAG_CENTER = 0.16f
    internal const val MONTH_DATE_CENTER = 0.46f
    internal const val MONTH_DOT_CENTER = 0.8f

    /** Week header height in dp; gutter width follows [weekGutterDp]. */
    const val WEEK_HEADER_DP = 32f
    private const val GUTTER_MIN_DP = 16f
    private const val GUTTER_MAX_DP = 38f
    private const val GUTTER_LABEL_DP = 8.5f
    private const val GUTTER_LABEL_MIN_DP = 6.5f
    private const val GUTTER_TIME_DP = 7f

    /** Bound label gutter by [GUTTER_MAX_DP] and align click geometry to it. */
    fun weekGutterDp(week: CalendarWeekData): Float {
        val paint = textPaint(GUTTER_LABEL_DP, TEXT_SECONDARY, bold = false)
        val widest = week.rows.maxOfOrNull { paint.measureText(it.label) } ?: 0f
        return (widest + 5f).coerceIn(GUTTER_MIN_DP, GUTTER_MAX_DP)
    }

    const val MONTH_HEADER_DP = 18f
    const val MONTH_LEGEND_DP = 18f

    private const val MAX_BITMAP_EDGE = 1200

    private const val TEXT_PRIMARY = 0xFF20242A.toInt()
    private const val TEXT_SECONDARY = 0xFF66707F.toInt()
    private const val GRID_LINE = 0x1A20242A
    internal const val EXAM_RED = 0xFFD64545.toInt()
    internal const val EVENT_ORANGE = 0xFFE08A2E.toInt()
    private const val INACTIVE_CONTAINER = 0xFFE6EAE7.toInt()
    private const val INACTIVE_ON = 0xFF8E988F.toInt()

    private val COURSE_PALETTE = listOf(
        0xFFDDEBFA.toInt() to 0xFF2C5587.toInt(),
        0xFFDCEFD7.toInt() to 0xFF325E2A.toInt(),
        0xFFFBE0E4.toInt() to 0xFF872E48.toInt(),
        0xFFE5DEF6.toInt() to 0xFF4F388B.toInt(),
        0xFFFBEFCE.toInt() to 0xFF7E5B14.toInt(),
        0xFFD5EBE6.toInt() to 0xFF1F5C50.toInt(),
        0xFFFBE0CB.toInt() to 0xFF8C4A1F.toInt(),
    )

    internal fun coursePalette(seed: String): Pair<Int, Int> = COURSE_PALETTE[seed.hashCode().mod(COURSE_PALETTE.size)]

    fun render(
        data: CalendarWidgetData,
        widthDp: Float,
        heightDp: Float,
        density: Float,
        labels: CalendarRenderLabels,
        isDark: Boolean = false,
    ): Bitmap {
        val rawW = max(1f, widthDp * density)
        val rawH = max(1f, heightDp * density)
        val shrink = min(1f, MAX_BITMAP_EDGE / max(rawW, rawH))
        val bitmap = Bitmap.createBitmap((rawW * shrink).toInt().coerceAtLeast(1), (rawH * shrink).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val px = density * shrink
        val accent = accentOf(data.widgetTheme)
        val accentText = widgetAccentTextColor(data.widgetTheme, isDark)
        when {
            data.week != null -> drawWeek(canvas, data.week, px, accent, accentText, labels, isDark)
            data.month != null -> drawMonth(canvas, data.month, px, accent, accentText, labels, isDark)
        }
        return bitmap
    }

    private fun accentOf(theme: WidgetThemePreferences): Int =
        if (theme.themeAccent == ThemeAccent.Custom) theme.customColorArgb else AccentColors.presetPrimary(theme.themeAccent)

    /** Paints for one week bitmap. Text size is reset before each block because one-line titles shrink it. */
    private class WeekPaints(
        val fill: Paint,
        val stroke: Paint,
        val title: TextPaint,
        val titleSize: Float,
        val location: TextPaint,
        val rowLabel: TextPaint,
        val rowTime: TextPaint,
        val bounds: RectF,
        val inset: RectF,
        val gridLine: Paint,
    )

    private fun weekPaints(px: Float): WeekPaints {
        val title = textPaint(9.5f * px, TEXT_PRIMARY, bold = true)
        return WeekPaints(
            fill = Paint(Paint.ANTI_ALIAS_FLAG),
            stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE },
            title = title,
            titleSize = title.textSize,
            location = textPaint(8.5f * px, TEXT_PRIMARY, bold = false),
            rowLabel = textPaint(GUTTER_LABEL_DP * px, TEXT_SECONDARY, bold = false),
            rowTime = textPaint(GUTTER_TIME_DP * px, TEXT_SECONDARY, bold = false).apply { textAlign = Paint.Align.CENTER },
            bounds = RectF(),
            inset = RectF(),
            gridLine = Paint(),
        )
    }

    private fun drawWeek(canvas: Canvas, week: CalendarWeekData, px: Float, accent: Int, accentText: Int, labels: CalendarRenderLabels, isDark: Boolean) {
        val textPrimary = if (isDark) 0xFFE6E1E5.toInt() else TEXT_PRIMARY
        val textSecondary = if (isDark) 0xFFCAC4D0.toInt() else TEXT_SECONDARY
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val gutter = weekGutterDp(week) * px
        val header = WEEK_HEADER_DP * px
        val columns = week.days.size.coerceAtLeast(1)
        val colW = (w - gutter) / columns
        val rowCount = week.rows.size.coerceAtLeast(1)
        val rowH = (h - header) / rowCount
        val paints = weekPaints(px)
        val fill = paints.fill
        val bounds = paints.bounds

        week.days.forEachIndexed { index, day ->
            if (!day.isToday) return@forEachIndexed
            fill.color = withAlpha(accent, 0x1F)
            bounds.set(gutter + index * colW + 1 * px, 0f, gutter + (index + 1) * colW - 1 * px, h)
            canvas.drawRoundRect(bounds, 8 * px, 8 * px, fill)
        }

        week.currentRows.filter { it in week.rows.indices }.forEach { index ->
            fill.color = withAlpha(accent, 0x1F)
            val top = header + index * rowH
            bounds.set(0f, top + px, w, top + rowH - px)
            canvas.drawRoundRect(bounds, 8 * px, 8 * px, fill)
        }

        val line = paints.gridLine
        line.color = if (isDark) 0x33FFFFFF else GRID_LINE
        line.strokeWidth = max(1f, 0.6f * px)
        week.rows.forEachIndexed { index, row ->
            val top = header + index * rowH
            if (index > 0) canvas.drawLine(gutter, top, w, top, line)
            bounds.set(0f, top, gutter, top + rowH)
            val active = index in week.currentRows
            drawRowLabel(canvas, row, bounds, px, if (active) accentText else textSecondary, active, paints)
        }

        val weekdayPaint = textPaint(9f * px, textSecondary, bold = false).apply { textAlign = Paint.Align.CENTER }
        val datePaint = textPaint(12f * px, textPrimary, bold = true).apply { textAlign = Paint.Align.CENTER }
        val tagPaint = textPaint(7.5f * px, EXAM_RED, bold = true).apply { textAlign = Paint.Align.CENTER }
        week.days.forEachIndexed { index, day ->
            val left = gutter + index * colW
            val cx = left + colW / 2f
            if (day.isToday) {
                fill.color = accent
                val pillW = min(colW - 4 * px, 30 * px)
                bounds.set(cx - pillW / 2, 2 * px, cx + pillW / 2, header - 3 * px)
                canvas.drawRoundRect(bounds, 9 * px, 9 * px, fill)
            }
            val onAccent = day.isToday
            weekdayPaint.color = if (onAccent) 0xE6FFFFFF.toInt() else textSecondary
            datePaint.color = if (onAccent) 0xFFFFFFFF.toInt() else if (day.onHoliday) INACTIVE_ON else textPrimary
            canvas.drawText(labels.weekdays.getOrElse(day.date.dayOfWeek.value - 1) { "" }, cx, 12.5f * px, weekdayPaint)
            canvas.drawText(day.date.dayOfMonth.toString(), cx, 26f * px, datePaint)
            val tag = when {
                day.onHoliday -> labels.holidayTag
                day.makeUpWorkday -> labels.makeUpTag
                else -> null
            }
            if (tag != null) {
                tagPaint.color = if (onAccent) 0xFFFFFFFF.toInt() else if (day.onHoliday) EXAM_RED else accentText
                canvas.drawText(tag, left + colW - 6 * px, 9.5f * px, tagPaint)
            }
            if (day.eventCount > 0) {
                fill.color = if (onAccent) 0xFFFFFFFF.toInt() else EVENT_ORANGE
                canvas.drawCircle(left + 6 * px, 6 * px, 2f * px, fill)
            }
        }

        val gap = 1.5f * px
        week.blocks.forEachIndexed { index, blocks ->
            val colLeft = gutter + index * colW
            blocks.forEach { block ->
                val span = week.rowSpanOf(block) ?: return@forEach
                val laneW = colW / block.laneCount
                bounds.set(
                    colLeft + block.lane * laneW + gap,
                    header + span.first * rowH + gap,
                    colLeft + (block.lane + 1) * laneW - gap,
                    header + (span.last + 1) * rowH - gap,
                )
                if (bounds.height() <= 0f || bounds.width() <= 0f) return@forEach
                drawCourseBlock(canvas, bounds, block, px, paints)
                if (!block.inactive) drawEndWarningBadge(canvas, bounds, block.endWarning, px, paints)
                // Opaque course cards cover the bands; outline the intersection so it stays visible.
                if (week.days[index].isToday && !block.inactive && week.currentRows.any { it in span }) {
                    val stroke = paints.stroke
                    stroke.strokeWidth = 1.6f * px
                    stroke.color = accentText
                    // Keep the red exam border visible inside the active-course outline.
                    val inset = if (block.isExam) -0.4f * px else stroke.strokeWidth / 2f
                    val outline = paints.inset
                    outline.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
                    canvas.drawRoundRect(outline, 6 * px, 6 * px, stroke)
                }
            }
        }

        if (week.blocks.all { it.isEmpty() } && !labels.emptyMessage.isNullOrBlank()) {
            val paint = textPaint(11f * px, textSecondary, bold = true).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(labels.emptyMessage, gutter + (w - gutter) / 2f, centerBaseline(header, h - header, paint), paint)
        }
    }

    /**
     * Wrap labels before shrinking to [GUTTER_LABEL_MIN_DP]; add start time only if height
     * permits.
     */
    private fun drawRowLabel(canvas: Canvas, row: CalendarRow, cell: RectF, px: Float, color: Int, active: Boolean, paints: WeekPaints) {
        val width = (cell.width() - 3f * px).toInt()
        if (width <= 2 || cell.height() <= 2f) return
        val face = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        var size = GUTTER_LABEL_DP
        val paint = paints.rowLabel.apply {
            textSize = size * px
            this.color = color
            typeface = face
        }
        var layout = centeredLayout(row.label, paint, width, maxLinesFor(cell.height(), paint).coerceAtLeast(1))
        while (layout.isTruncated() && size > GUTTER_LABEL_MIN_DP) {
            size = (size - 0.5f).coerceAtLeast(GUTTER_LABEL_MIN_DP)
            paint.textSize = size * px
            layout = centeredLayout(row.label, paint, width, maxLinesFor(cell.height(), paint).coerceAtLeast(1))
        }
        val timePaint = paints.rowTime.apply {
            this.color = withAlpha(color, 0xB3)
            typeface = face
        }
        val showTime = row.startTime.isNotBlank() &&
            cell.height() - layout.height >= timePaint.fontSpacing + 2f * px &&
            timePaint.measureText(row.startTime) <= width
        val total = layout.height + if (showTime) timePaint.fontSpacing else 0f
        canvas.save()
        canvas.clipRect(cell)
        canvas.translate(cell.left + (cell.width() - width) / 2f, cell.top + (cell.height() - total) / 2f)
        layout.draw(canvas)
        if (showTime) {
            canvas.drawText(row.startTime, width / 2f, layout.height - timePaint.ascent(), timePaint)
        }
        canvas.restore()
    }

    private fun centeredLayout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    private fun StaticLayout.isTruncated(): Boolean = lineCount > 0 && getEllipsisCount(lineCount - 1) > 0

    private fun drawCourseBlock(
        canvas: Canvas,
        rect: RectF,
        block: CalendarCourseBlock,
        px: Float,
        paints: WeekPaints,
    ) {
        val (container, onContainer) = when {
            block.inactive -> INACTIVE_CONTAINER to INACTIVE_ON
            else -> coursePalette(block.colorSeed)
        }
        val fill = paints.fill
        fill.color = container
        val radius = 6f * px
        canvas.drawRoundRect(rect, radius, radius, fill)
        if (block.isExam && !block.inactive) {
            val stroke = paints.stroke
            stroke.strokeWidth = 1.4f * px
            stroke.color = EXAM_RED
            val inset = stroke.strokeWidth / 2
            val border = paints.inset
            border.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            canvas.drawRoundRect(border, radius, radius, stroke)
        }
        if (!block.inactive) {
            drawEndWarningGlow(canvas, rect, block.endWarning, radius, px, paints)
        }
        val pad = 3f * px
        // Keep the corner badge clear of the title text.
        val badgeReserve = if (!block.inactive && block.endWarning != CourseEndWarning.None) 6f * px else 0f
        val textW = (rect.width() - pad * 2 - badgeReserve).toInt()
        val availH = rect.height() - pad * 2
        if (textW <= 4) return
        val titlePaint = paints.title
        titlePaint.color = onContainer
        titlePaint.textSize = paints.titleSize
        // Very narrow overlap lanes remain colored and tappable without stacking fragments of text.
        if (block.laneCount > 1 && textW < titlePaint.textSize * 2f) return
        val titleLines = if (availH <= 4) 0 else maxLinesFor(availH, titlePaint).coerceAtMost(4)
        canvas.save()
        canvas.clipRect(rect.left, rect.top, rect.right - badgeReserve, rect.bottom)
        if (titleLines <= 1) {
            // Fit one line without cutting through the last glyph.
            titlePaint.textSize = min(titlePaint.textSize, max(6f * px, rect.height() * 0.72f))
            val title = TextUtils.ellipsize(block.title, titlePaint, textW.toFloat(), TextUtils.TruncateAt.END)
            val baseline = centerBaseline(rect.top, rect.height(), titlePaint)
            canvas.drawText(title.toString(), rect.left + pad, baseline, titlePaint)
            canvas.restore()
            return
        }
        val title = staticLayout(block.title, titlePaint, textW, titleLines)
        canvas.translate(rect.left + pad, rect.top + pad)
        title.draw(canvas)
        val used = title.height.toFloat()
        val location = block.location.trim()
        if (location.isNotEmpty()) {
            val locPaint = paints.location
            locPaint.color = withAlpha(onContainer, 0xCC)
            val lines = maxLinesFor(availH - used - 1.5f * px, locPaint).coerceAtMost(2)
            if (lines > 0) {
                canvas.translate(0f, used + 1.5f * px)
                staticLayout("@$location", locPaint, textW, lines).draw(canvas)
            }
        }
        canvas.restore()
    }

    private fun endWarningColor(warning: CourseEndWarning): Int? = when (warning) {
        CourseEndWarning.NearEnd -> 0xFFC98A12.toInt()
        CourseEndWarning.FinalWeek -> 0xFFD93B4B.toInt()
        CourseEndWarning.None -> null
    }

    /** Soft glow ring inside the block edge, same hue as the corner badge. */
    private fun drawEndWarningGlow(canvas: Canvas, rect: RectF, warning: CourseEndWarning, radius: Float, px: Float, paints: WeekPaints) {
        val color = endWarningColor(warning) ?: return
        val final = warning == CourseEndWarning.FinalWeek
        val outer = (if (final) 3.2f else 2.4f) * px
        val core = (if (final) 1.2f else 0.9f) * px
        val ring = paints.stroke
        ring.strokeWidth = outer
        ring.color = withAlpha(color, if (final) 0x2A else 0x22)
        val a = outer / 2f
        val band = paints.inset
        band.set(rect.left + a, rect.top + a, rect.right - a, rect.bottom - a)
        canvas.drawRoundRect(band, radius, radius, ring)
        ring.strokeWidth = core
        ring.color = withAlpha(color, 0x8C)
        val b = core / 2f
        band.set(rect.left + b, rect.top + b, rect.right - b, rect.bottom - b)
        canvas.drawRoundRect(band, radius, radius, ring)
    }

    /** Small top-right marker that stays clear of the course title. */
    private fun drawEndWarningBadge(canvas: Canvas, rect: RectF, warning: CourseEndWarning, px: Float, paints: WeekPaints) {
        val color = endWarningColor(warning) ?: return
        val radius = 3.2f * px
        val cx = rect.right - 5.5f * px
        val cy = rect.top + 5.5f * px
        val fill = paints.fill
        fill.color = withAlpha(color, 0xE6)
        canvas.drawCircle(cx, cy, radius, fill)
    }

    private fun drawMonth(canvas: Canvas, month: CalendarMonthData, px: Float, accent: Int, accentText: Int, labels: CalendarRenderLabels, isDark: Boolean) {
        val textPrimary = if (isDark) 0xFFE6E1E5.toInt() else TEXT_PRIMARY
        val textSecondary = if (isDark) 0xFFCAC4D0.toInt() else TEXT_SECONDARY
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val top = MONTH_HEADER_DP * px
        val bottom = MONTH_LEGEND_DP * px
        val colW = w / 7f
        val rows = month.rows.coerceAtLeast(1)
        val rowH = (h - top - bottom) / rows
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        val weekdayPaint = textPaint(9f * px, textSecondary, bold = false).apply { textAlign = Paint.Align.CENTER }
        for (i in 0 until 7) {
            canvas.drawText(labels.weekdays.getOrElse(i) { "" }, colW * i + colW / 2f, centerBaseline(0f, top, weekdayPaint), weekdayPaint)
        }

        val datePaint = textPaint(min(12.5f * px, rowH * 0.4f), textPrimary, bold = true).apply { textAlign = Paint.Align.CENTER }
        val tagPaint = textPaint(min(7.5f * px, rowH * 0.2f), EXAM_RED, bold = true).apply { textAlign = Paint.Align.CENTER }
        val dotR = min(2.1f * px, rowH * 0.07f)
        val dots = IntArray(3)
        month.days.forEachIndexed { index, day ->
            val row = index / 7
            val col = index % 7
            val left = col * colW
            val cellTop = top + row * rowH
            val cx = left + colW / 2f
            val inMonth = month.inMonth(day)
            val numberCenterY = cellTop + rowH * MONTH_DATE_CENTER
            if (day.isToday) {
                fill.color = accent
                val r = min(min(colW, rowH) * 0.34f, 13f * px)
                canvas.drawCircle(cx, numberCenterY, r, fill)
            }
            datePaint.color = when {
                day.isToday -> 0xFFFFFFFF.toInt()
                !inMonth -> withAlpha(textSecondary, 0x66)
                day.onHoliday -> EXAM_RED
                else -> textPrimary
            }
            val baseline = numberCenterY - (datePaint.descent() + datePaint.ascent()) / 2f
            canvas.drawText(day.date.dayOfMonth.toString(), cx, baseline, datePaint)

            val tag = when {
                day.onHoliday -> labels.holidayTag
                day.makeUpWorkday -> labels.makeUpTag
                else -> null
            }
            if (tag != null && inMonth) {
                tagPaint.color = if (day.onHoliday) EXAM_RED else accentText
                val tagBaseline = cellTop + rowH * MONTH_TAG_CENTER - (tagPaint.descent() + tagPaint.ascent()) / 2f
                canvas.drawText(tag, cx, tagBaseline, tagPaint)
            }

            var count = 0
            if (!day.onHoliday && day.courses.any { it.category != com.x500x.cursimple.core.kernel.model.CourseCategory.Exam }) dots[count++] = accent
            if (day.hasExam) dots[count++] = EXAM_RED
            if (day.eventCount > 0) dots[count++] = EVENT_ORANGE
            if (count > 0) {
                val spacing = dotR * 2.8f
                val startX = cx - spacing * (count - 1) / 2f
                val dotY = cellTop + rowH * MONTH_DOT_CENTER
                for (i in 0 until count) {
                    fill.color = if (inMonth) dots[i] else withAlpha(dots[i], 0x59)
                    canvas.drawCircle(startX + i * spacing, dotY, dotR, fill)
                }
            }
        }

        val legendPaint = textPaint(8.5f * px, textSecondary, bold = false)
        val legendColors = intArrayOf(accent, EXAM_RED, EVENT_ORANGE)
        val legendTexts = arrayOf(labels.legendClass, labels.legendExam, labels.legendEvent)
        val legendWidths = FloatArray(3) { legendPaint.measureText(legendTexts[it]) }
        val itemGap = 10f * px
        val textGap = 3.5f * px
        val totalW = legendWidths.sum() + 3 * (dotR * 2 + textGap) + itemGap * 2
        var x = (w - totalW) / 2f
        val baseline = centerBaseline(h - bottom, bottom, legendPaint)
        val dotY = h - bottom / 2f
        for (i in 0 until 3) {
            fill.color = legendColors[i]
            canvas.drawCircle(x + dotR, dotY, dotR, fill)
            x += dotR * 2 + textGap
            canvas.drawText(legendTexts[i], x, baseline, legendPaint)
            x += legendWidths[i] + itemGap
        }
    }

    private fun textPaint(sizePx: Float, color: Int, bold: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun centerBaseline(top: Float, height: Float, paint: Paint): Float =
        top + height / 2f - (paint.descent() + paint.ascent()) / 2f

    private fun maxLinesFor(height: Float, paint: TextPaint): Int {
        val lineH = paint.fontSpacing
        return if (lineH <= 0f) 0 else (height / lineH).toInt()
    }

    private fun staticLayout(text: CharSequence, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setLineSpacing(0f, 1f)
            .setMaxLines(maxLines.coerceAtLeast(1))
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)
}
