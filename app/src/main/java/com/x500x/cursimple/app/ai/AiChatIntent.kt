package com.x500x.cursimple.app.ai

internal data class AiChatIntent(
    val tools: Set<String> = emptySet(),
    val comparisonOnly: Boolean = false,
    val courseLookup: AiCourseLookup? = null,
    val revisitAttachment: Boolean = false,
) {
    val canDraft get() = tools.any { it in aiImportTools }
    val needsTiming get() = canDraft || "get_schedule" in tools || "list_timing_profiles" in tools
}

private val unclear = Regex(
    """(?:[\p{L}\p{N}]|[a-z]{2,3}|[0-9]+|嗯+|啊+|哦+|那个|那個|试试|試試|测试|測試|test|帮我|幫我|查一下|看看|[课課]表|[学學]期|设置|設定|schedule|timetable|settings)[\s\p{P}]*""",
)
private val noAction = Regex(
    """不要|不用|不必|无[需须]|無[需須]|不需要|不想|不准|不许|不許|(?<![识識辨区區分])[别別](?!的)|禁止|[没沒]有?(?:[让讓叫]|要求)|""" +
        """为什么|為什麼|如何|怎[么麼]|教我|解[释釋]|[举舉]例|假[设設]|只是|[测測][试試]|能做什[么麼]|""" +
        """\b(?:don['’]?t|do not|never|without|no need|not asking|how (?:do|can|to|would)|why|explain|example|suppose|just testing|what is an?)\b""",
)
private const val REQUEST = """^(?:请|請)?(?:帮我|幫我|给我|給我|替我|让我|讓我|我想要?|我要|麻烦你?|麻煩你?|能不能|能否|能|可以|先){0,3}"""
private const val EN_REQUEST = """^(?:(?:please|can you|could you|would you|help me|i want to) ){0,2}"""
private val readRequest = Regex(
    REQUEST + """(?:查|看|读|讀|列|显示|顯示|整理|统计|統計|检查|檢查|核对|核對|找|搜索|知道|告诉我|告訴我|打开|打開|開啟|获取|取得|对比|對比|汇总|彙整)|""" +
        EN_REQUEST + """(?:show|view|list|look up|read|check|find|search|organize|display|open|tell me|summarize|compare|get)\b""",
)
private val dataQuestion = Regex(
    """有(?:没有|沒有|哪些|什么|什麼|几|幾|多少)|哪[些天节節周週个個里裡]|什[么麼][时時课課]|几[点节周号]|幾[點節週號]|第[几幾]|多少|""" +
        """[课課]表?(?:吗|嗎|呢|在哪|是什[么麼]|[?？])|是[谁誰]|[谁誰]教|在哪.{0,3}上|^(?:what(?:['’]s)?|when|where|which|who teaches|how many|do i have|is there|am i)\b""",
)
private val changeRequest = Regex(
    REQUEST + """(?:[把将將为為给給对對][^，。！？?\n]{1,36}?)?(?:新建|创建|建立|新增|添加|加一|增加|[删刪]除|移除|移到|移[动動]|修改|更改|编辑|編輯|改[成为為]|""" +
        """[调調][整到课課]|取消|恢[复復]|[还還]原|复制|複製|合[并併]|切[换換]|[启啟]用|归档|封存|重命名|设为|設為|标记|標記|记录|記錄|[记記]下|设置|設定|提醒我|排序|完成|勾[选選])|""" +
        EN_REQUEST + """(?:add|create|set|change|update|edit|move|cancel|delete|remove|restore|copy|merge|switch|activate|archive|rename|record|mark|complete|reorder|remind)\b""",
)
private val importRequest = Regex(REQUEST + """(?:导入(?!导出)|导课|匯入(?!匯出)|匯課|识别|辨識|提取|擷取)|""" +
    EN_REQUEST + """(?:import|extract)\b""")
private val attachmentReference = Regex("""截图|截圖|这张|這張|附件|文件里|檔案|图片|圖片|这份文件|這份文件|图中|圖中|(?:读|讀)图|\b(?:screenshot|attachment|this image|this file)\b""")
internal fun String.referencesAttachment() = attachmentReference.containsMatchIn(lowercase()) ||
    explicitlyReferencesEarlierAttachment.containsMatchIn(this)

private val explainAttachment = Regex("""总结|總結|概括|翻译|翻譯|说了什[么麼]|寫了什麼|是什[么麼]|\b(?:summarize|translate|describe|what is|what's in)\b""")
internal val explicitlyReferencesEarlierAttachment = Regex("""(?:[上前]一[张張份]|两[张份]|兩[張份]|两个附件|兩個附件|之前.*(?:截图|截圖|附件|图片|圖片|文件))|\b(?:earlier|previous|both|two) (?:images?|screenshots?|files?|attachments?)\b""", RegexOption.IGNORE_CASE)
private val compareTimetable = Regex(
    """漏[课課掉了]|漏加|缺[课課少哪]|少[了哪]|[补補][上齐齊]|重复|重複|已(?:经|經)?[加导導]|核对|核對|只[检檢]查|(?:对比|對比|比对|比對).{0,20}[课課]表|""" +
        """[课課]表.{0,20}(?:核对|核對|对比|對比|比对|比對)|\b(?:compare|missing|duplicate|duplicates|check against)\b""",
)
private val compareWithoutImport = Regex(
    """只(?:想)?(?:核对|核對|检查|檢查|对比|對比)|(?:不(?:要|用|必)?|先不)(?:导入|匯入|保存|儲存|写入|寫入)|""" +
        """\b(?:only (?:check|compare)|(?:don't|do not) (?:import|save)|without (?:importing|saving))\b""",
)
private val destination = Regex("""(?:导入|匯入|添加|加)(?:到|进|至)|\b(?:into|to) .*(?:term|timetable|schedule)\b""")
private val addRequest = Regex(REQUEST + """(?:添加|增加|新增|加一)|""" + EN_REQUEST + """add\b""")
private val timetable = Regex("""[课課]表|[学學]期|\b(?:terms?|semesters?|timetables?|schedules?)\b""")
private val schedule = Regex("""[课課]|考[试試]|日程|安排|空[闲閒]|有空|冲突|衝突|教室|老[师師]|教[师師]|\b(?:classes|class|courses?|lessons?|exams?|schedule|timetable|periods?|teacher|room|free|conflicts?)\b""")
private val courseDetails = Regex("""(?:周|週|星期|禮拜|礼拜)[一二三四五六日天].{0,32}(?:[0-9一二三四五六七八九十][节節]|[0-9][:：][0-9])""")
private val draftRevision = Regex("""只|保留|改|加|删|刪|去掉|合并|合併|重新|上[一张張]|[周週节節]|星期|[0-9][:：]|\b(?:only|keep|revise|instead|draft|previous|again|change|move|add|remove|week|period)\b""")
internal val dateFollowUp = Regex("""(?:那|那么|那麼)?(?:明天|后天|後天|昨天|今天|[上下本这這]?[周週][一二三四五六日天]?|星期[一二三四五六日天])呢[？?]?|what about (?:tomorrow|today|(?:next|last) week|[a-z]+day)\??""")
private val settingRequest = Regex(
    REQUEST + """(?:打开|打開|开启|開啟|启用|啟用|关闭|關閉|授权|授權|切换|切換|设置|設定|调整|調整|修改|更改|改成|换成|換成)|在哪|哪裡|哪里|""" +
        EN_REQUEST + """(?:help with|i want|enable|disable|turn on|turn off|switch|change|set|open|show)\b""",
)
private val settings = Regex("""设置|設定|通知|权限|權限|提醒功能|模式|开学日期|開學日期|当前周|當前週|\b(?:settings?|preferences?|permissions?|notifications?|mode|theme)\b""")

internal fun aiChatIntent(
    prompt: String,
    turns: List<AiScheduleTurn>,
    newAttachment: Boolean,
    answeringAttachment: Boolean = false,
): AiChatIntent {
    val text = prompt.trim().lowercase()
    val last = turns.lastOrNull()
    val question = last?.question
    val hasSource = turns.any { it.sourceKey != null || it.updatesDraft && it.courses.isNotEmpty() }
    val refersToAttachment = hasSource && (answeringAttachment || attachmentReference.containsMatchIn(text) ||
        text.attachmentOrdinal() != null)
    val attachmentFollowUp = !newAttachment && last?.sourceKey != null && (detailFollowUp.matches(text) ||
        dateFollowUp.matches(text) || text in setOf("继续", "繼續", "continue", "还有呢", "還有呢"))
    val sourceQuestion = !newAttachment && (refersToAttachment || attachmentFollowUp) &&
        !importRequest.containsMatchIn(text) && !changeRequest.containsMatchIn(text) &&
        !compareTimetable.containsMatchIn(text) && (attachmentFollowUp || dataQuestion.containsMatchIn(text) ||
        explainAttachment.containsMatchIn(text) || detailFollowUp.matches(text))
    if (sourceQuestion && !noAction.containsMatchIn(text)) return AiChatIntent(revisitAttachment = true)
    val pendingDraft = question != null && (last.draftQuestion || last.sourceKey != null || importRequest.containsMatchIn(last.prompt.lowercase()))
    val choice = question != null && (text.startsWith(question.text.lowercase()) || question.options.any { it.equals(text, true) })
    if (!newAttachment && (choice || unclear.matches(text) || text.none(Char::isLetterOrDigit))) {
        return AiChatIntent(if (pendingDraft) aiImportTools else emptySet(), pendingDraft && last.comparisonOnly)
    }
    val comparisonOnly = compareWithoutImport.containsMatchIn(text)
    val hasComparisonSource = newAttachment || hasSource && (
        schedule.containsMatchIn(text) || attachmentReference.containsMatchIn(text) || comparisonOnly || last?.comparisonOnly == true
    )
    if (hasComparisonSource && compareTimetable.containsMatchIn(text) &&
        !noAction.containsMatchIn(text.replace(compareWithoutImport, ""))
    ) {
        val tools = if (destination.containsMatchIn(text)) aiImportTools + "list_terms" else aiImportTools
        return AiChatIntent(tools, comparisonOnly)
    }
    if (noAction.containsMatchIn(text)) return AiChatIntent()
    if (!newAttachment && answeringAttachment && !pendingDraft && !draftRevision.containsMatchIn(text) &&
        !importRequest.containsMatchIn(text)) return AiChatIntent(revisitAttachment = true)
    if (!newAttachment) scheduleFollowUp(text, last)?.let { return it }
    if (!newAttachment) periodLookupFollowUp(text, last)?.let { lookup ->
        return AiChatIntent(setOf("get_schedule", "list_courses", "list_terms"), courseLookup = lookup)
    }
    val lookup = if (!newAttachment) requestedCourseLookup(prompt.trim()) else null
    val read = readRequest.containsMatchIn(text) || dataQuestion.containsMatchIn(text) ||
        lookup != null && readRequest.containsMatchIn(text.withoutLookupScope())
    if ((newAttachment || hasSource && attachmentReference.containsMatchIn(text)) && explainAttachment.containsMatchIn(text) &&
        !importRequest.containsMatchIn(text)
    ) return AiChatIntent()
    if (newAttachment || importRequest.containsMatchIn(text) || read && attachmentReference.containsMatchIn(text) ||
        refersToAttachment && (draftRevision.containsMatchIn(text) || pendingDraft || text.attachmentOrdinal() != null)
    ) {
        return AiChatIntent(if (destination.containsMatchIn(text)) aiImportTools + "list_terms" else aiImportTools)
    }
    if (last != null && "get_schedule" in last.mcpCalls && dateFollowUp.matches(text)) {
        val previous = last.lookup
        if (previous != null) {
            val weekday = scheduleWeekday.find(text)?.scheduleWeekdayNumber()
            val keepWeek = weekday != null && previous.teachingWeek != null &&
                !text.contains("下周") && !text.contains("下週") && !text.contains("上周") && !text.contains("上週")
            val followUp = previous.copy(dateAnswer = text, weekday = weekday,
                teachingWeek = previous.teachingWeek.takeIf { keepWeek })
            return AiChatIntent(setOf("get_schedule", "list_courses", "list_terms"), courseLookup = followUp)
        }
        return AiChatIntent(setOf("get_schedule"))
    }
    if (requestsAllTimetables(text)) return AiChatIntent(setOf("list_terms"))
    if (requestsCurrentConflicts(text)) return AiChatIntent(setOf("list_courses"))
    val change = changeRequest.containsMatchIn(text)
    val setting = settingRequest.containsMatchIn(text)
    if ((read || setting) && (settings.containsMatchIn(text) || localAiSetting(prompt) != null ||
            AiSetting.entries.any { topic -> topic != AiSetting.Layout && topic.keywords.any(text::contains) })) {
        return AiChatIntent(aiSettingsTools.keys)
    }
    if (read && !change && lookup != null && (!lookup.needsTimetableName || schedule.containsMatchIn(text)) &&
        requestedTools(text, change).none { it in aiPrivateReads || it == "list_course_reminders" }) {
        return AiChatIntent(setOf("get_schedule", "list_courses", "list_terms"), courseLookup = lookup)
    }
    if (last?.updatesDraft == true && (text.startsWith("改成") || text.startsWith("改为") ||
            text.startsWith("改為") || text.startsWith("只要") || text.startsWith("只保留"))) {
        return AiChatIntent(aiImportTools, last.comparisonOnly)
    }
    if (courseDetails.containsMatchIn(text) && !read && !change ||
        pendingDraft && !read && !change || hasSource && draftRevision.containsMatchIn(text) && !read && !change
    ) return AiChatIntent(aiImportTools, pendingDraft && last.comparisonOnly)
    if (!read && !change) return AiChatIntent()
    return AiChatIntent(requestedTools(text, change))
}

private fun requestedTools(text: String, change: Boolean): Set<String> = buildSet {
    fun topic(pattern: String, reads: String, writes: String = "") {
        if (!Regex(pattern).containsMatchIn(text)) return
        addAll(reads.split(' '))
        if (change && writes.isNotEmpty()) addAll(writes.split(' '))
    }
    topic("""备忘|備忘|便签|便條|待[办辦]|清[单單]|[笔筆][记記]|\b(?:memos?|notes?|tasks?|to-?dos?|checklist)\b""",
        "list_memos list_memo_notebooks get_memo", "add_memo update_memo set_memo_checklist_item remove_memo")
    topic("""事[务務项項]|活[动動]|[日行]程|\bevents?\b""", "list_events", "add_event update_event remove_event reorder_events")
    topic("""考勤|出勤|缺[勤课課]|[请請]假|签到|簽到|\b(?:attendance|absence|absent)\b""", "list_attendance list_courses", "set_attendance")
    topic("""[课課].*(?:备注|備註|[笔筆][记記])|\bcourse notes?\b""", "list_course_notes list_courses", "set_course_note")
    topic("""提醒|\bremind(?:er|ers)?\b""", "list_course_reminders list_courses", "set_course_reminder remove_course_reminder")
    topic("""假[期日]|放假|[节節]假|\bholidays?\b""", "list_holidays", "set_holiday")
    topic("""[调調补補停][课課]|[调調]休|[调調]整|\b(?:adjustments?|make.up|reschedule)\b""",
        "list_schedule_adjustments list_courses", "move_course_occurrence cancel_course_occurrence set_make_up_day remove_schedule_adjustment")
    topic("""回收|已删|已刪|恢复|恢復|还原|還原|\b(?:removed|deleted|restore)\b""", "list_removed_courses", "restore_course")
    topic("""[统統][计計]|[课課][时时數数]|\b(?:stats|statistics)\b""", "get_term_stats")
    topic("""作息|[节節]次|[时時]间表|\b(?:period times|timing profiles?)\b""", "list_timing_profiles")
    if (isEmpty() && addRequest.containsMatchIn(text)) {
        addAll(aiImportTools)
        if (destination.containsMatchIn(text)) add("list_terms")
        return@buildSet
    }
    val scheduleRequest = isEmpty() && schedule.containsMatchIn(text)
    if (timetable.containsMatchIn(text)) {
        add("list_terms")
        if (change) addAll(listOf("create_term", "update_term", "activate_term", "copy_term", "merge_terms"))
    }
    if (scheduleRequest) {
        add("get_schedule")
        add("list_courses")
        if (change) addAll(listOf("update_course", "remove_course", "move_course_occurrence", "cancel_course_occurrence"))
    }
}
