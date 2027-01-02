package com.x500x.cursimple.app.ai

import kotlinx.serialization.Serializable

@Serializable
internal data class AiAttachmentPosition(val batchId: String, val index: Int, val total: Int)

private const val HISTORY_BUDGET = 24_000
private const val MAX_CONTEXT_TURNS = 40

private fun AiScheduleTurn.contextSize() = prompt.length + reply.length + (question?.text?.length ?: 0) +
    question?.options.orEmpty().sumOf { it.length } + 64

// Keep complete pairs. If the current draft is older than the window, make room for it
// by removing the oldest regular pairs, without reviving any superseded draft.
internal fun List<AiScheduleTurn>.withinChatBudget(
    allowDraft: Boolean,
    include: (AiScheduleTurn) -> Boolean = { true },
): List<AiScheduleTurn> {
    var needDraft = allowDraft
    var remaining = HISTORY_BUDGET
    var full = false
    val recent = mutableListOf<AiScheduleTurn>()
    for (index in indices.reversed()) {
        val turn = this[index]
        if (!include(turn)) continue
        val draft = allowDraft && turn.updatesDraft
        if ((draft && !needDraft) || (full && !draft)) continue
        val size = turn.contextSize()
        if (draft) {
            needDraft = false
            if (size > HISTORY_BUDGET) break
            while (recent.isNotEmpty() && (recent.size == MAX_CONTEXT_TURNS || size > remaining)) {
                remaining += recent.removeAt(recent.lastIndex).contextSize()
            }
        }
        if (size <= remaining) {
            recent.add(turn)
            remaining -= size
        } else full = true
        if (recent.size == MAX_CONTEXT_TURNS) full = true
        if (full && !needDraft) break
    }
    recent.reverse()
    return recent
}

private val continuation = Regex(
    """继续|繼續|刚才|剛才|前面|上面|之前|刚刚|剛剛|上次|上一|第二|第[一二三四五六七八九十\d]+[门門个個张張份条條]|再说|再說|再讲|再講|接着|接著|接下|详细|詳細|展开|展開|换成|換成|做成|列成|改成|重来|重來|漏了|还有呢|還有呢|它|这[个些节门张]|這[個些節門張]|那[个些节门]|那[個些節門]|呢[？?]?$|""" +
        """\b(?:continue|earlier|above|previous|those|them|that|it|the (?:first|second|third|last)|what about|tell me more|elaborate|go on|explain further|again|you said)\b""",
    RegexOption.IGNORE_CASE,
)
private val scheduleReads = setOf("list_courses", "get_schedule", "list_terms")
internal val detailFollowUp = Regex(
    """(?:那|所以|请问|請問)?(?:这[门节]课|這[門節]課|它|他|她|这[个门节]|這[個門節])?(?:的)?(?:老[师師](?:是[谁誰])?|[谁誰]教|在哪(?:里|裡|儿|兒)?(?:上[课課]?)?|教室(?:在哪|是[哪什].*)?|地[点點]|[几幾][点點](?:上[课課]?|下[课課]?)?|第[几幾][节節]|[时時][间間]|[几幾][周週])(?:呢|吗|嗎)?[？?。!！]*|(?:where|when) is (?:it|that)(?: held)?\??|(?:and |what about )?(?:the )?(?:teacher|room|location|time)\??|who teaches it\??""",
    RegexOption.IGNORE_CASE,
)

internal fun List<AiScheduleTurn>.chatContext(
    prompt: String,
    intent: AiChatIntent,
    newAttachment: Boolean,
    freshRead: Boolean,
): List<AiScheduleTurn> {
    val followUp = !newAttachment && (continuation.containsMatchIn(prompt) || detailFollowUp.matches(prompt) ||
        intent.revisitAttachment || lastOrNull()?.question != null)
    val earlierAttachment = explicitlyReferencesEarlierAttachment.containsMatchIn(prompt)
    val useDraft = intent.canDraft && (!newAttachment || earlierAttachment)
    var latestSource: String? = null
    var sawToolCall = false
    return withinChatBudget(useDraft) { turn ->
        // Even a private or failed turn supersedes the previous lookup or attachment.
        if (latestSource == null) latestSource = turn.sourceKey
        val latestCall = !sawToolCall
        if (turn.mcpCalls.isNotEmpty()) sawToolCall = true
        when {
            turn.attachmentFailed || turn.localSchedule || turn.settings.isNotEmpty() -> false
            turn.mcpCalls.any { it in aiPrivateReads || aiInternalTools[it]?.write == true && it !in aiImportTools } -> false
            turn.sourceKey != null && turn.sourceKey != latestSource && !earlierAttachment -> false
            turn.updatesDraft || turn.sourceKey != null || turn.draftQuestion ->
                useDraft || followUp && !freshRead && intent.tools.isEmpty()
            turn.mcpCalls.isNotEmpty() -> !freshRead && followUp && latestCall && turn.mcpCalls.all { it in scheduleReads }
            else -> true
        }
    }
}

private val attachmentNumber = Regex(
    """第\s*([0-9]+|[一二两兩三四五六七八九十])\s*(?:张|張|份|个附件|個附件)|(?:图|圖|附件|文件|image|attachment|file|photo|screenshot)\s*#?(\d+)|\b(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth) (?:image|file|photo|screenshot|attachment)""",
    RegexOption.IGNORE_CASE,
)

internal fun String.attachmentOrdinal(): Int? {
    val match = attachmentNumber.find(this) ?: return null
    val value = match.groupValues.drop(1).first(String::isNotEmpty).lowercase()
    if (value.first().isDigit()) return value.toIntOrNull() ?: Int.MAX_VALUE
    return when (value) {
        "两", "兩" -> 2
        else -> if (value.length == 1) "一二三四五六七八九十".indexOf(value) + 1
            else listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth").indexOf(value) + 1
    }
}

internal fun List<AiScheduleTurn>.attachmentAt(ordinal: Int): AiScheduleTurn? {
    val latest = lastOrNull { it.arrivedWithImage } ?: return null
    val batch = latest.batch ?: return latest.takeIf { ordinal == 1 }
    return lastOrNull { it.batch?.batchId == batch.batchId && it.batch.index == ordinal }
}

// The source being clarified can be older than the last message or a sibling in a batch.
internal fun List<AiScheduleTurn>.forAttachment(key: String): List<AiScheduleTurn> {
    val last = indexOfLast { it.sourceKey == key }
    if (last < 0) return emptyList()
    return subList(0, last + 1).filter { it.sourceKey == key || it.isOrdinaryMessage() }
}

internal fun AiScheduleTurn.isOrdinaryMessage() = sourceKey == null && !updatesDraft && mcpCalls.isEmpty() &&
    settings.isEmpty() && !localSchedule && !draftQuestion && !attachmentFailed

private val periodFollowUp = Regex(
    """(?:那|那么|那麼)?第\s*[0-9０-９一二三四五六七八九十]+(?:\s*[-–至到]\s*(?:第\s*)?[0-9０-９一二三四五六七八九十]+)?\s*[节節](?:呢|是什[么麼][课課])?[？?]?|(?:what about )?periods? \d+(?:\s*[-–]\s*\d+)?\??""",
    RegexOption.IGNORE_CASE,
)


internal fun scheduleFollowUp(text: String, last: AiScheduleTurn?): AiChatIntent? {
    if (last == null || last.mcpCalls.none { it == "get_schedule" || it == "list_courses" }) return null
    val previous = last.lookup ?: requestedCourseLookup(last.prompt)
    val date = last.queryDate ?: previous?.dateAnswer
    if (detailFollowUp.matches(text)) {
        if (previous == null && date == null) return null
        val lookup = (previous ?: AiCourseLookup()).copy(dateAnswer = date)
        return AiChatIntent(scheduleReads, courseLookup = lookup)
    }
    if (date == null && previous?.teachingWeek == null || !periodFollowUp.matches(text)) return null
    val next = requestedCourseLookup(text) ?: return null
    return AiChatIntent(scheduleReads, courseLookup = (previous ?: next).copy(periods = next.periods, dateAnswer = date))
}
