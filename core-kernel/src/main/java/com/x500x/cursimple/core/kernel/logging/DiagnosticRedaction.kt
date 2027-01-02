package com.x500x.cursimple.core.kernel.logging

object DiagnosticRedaction {
    private const val credential = """(?:proxy[-_ ]?authorization|authorization|(?:set[-_ ]?)?cookie|(?:x[-_ ]?)?api[-_ ]?key|access[-_ ]?token|refresh[-_ ]?token|(?:j|php)?session[-_ ]?id|csrf[-_ ]?token|password|passwd|token|ticket|credential|secret|signature|sig)"""
    private const val quotedValue = """"(?:[^"\\\r\n]|\\[^\r\n])*+"|'(?:[^'\\\r\n]|\\[^\r\n])*+'"""
    private val field = Regex("""(?i)(\b$credential["']?[ \t]*[:=][ \t]*)($quotedValue|(?:Bearer|Basic)[ \t]+[^\s,;"}]+|[^\s&,;"}]+)""")
    private val cookie = Regex("""(?i)(\b(?:set[-_ ]?)?cookie["']?[ \t]*[:=][ \t]*)($quotedValue|[^\r\n]+)""")
    private val bearer = Regex("""(?i)\b(Bearer|Basic)[ \t]+[A-Za-z0-9._~+/\-=]+""")
    private val url = Regex("""https?://[^<>\s"'\\]+""", RegexOption.IGNORE_CASE)
    private val dataUri = Regex("""data:[^,\s]+,[A-Za-z0-9+/_=\-%]+""", RegexOption.IGNORE_CASE)
    private val apiKey = Regex("""\bsk-[A-Za-z0-9_-]{12,}\b""")

    fun text(raw: String): String {
        // Event names, identifiers and numeric fields usually have none of these delimiters.
        var safe = raw
        val hasColon = ':' in raw
        if (hasColon && ',' in raw) safe = dataUri.replace(safe, "[image or file data removed]")
        if (hasColon && "://" in raw) {
            safe = url.replace(safe) { match ->
                val address = match.value.substringBefore('?').substringBefore('#')
                val origin = address.substringAfter("://").substringBefore('/').substringAfterLast('@')
                "${address.substringBefore("://")}://$origin/…"
            }
        }
        if (hasColon || '=' in raw) {
            safe = cookie.replace(safe, ::redactedField)
            safe = field.replace(safe, ::redactedField)
        }
        if (' ' in safe || '\t' in safe) safe = bearer.replace(safe) { "${it.groupValues[1]} [redacted]" }
        return if ("sk-" in safe) apiKey.replace(safe, "[redacted]") else safe
    }

    private const val MAX_VALUE_LENGTH = 240
    private val invalidKey = Regex("[^A-Za-z0-9_.-]")
    private val whitespace = Regex("\\s+")

    fun fieldName(key: String): String = key.replace(invalidKey, "_")

    fun singleLine(value: String): String = value.replace(whitespace, " ").trim()

    fun message(event: String, fields: Map<String, Any?>, error: Throwable?): String {
        val name = text(event)
        if (fields.isEmpty() && error == null) return name
        val sorted = fields.toSortedMap()
        if (error != null) {
            sorted["errorType"] = error.javaClass.simpleName
            sorted["errorMessage"] = error.message.orEmpty()
        }
        return buildString {
            append(name)
            for ((key, value) in sorted) {
                if (value == null) continue
                append(' ').append(fieldName(key)).append('=')
                val safe = when {
                    sensitiveKey(key) -> "[redacted]"
                    value is Boolean || value is Number -> text(value.toString())
                    value is Enum<*> -> text(value.name)
                    else -> text(singleLine(value.toString()))
                }
                append(safe, 0, minOf(safe.length, MAX_VALUE_LENGTH))
                if (safe.length > MAX_VALUE_LENGTH) append("...(truncated)")
            }
        }
    }

    fun sensitiveKey(key: String): Boolean =
        SENSITIVE_FIELD.matches(key.trim())

    private val SENSITIVE_FIELD = Regex("(?i)$credential")

    private fun redactedField(match: MatchResult): String {
        val value = match.groupValues[2]
        val quote = value.first().takeIf { (it == '"' || it == '\'') && value.last() == it }
        return match.groupValues[1] + if (quote == null) "[redacted]" else "$quote[redacted]$quote"
    }
}
