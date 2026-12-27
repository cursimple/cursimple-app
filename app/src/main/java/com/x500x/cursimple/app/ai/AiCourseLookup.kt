package com.x500x.cursimple.app.ai

internal object AiPeriodRangeSerializer : kotlinx.serialization.KSerializer<IntRange> {
    private val pair = kotlinx.serialization.builtins.PairSerializer(
        kotlinx.serialization.serializer<Int>(), kotlinx.serialization.serializer<Int>(),
    )
    override val descriptor = pair.descriptor
    override fun serialize(encoder: kotlinx.serialization.encoding.Encoder, value: IntRange) =
        encoder.encodeSerializableValue(pair, value.first to value.last)
    override fun deserialize(decoder: kotlinx.serialization.encoding.Decoder): IntRange {
        val (first, last) = decoder.decodeSerializableValue(pair)
        return first..last
    }
}

private val quotedName = Regex("""[「『“"]([^」』”"\n]{1,120})[」』”"]""")
private val namedTimetable = Regex("""[「『“"]([^」』”"\n]{1,120})[」』”"]\s*(?:的)?(?:[课課]表|[学學]期|timetable|term)""", RegexOption.IGNORE_CASE)
private val acrossTimetables = Regex("""(?:全部|所有|每份|各个|各個|各)\s*(?:的)?(?:[课課]表|[学學]期)(?:[中里裡]的?)?|\ball (?:my |saved )?(?:timetables|schedules|terms)\b""", RegexOption.IGNORE_CASE)
internal val relativeLookupTerm = Regex("""(?:上|下)(?:一[个個])?[学學]期|\b(?:last|previous|next) (?:term|semester)\b""", RegexOption.IGNORE_CASE)
private val courseQuestion = Regex("""^(.{1,120}?)(?:的)?(?:老[师師]是[谁誰]|[谁誰]教|由[谁誰]上|在哪(?:里|裡|儿|兒)?上(?:[课課])?|在哪(?:个|個)?教室|上[课課]地[点點]|上[课課][时時][间間]|什[么麼][时時]候上(?:[课課])?|[几幾][点點]上|第[几幾][节節])[？?。！!]*$""")
private val englishCourseQuestion = Regex("""(?:who teaches (.{1,120}?)|(?:where|when) is (?:my |the )?(.{1,120}?) (?:class|course))[?.!]*""", RegexOption.IGNORE_CASE)
private val courseCommand = Regex("""^(?:请|請)?(?:帮我|幫我|给我|給我)?(?:查(?:询|詢|看)?|看看|看|找(?:一下)?)(?:一下)?\s*(.{1,120}?)[？?。！!]*$""")
private val courseQuestionPrefix = Regex("""^(?:请|請)?(?:帮我|幫我|给我|給我)?(?:查(?:询|詢|看)?(?:一下)?|看看|看(?:一下|下)?|我想知道|想知道|告诉我|告訴我)\s*""")
private val courseQualifier = Regex("""(?:这门|這門|这节|這節|这堂|這堂)(?:[课課]|[课課]程)$|(?:的)?(?:[课課]程(?:信息|資訊|详情|詳情|安排)|上[课課]安排|排[课課]安排|[课課]的信息|[课課]的資訊|所有[课課]次)$""")
private val genericTopic = Regex("""^(?:我的|这|這|那|某|哪|一[门門节節]|下一|上一|本[周週]|第|[课課]程(?:的|$))|[课課]表|[学學]期|冲突|衝突|[调調][课課]|教室|老[师師]|[时時][间間]表|日期|每[周週]|[周週][一二三四五六日天]|星期|今[天日]|明天|[后後]天|昨天|[0-9０-９][:：-]|\b(?:schedule|timetable|classes|courses|term|week|today|tomorrow)\b""", RegexOption.IGNORE_CASE)
private val teachingWeekMarker = Regex("""第\s*([0-9０-９]{1,2})\s*[周週]|\bweek\s+([0-9]{1,2})\b""", RegexOption.IGNORE_CASE)
private val periodMarker = Regex("""第\s*([0-9０-９一二三四五六七八九十]{1,3})(?:\s*[-–至到]\s*(?:第\s*)?([0-9０-９一二三四五六七八九十]{1,3}))?\s*[节節](?![假日])|\bperiods?\s+([0-9]{1,2})(?:\s*[-–]\s*([0-9]{1,2}))?\b""", RegexOption.IGNORE_CASE)
internal val scheduleWeekday = Regex("""(?:星期|[周週]|礼拜|禮拜)([一二三四五六日天])|\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b""", RegexOption.IGNORE_CASE)

@kotlinx.serialization.Serializable
internal data class AiCourseLookup(
    val search: String? = null,
    val timetableName: String? = null,
    val allTimetables: Boolean = false,
    val teachingWeek: Int? = null,
    val weekday: Int? = null,
    @kotlinx.serialization.Serializable(with = AiPeriodRangeSerializer::class)
    val periods: IntRange? = null,
    val needsTimetableName: Boolean = false,
    val dateAnswer: String? = null,
    val weekdays: List<Int> = emptyList(),
    val periodRanges: List<@kotlinx.serialization.Serializable(with = AiPeriodRangeSerializer::class) IntRange> = emptyList(),
) {
    val effectiveWeekdays: List<Int> get() = weekdays.ifEmpty { listOfNotNull(weekday) }
    val effectivePeriodRanges: List<IntRange> get() = periodRanges.ifEmpty { listOfNotNull(periods) }
}

internal fun MatchResult.scheduleWeekdayNumber(): Int {
    val chinese = groupValues[1]
    if (chinese.isNotEmpty()) return "一二三四五六日".indexOf(chinese.replace('天', '日')) + 1
    return java.time.DayOfWeek.valueOf(groupValues[2].uppercase(java.util.Locale.ROOT)).value
}

internal fun String.withoutLookupScope(): String = replace(namedTimetable, "").replace(acrossTimetables, "")
    .trim().removePrefix("在").removePrefix("里的").removePrefix("裡的").removePrefix("里").removePrefix("裡").removePrefix("的").trim()

private fun String.scheduleNumber(): Int? {
    if (isNotEmpty() && all { it.digitToIntOrNull() != null }) return map(Char::digitToInt).joinToString("").toIntOrNull()
    fun digit(value: String) = "零一二三四五六七八九".indexOf(value).takeIf { value.length == 1 && it >= 0 }
    if ('十' !in this) return digit(this)
    val tens = substringBefore('十').let { if (it.isEmpty()) 1 else digit(it) ?: return null }
    val ones = substringAfter('十').let { if (it.isEmpty()) 0 else digit(it) ?: return null }
    return tens * 10 + ones
}

internal fun requestedCourseLookup(prompt: String): AiCourseLookup? {
    val named = namedTimetable.findAll(prompt).toList()
    if (named.size > 1) return null
    val timetable = named.singleOrNull()?.groupValues?.get(1)?.trim()?.takeIf(String::isNotEmpty)
    val across = acrossTimetables.containsMatchIn(prompt)
    val text = prompt.withoutLookupScope()
    val parsedPeriods = buildList {
        for (match in periodMarker.findAll(text)) {
            val first = match.groupValues[1].ifEmpty { match.groupValues[3] }.scheduleNumber()?.takeIf { it in 1..32 } ?: return null
            val last = match.groupValues[2].ifEmpty { match.groupValues[4] }.ifEmpty { first.toString() }.scheduleNumber()?.takeIf { it in first..32 } ?: return null
            add(first..last)
        }
    }.distinct()
    val period = parsedPeriods.singleOrNull()

    val week = teachingWeekMarker.findAll(text).singleOrNull()?.let {
        it.groupValues[1].ifEmpty { it.groupValues[2] }.scheduleNumber()?.takeIf { number -> number in 1..60 } ?: return null
    }
    val parsedWeekdays = scheduleWeekday.findAll(text).map { it.scheduleWeekdayNumber() }.distinct().toList()
    val weekday = parsedWeekdays.singleOrNull()
    val quoted = quotedName.findAll(text).toList()
    val title = when {
        quoted.size == 1 -> quoted.single().groupValues[1].trim().takeIf(String::isNotEmpty)
        quoted.isNotEmpty() -> null
        else -> (courseQuestion.matchEntire(text)?.groupValues?.get(1)?.replace(courseQuestionPrefix, "")
            ?: englishCourseQuestion.matchEntire(text)?.groupValues?.drop(1)?.firstOrNull(String::isNotBlank)
            ?: courseCommand.matchEntire(text)?.groupValues?.get(1)?.takeIf {
                timetable != null || across || courseQualifier.containsMatchIn(it)
            })?.replace(courseQualifier, "")?.trim()?.removePrefix("的")?.trim()?.takeIf { candidate ->
                candidate.length >= 2 && !genericTopic.containsMatchIn(candidate) && candidate.any(Char::isLetter)
            }
    }
    val relative = timetable == null && !across && relativeLookupTerm.containsMatchIn(prompt)
    if (title == null && timetable == null && !across && week == null && parsedPeriods.isEmpty() && !relative) return null
    return AiCourseLookup(
        search = title,
        timetableName = timetable,
        allTimetables = across && timetable == null,
        teachingWeek = week,
        weekday = weekday,
        periods = period,
        needsTimetableName = relative,
        weekdays = parsedWeekdays,
        periodRanges = parsedPeriods,
    )
}

private val periodDateAnswer = Regex("""(?:今天|今日|明天|后天|後天|昨天|[上下本这這]?(?:[周週]|星期)[一二三四五六日天]|\d{4}-\d{2}-\d{2}|(?:today|tomorrow|yesterday|monday|tuesday|wednesday|thursday|friday|saturday|sunday))[。.!？?]*""", RegexOption.IGNORE_CASE)
private val bareAnswerTrim = Regex("""^[「『“"\s]+|[」』”"。.!？?\s]+$""")
private val timetableAnswerSuffix = Regex("""\s*(?:的)?(?:[课課]表|[学學]期|timetable|term)$""", RegexOption.IGNORE_CASE)

internal fun periodLookupFollowUp(answer: String, turn: AiScheduleTurn?): AiCourseLookup? {
    if (turn == null) return null
    val trimmed = answer.trim()
    if (trimmed.isEmpty()) return null
    if (turn.awaitingLookupDate) {
        val previous = turn.lookup ?: requestedCourseLookup(turn.prompt) ?: return null
        if (previous.effectivePeriodRanges.isEmpty()) return null
        if (periodDateAnswer.matches(trimmed)) {
            val weekday = scheduleWeekday.find(trimmed)?.scheduleWeekdayNumber()
            return previous.copy(
                dateAnswer = trimmed,
                weekday = weekday ?: previous.weekday,
                weekdays = weekday?.let(::listOf) ?: previous.weekdays,
            )
        }
        val week = teachingWeekMarker.findAll(trimmed).singleOrNull()?.let {
            it.groupValues[1].ifEmpty { it.groupValues[2] }.scheduleNumber()?.takeIf { number -> number in 1..60 }
        }
        if (week != null) {
            val parsedWeekdays = scheduleWeekday.findAll(trimmed).map { it.scheduleWeekdayNumber() }.distinct().toList()
            return previous.copy(
                teachingWeek = week,
                weekday = parsedWeekdays.singleOrNull() ?: previous.weekday,
                weekdays = parsedWeekdays.ifEmpty { previous.weekdays },
            )
        }
        // Prompt explicitly invites a course name as an alternative to a day.
        val courseName = trimmed.replace(bareAnswerTrim, "").trim()
        if (courseName.length >= 2 && courseName.any(Char::isLetter) && !genericTopic.containsMatchIn(courseName)) {
            return previous.copy(search = courseName)
        }
        return null
    }
    if (turn.awaitingLookupTimetable) {
        val previous = turn.lookup ?: requestedCourseLookup(turn.prompt) ?: return null
        val name = trimmed.replace(bareAnswerTrim, "").replace(timetableAnswerSuffix, "").replace(bareAnswerTrim, "").trim()
        if (name.isEmpty()) return null
        return previous.copy(timetableName = name, needsTimetableName = false, allTimetables = false)
    }
    return null
}
