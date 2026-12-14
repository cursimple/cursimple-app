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
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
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
) {
    val document = remember(text, assistantReply) {
        parseChatMarkdown(if (assistantReply) text.withoutAiDividers() else text, assistantReply)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) { MarkdownBlocks(document, wrapWideContent, assistantReply) }
}

private fun parseChatMarkdown(text: String, assistantReply: Boolean): Node {
    val cleaned = if (assistantReply && decorativeBullet.containsMatchIn(text) &&
        text.lineSequence().drop(1).none(decorativeBullet::containsMatchIn)
    ) decorativeBullet.replaceFirst(text, "") else text
    val document = chatMarkdownParser.parse(cleaned)
    val onlyBlock = document.firstChild as? BulletList
    val onlyItem = onlyBlock?.firstChild
    val paragraph = onlyItem?.firstChild as? Paragraph
    if (assistantReply && onlyBlock != null && onlyBlock.next == null && onlyItem != null &&
        onlyItem.next == null && paragraph != null && paragraph.next == null
    ) return onlyItem
    return document
}

@Composable
private fun MarkdownBlocks(parent: Node, wrapWideContent: Boolean, assistant: Boolean) {
    parent.children().forEach { node ->
        when (node) {
            is Heading -> Text(
                markdownInline(node),
                style = if (node.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            is Paragraph -> Text(markdownInline(node))
            is ThematicBreak -> HorizontalDivider()
            is FencedCodeBlock -> MarkdownCode(node.literal, node.info, wrapWideContent)
            is IndentedCodeBlock -> MarkdownCode(node.literal, null, wrapWideContent)
            is BlockQuote -> Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
            ) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Box(Modifier.width(4.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        MarkdownBlocks(node, wrapWideContent, assistant)
                    }
                }
            }
            is BulletList, is OrderedList -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val start = (node as? OrderedList)?.markerStartNumber ?: 1
                node.children().forEachIndexed { index, item ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(when {
                            node is OrderedList -> if (assistant) "${start + index})" else "${start + index}."
                            assistant -> "–"
                            else -> "•"
                        })
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MarkdownBlocks(item, wrapWideContent, assistant)
                        }
                    }
                }
            }
            is TableBlock -> Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(if (wrapWideContent) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState())) {
                    node.children().flatMap { it.children() }.forEach { row ->
                        Row {
                            row.children().filterIsInstance<TableCell>().forEach { cell ->
                                val cellModifier = if (wrapWideContent) Modifier.weight(1f) else Modifier.width(132.dp)
                                Box(
                                    cellModifier.background(
                                        if (cell.isHeader) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ).padding(horizontal = 8.dp, vertical = 10.dp),
                                ) {
                                    Text(markdownInline(cell), fontWeight = if (cell.isHeader) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            is HtmlBlock -> Text(node.literal.trimEnd())
            else -> Text(markdownInline(node))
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
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(languageLabel, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text(text.trimEnd('\n'), scrolling.padding(12.dp), fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun markdownInline(node: Node): AnnotatedString {
    val linkStyle = TextLinkStyles(SpanStyle(color = LocalContentColor.current, textDecoration = TextDecoration.Underline))
    val codeStyle = SpanStyle(fontFamily = FontFamily.Monospace, background = MaterialTheme.colorScheme.surfaceContainerHigh)
    return remember(node, linkStyle, codeStyle) {
        buildAnnotatedString {
            fun appendChildren(parent: Node) {
                parent.children().forEach { child ->
                    when (child) {
                        is org.commonmark.node.Text -> append(child.literal)
                        is Code -> withStyle(codeStyle) { append(child.literal) }
                        is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendChildren(child) }
                        is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendChildren(child) }
                        is Strikethrough -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { appendChildren(child) }
                        is SoftLineBreak, is HardLineBreak -> append('\n')
                        is HtmlInline -> append(child.literal)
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
