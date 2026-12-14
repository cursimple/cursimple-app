package com.x500x.cursimple.app.webdav

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream
import java.net.URI

internal fun readBackupListing(stream: InputStream, directory: String): List<WebDavBackupFile> {
    val base = URI(directory)
    val backups = linkedMapOf<String, WebDavBackupFile>()
    try {
        val xml = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(stream, null)
        }
        while (xml.nextToken() != XmlPullParser.START_TAG) {
            if (xml.eventType == XmlPullParser.DOCDECL || xml.eventType == XmlPullParser.END_DOCUMENT) {
                throw IOException("Invalid WebDAV listing")
            }
        }
        if (xml.name != "multistatus" || !xml.isDavTag()) throw IOException("Invalid WebDAV listing")
        xml.children { tag ->
            if (tag == "response") {
                val file = xml.readFile(base) ?: return@children
                backups.putIfAbsent(file.href, file)
            }
        }
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.TEXT || !xml.isWhitespace) throw IOException("Invalid WebDAV listing")
        }
    } catch (failure: XmlPullParserException) {
        throw IOException("Invalid WebDAV listing", failure)
    }
    return backups.values.sortedByDescending(WebDavBackupFile::name)
}

private fun XmlPullParser.isDavTag() = namespace.isNullOrEmpty() || namespace == "DAV:"

private inline fun XmlPullParser.children(consume: (String) -> Unit) {
    val parentDepth = depth
    while (next() != XmlPullParser.END_DOCUMENT) {
        if (eventType == XmlPullParser.END_TAG && depth == parentDepth) return
        if (eventType == XmlPullParser.START_TAG && depth == parentDepth + 1 && isDavTag()) consume(name)
    }
    throw IOException("Incomplete WebDAV listing")
}

private fun XmlPullParser.successStatus(): Boolean =
    nextText().trim().substringAfter(' ').trimStart().substringBefore(' ').toIntOrNull() in 200..299

private fun XmlPullParser.readFile(base: URI): WebDavBackupFile? {
    var href: String? = null
    var size = 0L
    var modified: String? = null
    var directory = false
    var success = true
    var hasProperties = false
    var hasSuccessfulProperties = false
    children { tag ->
        when (tag) {
            "href" -> href = nextText().trim()
            "status" -> success = successStatus()
            "propstat" -> {
                hasProperties = true
                var valid = true
                var length: Long? = null
                var date: String? = null
                var collection = false
                children { field ->
                    when (field) {
                        "status" -> valid = successStatus()
                        "prop" -> children { property ->
                            when (property) {
                                "getcontentlength" -> length = nextText().trim().toLongOrNull()
                                "getlastmodified" -> date = nextText().trim().ifEmpty { null }
                                "resourcetype" -> children { if (it == "collection") collection = true }
                            }
                        }
                    }
                }
                if (valid) {
                    hasSuccessfulProperties = true
                    size = length ?: size
                    modified = date ?: modified
                    directory = directory || collection
                }
            }
        }
    }
    if (!success || directory || (hasProperties && !hasSuccessfulProperties)) return null
    val path = href ?: return null
    val target = runCatching { base.resolve(path) }.getOrNull() ?: return null
    val fileName = target.path?.substringAfterLast('/') ?: return null
    if (!fileName.endsWith(".json", ignoreCase = true)) return null
    val url = runCatching { requireSameWebDavOrigin(base.toString(), requireHttpsWebDavUrl(target.toString())) }
        .getOrNull() ?: return null
    return WebDavBackupFile(fileName, url, size, modified)
}
