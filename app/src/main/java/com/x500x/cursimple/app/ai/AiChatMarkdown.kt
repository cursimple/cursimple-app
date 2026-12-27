package com.x500x.cursimple.app.ai

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import kotlinx.coroutines.delay
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.*
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser
import java.net.URI

private val chatMarkdownParser = Parser.builder()
    .extensions(listOf(TablesExtension.create(), StrikethroughExtension.create()))
    .build()

private val decorativeBullet = Regex("""^ {0,3}(?:[•●◦][\t ]*|·(?:[\t ]+|(?=\p{L})))""")
private val descriptionDivider = Regex("""(?<=[ \t　])[·•‧●◦](?=[ \t　])""")
private val spanParser by lazy { Parser.builder().includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES).build() }

internal fun String.withoutAiDividers(): String {
    if (!descriptionDivider.containsMatchIn(this)) return this
    val result = StringBuilder(this)
    spanParser.parse(this).accept(object : AbstractVisitor() {
        override fun visit(text: org.commonmark.node.Text) {
            for (span in text.sourceSpans) {
                val start = span.inputIndex
                val content = substring(start, start + span.length)
                descriptionDivider.findAll(content).forEach { result[start + it.range.first] = ' ' }
            }
        }
    })
    return result.toString()
}

@Composable
internal fun AiChatMarkdown(
    text: String,
    modifier: Modifier = Modifier,
    wrapWideContent: Boolean = false,
    assistantReply: Boolean = false,
    streaming: Boolean = false,
) {
    val document = remember(text, assistantReply, streaming) {
        parseChatMarkdown(if (assistantReply) text.withoutAiDividers() else text, assistantReply, streaming)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (assistantReply) 12.dp else 8.dp)) {
        MarkdownBlocks(document, wrapWideContent, assistantReply)
    }
}

private val taskPrefix = Regex("""^\[([ xX])]\s+""")
private val unfinishedBold = Regex("""(?<!\*)\*\*[^*\s][^*\n]*\*?$""")
private val unfinishedCode = Regex("""(?<!`)`[^`\n]+$""")

private fun parseChatMarkdown(text: String, assistantReply: Boolean, streaming: Boolean = false): Node {
    val cleaned = if (assistantReply && decorativeBullet.containsMatchIn(text) &&
        text.lineSequence().drop(1).none(decorativeBullet::containsMatchIn)
    ) decorativeBullet.replaceFirst(text, "") else text
    val document = chatMarkdownParser.parse(cleaned)
    // Only complete an unfinished inline in the last text node. Code blocks and saved replies stay literal.
    if (streaming) {
        val last = generateSequence<Node>(document) { it.lastChild }.last() as? org.commonmark.node.Text
        if (last != null && cleaned.endsWith(last.literal) && '\\' !in last.literal) {
            val suffix = when {
                unfinishedCode.containsMatchIn(last.literal) -> "`"
                unfinishedBold.containsMatchIn(last.literal) -> if (cleaned.endsWith('*')) "*" else "**"
                else -> ""
            }
            if (suffix.isNotEmpty()) return parseChatMarkdown(cleaned + suffix, assistantReply)
        }
    }
    val onlyBlock = document.firstChild as? BulletList
    val onlyItem = onlyBlock?.firstChild
    val paragraph = onlyItem?.firstChild as? Paragraph
    if (assistantReply && onlyBlock != null && onlyBlock.next == null && onlyItem != null &&
        onlyItem.next == null && paragraph != null && paragraph.next == null && paragraph.taskMarker() == null
    ) return onlyItem
    return document
}

@Composable
private fun MarkdownBlocks(parent: Node, wrapWideContent: Boolean, assistant: Boolean) {
    parent.children().forEach { node ->
        when (node) {
            is Heading -> Text(
                markdownInline(node),
                modifier = Modifier.padding(top = if (node.previous == null) 0.dp else 4.dp),
                style = when (node.level) {
                    1 -> MaterialTheme.typography.titleLarge
                    2 -> MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 27.sp)
                    else -> MaterialTheme.typography.titleMedium
                },
                fontWeight = FontWeight.Bold,
            )
            is Paragraph -> Text(markdownInline(node))
            is ThematicBreak -> HorizontalDivider()
            is FencedCodeBlock -> MarkdownCode(node.literal, node.info, wrapWideContent)
            is IndentedCodeBlock -> MarkdownCode(node.literal, null, wrapWideContent)
            is BlockQuote -> {
                val rail = MaterialTheme.colorScheme.primary
                Column(Modifier.fillMaxWidth().drawBehind {
                    val stroke = 4.dp.toPx()
                    drawLine(rail, Offset(stroke / 2f, 0f), Offset(stroke / 2f, size.height), strokeWidth = stroke)
                }.padding(start = 14.dp, top = 4.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MarkdownBlocks(node, wrapWideContent, assistant)
                }
            }
            is BulletList, is OrderedList -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val start = (node as? OrderedList)?.markerStartNumber ?: 1
                node.children().forEachIndexed { index, item ->
                    val task = item.firstChild?.taskMarker()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (task != null) {
                            val checked = task.groupValues[1] != " "
                            Icon(if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                stringResource(if (checked) R.string.ai_chat_task_done else R.string.ai_chat_task_pending),
                                Modifier.padding(top = 2.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        } else {
                            val marker = when {
                                node is OrderedList -> if (assistant) "${start + index})" else "${start + index}."
                                assistant -> "–"
                                else -> "•"
                            }
                            Text(marker, fontWeight = FontWeight.Medium)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MarkdownBlocks(item, wrapWideContent, assistant)
                        }
                    }
                }
            }
            is TableBlock -> MarkdownTable(node, wrapWideContent)
            is HtmlBlock -> Text(node.literal.trimEnd())
            else -> Text(markdownInline(node))
        }
    }
}

private fun Node.taskMarker(): MatchResult? {
    if (this !is Paragraph || parent !is ListItem || previous != null) return null
    return (firstChild as? org.commonmark.node.Text)?.literal?.let(taskPrefix::find)
}

@Composable
private fun MarkdownTable(table: TableBlock, wrapWideContent: Boolean) {
    val colors = MaterialTheme.colorScheme
    val rows = remember(table) {
        table.children().flatMap { it.children() }.map { it.children().filterIsInstance<TableCell>().toList() }.toList()
    }
    val columns = rows.firstOrNull()?.size ?: return
    if (columns == 0) return
    Surface(Modifier.fillMaxWidth().testTag("ai-chat-table"), shape = MaterialTheme.shapes.large,
        color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        BoxWithConstraints {
            val minCell = 72.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val width = if (wrapWideContent) maxWidth else maxOf(maxWidth, minCell * columns)
            val scroll = if (width > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier
            Column(scroll) {
                rows.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(Modifier.width(width), color = colors.outlineVariant)
                    val tint = when {
                        index == 0 -> colors.secondaryContainer
                        index % 2 == 0 -> colors.surfaceContainerLow
                        else -> colors.surface
                    }
                    Row(Modifier.width(width).background(tint).padding(vertical = 10.dp)) {
                        row.forEach { cell ->
                            Text(markdownInline(cell), Modifier.weight(1f).padding(horizontal = 8.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (cell.isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (cell.isHeader) colors.onSecondaryContainer else colors.onSurface,
                                textAlign = when (cell.alignment) {
                                    TableCell.Alignment.CENTER -> TextAlign.Center
                                    TableCell.Alignment.RIGHT -> TextAlign.End
                                    else -> TextAlign.Start
                                })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownCode(text: String, language: String?, wrapWideContent: Boolean) {
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()
    val copyLabel = stringResource(R.string.ai_chat_copy_code)
    val copiedLabel = stringResource(R.string.ai_chat_copied)
    val languageLabel = language?.trim()?.substringBefore(' ')?.takeIf(String::isNotBlank)
        ?: stringResource(R.string.ai_chat_code)
    var copied by remember(text) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500)
            copied = false
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(start = 12.dp, end = if (wrapWideContent) 12.dp else 4.dp,
                        top = if (wrapWideContent) 8.dp else 0.dp, bottom = if (wrapWideContent) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(languageLabel, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)

                if (!wrapWideContent) {
                    val source = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText(copyLabel, text.trimEnd('\n')))
                            copied = true
                            haptics.confirm()
                        },
                        modifier = Modifier.size(48.dp).pressFeedback(source, 0.9f),
                        interactionSource = source,
                    ) {
                        AnimatedContent(
                            targetState = copied,
                            transitionSpec = {
                                if (!motionEnabled) ContentTransform(EnterTransition.None, ExitTransition.None)
                                else (fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.7f)) togetherWith
                                    (fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.7f))
                            },
                            label = "codeCopied",
                        ) { confirmed ->
                            Icon(if (confirmed) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                if (confirmed) copiedLabel else copyLabel, Modifier.size(18.dp),
                                tint = if (confirmed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            val scrolling = if (wrapWideContent) Modifier else Modifier.horizontalScroll(rememberScrollState())
            Text(text.trimEnd('\n'), scrolling.padding(16.dp), fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp))
        }
    }
}

@Composable
private fun markdownInline(node: Node): AnnotatedString {
    val linkStyle = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    val codeStyle = SpanStyle(fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSecondaryContainer,
        background = MaterialTheme.colorScheme.secondaryContainer)
    return remember(node, linkStyle, codeStyle) {
        buildAnnotatedString {
            fun appendChildren(parent: Node) {
                parent.children().forEach { child ->
                    when (child) {
                        is org.commonmark.node.Text -> {
                            val marker = if (child.previous == null) parent.taskMarker() else null
                            append(if (marker == null) child.literal else child.literal.drop(marker.value.length))
                        }
                        is Code -> withStyle(codeStyle) { append(child.literal) }
                        is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendChildren(child) }
                        is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendChildren(child) }
                        is Strikethrough -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { appendChildren(child) }
                        is SoftLineBreak, is HardLineBreak -> append('\n')
                        is HtmlInline -> when (child.literal.lowercase()) {
                            "<br>", "<br/>", "<br />" -> append('\n')
                            else -> append(child.literal)
                        }
                        is Link -> {
                            val url = safeMarkdownLink(child.destination)
                            if (url == null) appendChildren(child)
                            else withLink(LinkAnnotation.Url(url, linkStyle)) { appendChildren(child) }
                        }
                        else -> appendChildren(child)
                    }
                }
            }
            appendChildren(node)
        }
    }
}

internal fun safeMarkdownLink(destination: String): String? = runCatching { URI(destination) }.getOrNull()
    ?.takeIf { it.scheme.equals("https", true) && it.host != null && it.rawUserInfo == null }?.toString()

private fun Node.children(): Sequence<Node> = generateSequence(firstChild) { it.next }
